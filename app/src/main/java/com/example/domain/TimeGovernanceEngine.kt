package com.example.domain

import com.example.data.model.CrossDeviceEngine
import com.example.data.model.DeviceRole
import com.example.data.model.LedgerEventType
import com.example.data.model.SharedTimeLedgerEvent
import com.example.data.model.TimeExtensionRequest
import com.example.data.model.TimeRequestStatus

/**
 * Pure, deterministic governance engine for Extra Time Requests and the Immutable Shared-Time Ledger.
 * Enforces the 1..120 minute cap, atomic idempotent approval, expiry checks, manager authorization,
 * and append-only compensating corrections.
 */
object TimeGovernanceEngine {

    val PRESET_MINUTES: List<Long> = listOf(10L, 15L, 30L)
    val THRESHOLD_WARNING_MINUTES: List<Long> = listOf(10L, 5L)
    const val MIN_REQUEST_MINUTES: Long = 1L
    const val MAX_REQUEST_MINUTES: Long = 120L
    const val MAX_REASON_LENGTH: Int = 240
    const val DEFAULT_REQUEST_TTL_MS: Long = 24L * 60L * 60L * 1000L

    /**
     * Returns the crossed warning threshold (e.g., 10 or 5 minutes) strictly on a downward
     * transition from above threshold to at-or-below threshold. Returns null on initial load or noise.
     */
    fun resolveCrossedThreshold(previousRemaining: Long?, currentRemaining: Long): Long? {
        if (previousRemaining == null || currentRemaining <= 0L || currentRemaining >= previousRemaining) {
            return null
        }
        return THRESHOLD_WARNING_MINUTES
            .sorted() // check lowest/most urgent threshold first (5m before 10m)
            .firstOrNull { threshold -> previousRemaining > threshold && currentRemaining <= threshold }
    }

    fun buildThresholdAlertKey(thresholdMinutes: Long, dateKey: String): String =
        "threshold_${thresholdMinutes}m_${dateKey.ifBlank { "today" }}"

    fun buildExhaustedAlertKey(packageId: String, dateKey: String): String =
        "exhausted_${packageId.ifBlank { "shared" }}_${dateKey.ifBlank { "today" }}"

    sealed interface RequestValidation {
        data object Valid : RequestValidation
        data class Invalid(val messageFa: String, val messageEn: String) : RequestValidation
    }

    sealed interface DecisionOutcome {
        data class Applied(
            val updatedRequest: TimeExtensionRequest,
            val newSharedBalanceMinutes: Long,
            val ledgerEvent: SharedTimeLedgerEvent
        ) : DecisionOutcome

        data class Rejected(val code: String, val messageFa: String, val messageEn: String) : DecisionOutcome
    }

    data class LedgerFilter(
        val eventTypes: Set<LedgerEventType> = emptySet(),
        val deviceId: String = "",
        val fromEpochMs: Long = 0L,
        val toEpochMs: Long = Long.MAX_VALUE,
        val searchQuery: String = ""
    )

    data class LedgerPage(
        val items: List<SharedTimeLedgerEvent>,
        val nextCursorEpochMs: Long?,
        val hasMore: Boolean
    )

    fun validateRequestInput(minutes: Long, reason: String): RequestValidation {
        if (minutes < MIN_REQUEST_MINUTES || minutes > MAX_REQUEST_MINUTES) {
            return RequestValidation.Invalid(
                messageFa = "مدت درخواست باید بین ۱ تا ۱۲۰ دقیقه باشد.",
                messageEn = "Requested time must be between 1 and 120 minutes."
            )
        }
        val cleanReason = reason.trim()
        if (cleanReason.length > MAX_REASON_LENGTH) {
            return RequestValidation.Invalid(
                messageFa = "توضیح درخواست حداکثر می‌تواند ۲۴۰ کاراکتر باشد.",
                messageEn = "Reason must be at most 240 characters."
            )
        }
        return RequestValidation.Valid
    }

    fun buildNewRequest(
        id: String,
        householdId: String,
        requesterUid: String,
        requesterDeviceId: String,
        requesterDeviceName: String,
        requestedMinutes: Long,
        reason: String,
        targetPackageId: String = "",
        targetAppLabel: String = "",
        nowEpochMs: Long,
        ttlMs: Long = DEFAULT_REQUEST_TTL_MS,
        idempotencyKey: String = "req_${requesterDeviceId}_$nowEpochMs"
    ): Result<TimeExtensionRequest> {
        val validation = validateRequestInput(requestedMinutes, reason)
        if (validation is RequestValidation.Invalid) {
            return Result.failure(IllegalArgumentException(validation.messageEn))
        }
        if (householdId.isBlank() || requesterUid.isBlank() || requesterDeviceId.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing requester identity"))
        }
        return Result.success(
            TimeExtensionRequest(
                id = id,
                householdId = householdId,
                requesterUid = requesterUid,
                requesterDeviceId = requesterDeviceId,
                requesterDeviceName = requesterDeviceName.trim().take(80),
                requestedMinutes = requestedMinutes,
                reason = reason.trim().take(MAX_REASON_LENGTH),
                status = TimeRequestStatus.PENDING.name,
                targetPackageId = targetPackageId.trim().take(150),
                targetAppLabel = targetAppLabel.trim().take(100),
                createdAtEpochMs = nowEpochMs,
                expiresAtEpochMs = nowEpochMs + ttlMs.coerceAtLeast(60_000L),
                idempotencyKey = idempotencyKey
            )
        )
    }

    /**
     * Evaluates an Approve or Reject transition atomically.
     * Prevents:
     * - Non-managers from approving/rejecting
     * - Double-approval / already-decided replays (idempotencyKey & status check)
     * - Expired request grants
     * - Out-of-bounds grants (>120 min)
     */
    fun decideRequest(
        request: TimeExtensionRequest,
        approve: Boolean,
        actorUid: String,
        actorRole: String,
        actorDeviceId: String,
        actorDeviceName: String,
        currentSharedBalanceMinutes: Long,
        processedTransactionKeys: Set<String>,
        decisionNote: String,
        nowEpochMs: Long,
        transactionId: String
    ): DecisionOutcome {
        if (!CrossDeviceEngine.isManagerRole(actorRole)) {
            return DecisionOutcome.Rejected(
                code = "UNAUTHORIZED",
                messageFa = "فقط مدیر یا والد می‌تواند درخواست زمان اضافه را بررسی کند.",
                messageEn = "Only a manager or parent can approve or reject time requests."
            )
        }
        if (request.idempotencyKey.isNotBlank() && request.idempotencyKey in processedTransactionKeys) {
            return DecisionOutcome.Rejected(
                code = "DUPLICATE_TRANSACTION",
                messageFa = "این درخواست قبلاً پردازش شده است.",
                messageEn = "This request has already been processed."
            )
        }
        if (request.status != TimeRequestStatus.PENDING.name) {
            return DecisionOutcome.Rejected(
                code = "INVALID_STATUS",
                messageFa = "این درخواست دیگر در وضعیت در انتظار نیست.",
                messageEn = "This request is no longer pending."
            )
        }
        if (request.isExpiredAt(nowEpochMs)) {
            return DecisionOutcome.Rejected(
                code = "EXPIRED",
                messageFa = "مهلت بررسی این درخواست به پایان رسیده است.",
                messageEn = "This request has expired."
            )
        }
        if (request.requestedMinutes < MIN_REQUEST_MINUTES || request.requestedMinutes > MAX_REQUEST_MINUTES) {
            return DecisionOutcome.Rejected(
                code = "OUT_OF_RANGE",
                messageFa = "مقدار زمان درخواست‌شده خارج از محدوده مجاز (۱ تا ۱۲۰ دقیقه) است.",
                messageEn = "Requested minutes out of allowed range (1-120)."
            )
        }

        val safeBalance = currentSharedBalanceMinutes.coerceAtLeast(0L)
        val delta = if (approve) request.requestedMinutes else 0L
        val newBalance = (safeBalance + delta).coerceAtLeast(0L)
        val nextStatus = if (approve) TimeRequestStatus.APPROVED else TimeRequestStatus.REJECTED

        val updated = request.copy(
            status = nextStatus.name,
            decidedAtEpochMs = nowEpochMs,
            decidedByUid = actorUid,
            decidedByDeviceId = actorDeviceId,
            decisionNote = decisionNote.trim().take(200),
            transactionId = transactionId
        )

        val ledger = SharedTimeLedgerEvent(
            id = "led_${transactionId}",
            householdId = request.householdId,
            eventType = if (approve) LedgerEventType.REQUEST_APPROVED.name else LedgerEventType.REQUEST_REJECTED.name,
            actorUid = actorUid,
            actorRole = actorRole,
            actorDeviceId = actorDeviceId,
            actorDeviceName = actorDeviceName.trim().take(80),
            targetDeviceId = request.requesterDeviceId,
            previousBalanceMinutes = safeBalance,
            deltaMinutes = delta,
            newBalanceMinutes = newBalance,
            reason = decisionNote.trim().ifBlank { request.reason }.take(240),
            relatedRequestId = request.id,
            transactionId = transactionId,
            eventEpochMs = nowEpochMs
        )

        return DecisionOutcome.Applied(
            updatedRequest = updated,
            newSharedBalanceMinutes = newBalance,
            ledgerEvent = ledger
        )
    }

    fun cancelRequest(
        request: TimeExtensionRequest,
        actorUid: String,
        actorRole: String,
        nowEpochMs: Long
    ): Result<TimeExtensionRequest> {
        if (request.status != TimeRequestStatus.PENDING.name) {
            return Result.failure(IllegalStateException("Only pending requests can be cancelled"))
        }
        val canCancel = request.requesterUid == actorUid || CrossDeviceEngine.isManagerRole(actorRole)
        if (!canCancel) {
            return Result.failure(SecurityException("Not authorized to cancel this request"))
        }
        return Result.success(
            request.copy(
                status = TimeRequestStatus.CANCELLED.name,
                decidedAtEpochMs = nowEpochMs,
                decidedByUid = actorUid
            )
        )
    }

    /**
     * Marks stale pending requests as EXPIRED strictly for display/cleanup without mutating balances.
     */
    fun resolveEffectiveStatus(request: TimeExtensionRequest, nowEpochMs: Long): TimeRequestStatus {
        return if (request.isExpiredAt(nowEpochMs)) {
            TimeRequestStatus.EXPIRED
        } else {
            TimeRequestStatus.fromRaw(request.status)
        }
    }

    /**
     * Appends a compensating correction event instead of ever mutating or deleting historical ledger entries.
     */
    fun buildCorrectionEvent(
        originalEvent: SharedTimeLedgerEvent,
        actorUid: String,
        actorRole: String,
        actorDeviceId: String,
        actorDeviceName: String,
        currentBalanceMinutes: Long,
        deltaMinutes: Long,
        reason: String,
        nowEpochMs: Long,
        transactionId: String
    ): Result<SharedTimeLedgerEvent> {
        if (!CrossDeviceEngine.isManagerRole(actorRole)) {
            return Result.failure(SecurityException("Only managers can post balance corrections"))
        }
        if (deltaMinutes == 0L || reason.trim().isEmpty()) {
            return Result.failure(IllegalArgumentException("Correction delta and reason are required"))
        }
        val safePrev = currentBalanceMinutes.coerceAtLeast(0L)
        val safeNew = (safePrev + deltaMinutes).coerceAtLeast(0L)
        return Result.success(
            SharedTimeLedgerEvent(
                id = "led_corr_$transactionId",
                householdId = originalEvent.householdId,
                eventType = LedgerEventType.TIME_CORRECTION.name,
                actorUid = actorUid,
                actorRole = actorRole,
                actorDeviceId = actorDeviceId,
                actorDeviceName = actorDeviceName.trim().take(80),
                targetDeviceId = originalEvent.targetDeviceId,
                previousBalanceMinutes = safePrev,
                deltaMinutes = safeNew - safePrev,
                newBalanceMinutes = safeNew,
                reason = reason.trim().take(240),
                relatedRequestId = originalEvent.relatedRequestId,
                transactionId = transactionId,
                eventEpochMs = nowEpochMs,
                correctionOfEventId = originalEvent.id
            )
        )
    }

    fun filterAndPaginateLedger(
        events: List<SharedTimeLedgerEvent>,
        filter: LedgerFilter,
        cursorEpochMs: Long? = null,
        pageSize: Int = 25
    ): LedgerPage {
        val safePageSize = pageSize.coerceIn(1, 100)
        val query = filter.searchQuery.trim().lowercase()
        val filtered = events
            .asSequence()
            .filter { evt ->
                if (filter.eventTypes.isNotEmpty()) {
                    LedgerEventType.fromRaw(evt.eventType) in filter.eventTypes
                } else true
            }
            .filter { evt ->
                if (filter.deviceId.isNotBlank()) {
                    evt.actorDeviceId == filter.deviceId || evt.targetDeviceId == filter.deviceId
                } else true
            }
            .filter { evt ->
                evt.eventEpochMs in filter.fromEpochMs..filter.toEpochMs
            }
            .filter { evt ->
                if (query.isEmpty()) true else {
                    evt.reason.lowercase().contains(query) ||
                        evt.actorDeviceName.lowercase().contains(query) ||
                        evt.eventType.lowercase().contains(query) ||
                        LedgerEventType.fromRaw(evt.eventType).labelFa.contains(query) ||
                        LedgerEventType.fromRaw(evt.eventType).labelEn.lowercase().contains(query)
                }
            }
            .sortedByDescending { it.eventEpochMs }
            .filter { evt -> cursorEpochMs == null || evt.eventEpochMs < cursorEpochMs }
            .toList()

        val pageItems = filtered.take(safePageSize)
        val hasMore = filtered.size > safePageSize
        val nextCursor = if (hasMore) pageItems.lastOrNull()?.eventEpochMs else null
        return LedgerPage(items = pageItems, nextCursorEpochMs = nextCursor, hasMore = hasMore)
    }
}
