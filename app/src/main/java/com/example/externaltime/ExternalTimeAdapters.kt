package com.example.externaltime

import com.example.network.AppHttpClient
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.InetAddress
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.SSLException

/**
 * Contract for any external time-management source adapter.
 * Adding a new official API/SDK/export format only requires implementing this interface
 * and registering it in [ExternalAdapterRegistry].
 */
interface ExternalTimeSourceAdapter {
    val sourceType: ExternalSourceType
    val defaultSourceId: String

    fun describeCapability(): ExternalSourceCapability

    fun fetch(
        config: ExternalSourceConfig,
        rawPayload: String? = null,
        decryptedToken: String? = null
    ): ExternalFetchResult
}

/**
 * Pure-JVM structured JSON & CSV parser with strict validation, payload bounds,
 * sensitive-key blocking, and zero guessing of absent fields.
 */
object ExternalTimeParser {

    data class ParseOutcome(
        val rules: List<ExternalTimeRule>,
        val skippedErrors: List<String>,
        val securityRejected: Boolean = false,
        val securityReason: String? = null
    )

    fun detectAndParse(
        raw: String,
        sourceId: String,
        sourceType: ExternalSourceType,
        fileNameHint: String = ""
    ): ParseOutcome {
        val bytes = raw.toByteArray(Charsets.UTF_8).size
        if (bytes == 0 || raw.isBlank()) {
            return ParseOutcome(emptyList(), listOf("Empty payload"))
        }
        if (bytes > ExternalTimeSyncEngine.MAX_PAYLOAD_BYTES) {
            return ParseOutcome(
                rules = emptyList(),
                skippedErrors = listOf("Payload exceeds max size (${ExternalTimeSyncEngine.MAX_PAYLOAD_BYTES} bytes)"),
                securityRejected = true,
                securityReason = "Payload size limit exceeded"
            )
        }
        val trimmed = raw.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        val looksJson = trimmed.startsWith("{") || trimmed.startsWith("[") ||
            fileNameHint.endsWith(".json", ignoreCase = true)
        return if (looksJson) {
            parseJson(trimmed, sourceId, sourceType)
        } else {
            parseCsv(trimmed, sourceId, sourceType)
        }
    }

    fun parseJson(
        rawJson: String,
        sourceId: String,
        sourceType: ExternalSourceType
    ): ParseOutcome {
        val errors = mutableListOf<String>()
        val rules = mutableListOf<ExternalTimeRule>()

        val topLevelTz: String?
        val topLevelVersion: Long?
        val topLevelUpdatedAt: Long?
        val items: JSONArray

        try {
            if (rawJson.startsWith("[")) {
                items = JSONArray(rawJson)
                topLevelTz = null
                topLevelVersion = null
                topLevelUpdatedAt = null
            } else {
                val root = JSONObject(rawJson)
                val rootForbidden = findForbiddenKey(root)
                if (rootForbidden != null) {
                    return ParseOutcome(
                        rules = emptyList(),
                        skippedErrors = listOf("Sensitive key rejected: $rootForbidden"),
                        securityRejected = true,
                        securityReason = "Payload contains sensitive credential key '$rootForbidden'"
                    )
                }
                topLevelTz = root.optNonBlank("sourceTimeZoneId", "sourceTimeZone", "timeZone", "timezone")
                topLevelVersion = root.optLongOrNull("version", "schemaVersion")
                topLevelUpdatedAt = parseEpochOrIso(root.optRawValue("updatedAt", "exportedAt", "sourceUpdatedAtEpochMs"))
                items = root.optJSONArray("rules")
                    ?: root.optJSONArray("timers")
                    ?: root.optJSONArray("appLimits")
                    ?: root.optJSONArray("limits")
                    ?: return ParseOutcome(emptyList(), listOf("JSON object missing 'rules' array"))
            }
        } catch (e: Exception) {
            return ParseOutcome(emptyList(), listOf("Malformed JSON: ${e.message ?: "parse error"}"))
        }

        if (items.length() > ExternalTimeSyncEngine.MAX_RULES_PER_IMPORT) {
            return ParseOutcome(
                rules = emptyList(),
                skippedErrors = listOf("Rule count exceeds max limit (${ExternalTimeSyncEngine.MAX_RULES_PER_IMPORT})"),
                securityRejected = true,
                securityReason = "Too many rules in payload"
            )
        }

        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i)
            if (obj == null) {
                errors.add("Row $i is not a JSON object")
                continue
            }
            val forbidden = findForbiddenKey(obj)
            if (forbidden != null) {
                return ParseOutcome(
                    rules = emptyList(),
                    skippedErrors = listOf("Sensitive key rejected in row $i: $forbidden"),
                    securityRejected = true,
                    securityReason = "Rule row contains forbidden key '$forbidden'"
                )
            }
            val pkg = obj.optNonBlank("packageId", "packageName", "package", "pkg") ?: ""
            val label = obj.optNonBlank("appLabel", "appName", "label", "name") ?: pkg
            val extId = obj.optNonBlank("externalRuleId", "ruleId", "id") ?: pkg
            val daily = obj.optLongOrNull("dailyLimitMinutes", "dailyLimitMin", "dailyLimit")
            val weekly = obj.optLongOrNull("weeklyLimitMinutes", "weeklyLimitMin", "weeklyLimit")
            val startMin = obj.optIntOrNull("scheduleStartMinute", "startMinute")
                ?: parseTimeOfDayMinutes(obj.optNonBlank("startTime", "scheduleStart"))
            val endMin = obj.optIntOrNull("scheduleEndMinute", "endMinute")
                ?: parseTimeOfDayMinutes(obj.optNonBlank("endTime", "scheduleEnd"))
            val daysMask = parseDaysMask(obj.opt("activeDaysMask") ?: obj.opt("activeDays") ?: obj.opt("scheduleDaysMask"))
            val breakInterval = obj.optLongOrNull("breakIntervalMinutes", "breakIntervalMin", "sessionLimitMinutes")
            val breakDuration = obj.optLongOrNull("breakDurationMinutes", "breakDurationMin", "cooldownMinutes")
            val updatedAt = parseEpochOrIso(obj.optRawValue("sourceUpdatedAtEpochMs", "updatedAt", "lastModified")) ?: topLevelUpdatedAt
            val tz = obj.optNonBlank("sourceTimeZoneId", "timeZone", "timezone") ?: topLevelTz
            val version = obj.optLongOrNull("sourceVersion", "version") ?: topLevelVersion ?: 1L
            val enabled = if (obj.has("enabled") && !obj.isNull("enabled")) {
                obj.optBoolean("enabled", true)
            } else if (obj.has("enabledInSource") && !obj.isNull("enabledInSource")) {
                obj.optBoolean("enabledInSource", true)
            } else {
                true
            }
            val customSchedules = parseCustomSchedules(obj.optJSONArray("customSchedules") ?: obj.optJSONArray("schedules"))

            val candidate = ExternalTimeRule(
                externalRuleId = extId,
                sourceId = sourceId,
                sourceType = sourceType,
                packageId = pkg,
                appLabel = label,
                dailyLimitMinutes = daily,
                weeklyLimitMinutes = weekly,
                scheduleStartMinute = startMin,
                scheduleEndMinute = endMin,
                activeDaysMask = daysMask,
                customSchedules = customSchedules,
                breakIntervalMinutes = breakInterval,
                breakDurationMinutes = breakDuration,
                sourceUpdatedAtEpochMs = updatedAt,
                sourceTimeZoneId = tz,
                sourceVersion = version,
                enabledInSource = enabled
            )
            val validationError = ExternalTimeSyncEngine.validateRule(candidate)
            if (validationError != null) {
                errors.add(validationError)
            } else {
                rules.add(candidate.copy(contentHash = ExternalTimeSyncEngine.computeContentHash(candidate)))
            }
        }
        return ParseOutcome(rules = rules, skippedErrors = errors)
    }

    fun parseCsv(
        rawCsv: String,
        sourceId: String,
        sourceType: ExternalSourceType
    ): ParseOutcome {
        val lines = rawCsv.lineSequence()
            .map { it.trimEnd('\r') }
            .filter { it.isNotBlank() }
            .toList()
        if (lines.size < 2) {
            return ParseOutcome(emptyList(), listOf("CSV must contain a header row and at least one data row"))
        }
        if (lines.size - 1 > ExternalTimeSyncEngine.MAX_RULES_PER_IMPORT) {
            return ParseOutcome(
                rules = emptyList(),
                skippedErrors = listOf("CSV row count exceeds max limit (${ExternalTimeSyncEngine.MAX_RULES_PER_IMPORT})"),
                securityRejected = true,
                securityReason = "Too many CSV rows"
            )
        }
        val headers = splitCsvLine(lines.first()).map { it.trim().lowercase() }
        val forbiddenHeader = headers.firstOrNull { ExternalTimeSyncEngine.isForbiddenSensitiveKey(it) }
        if (forbiddenHeader != null) {
            return ParseOutcome(
                rules = emptyList(),
                skippedErrors = listOf("Sensitive CSV column rejected: $forbiddenHeader"),
                securityRejected = true,
                securityReason = "CSV contains sensitive column '$forbiddenHeader'"
            )
        }

        val rules = mutableListOf<ExternalTimeRule>()
        val errors = mutableListOf<String>()

        for (rowIdx in 1 until lines.size) {
            val cols = splitCsvLine(lines[rowIdx])
            fun cell(vararg names: String): String? {
                for (name in names) {
                    val idx = headers.indexOf(name.lowercase())
                    if (idx in cols.indices) {
                        val v = cols[idx].trim()
                        if (v.isNotEmpty()) return v
                    }
                }
                return null
            }

            val pkg = cell("packageid", "packagename", "package", "pkg") ?: ""
            val label = cell("applabel", "appname", "label", "name") ?: pkg
            val extId = cell("externalruleid", "ruleid", "id") ?: pkg
            val daily = cell("dailylimitminutes", "dailylimitmin", "dailylimit")?.toLongOrNull()
            val weekly = cell("weeklylimitminutes", "weeklylimitmin", "weeklylimit")?.toLongOrNull()
            val startMin = cell("schedulestartminute", "startminute")?.toIntOrNull()
                ?: parseTimeOfDayMinutes(cell("starttime", "schedulestart"))
            val endMin = cell("scheduleendminute", "endminute")?.toIntOrNull()
                ?: parseTimeOfDayMinutes(cell("endtime", "scheduleend"))
            val daysMask = parseDaysMask(cell("activedaysmask", "activedays", "scheduledaysmask"))
            val breakInterval = cell("breakintervalminutes", "breakintervalmin", "sessionlimitminutes")?.toLongOrNull()
            val breakDuration = cell("breakdurationminutes", "breakdurationmin", "cooldownminutes")?.toLongOrNull()
            val updatedAt = parseEpochOrIso(cell("sourceupdatedatepochms", "updatedat", "lastmodified"))
            val tz = cell("sourcetimezoneid", "timezone")
            val version = cell("sourceversion", "version")?.toLongOrNull() ?: 1L
            val enabledRaw = cell("enabled", "enabledinsource")
            val enabled = enabledRaw?.let { !it.equals("false", true) && it != "0" } ?: true

            val candidate = ExternalTimeRule(
                externalRuleId = extId,
                sourceId = sourceId,
                sourceType = sourceType,
                packageId = pkg,
                appLabel = label,
                dailyLimitMinutes = daily,
                weeklyLimitMinutes = weekly,
                scheduleStartMinute = startMin,
                scheduleEndMinute = endMin,
                activeDaysMask = daysMask,
                breakIntervalMinutes = breakInterval,
                breakDurationMinutes = breakDuration,
                sourceUpdatedAtEpochMs = updatedAt,
                sourceTimeZoneId = tz,
                sourceVersion = version,
                enabledInSource = enabled
            )
            val err = ExternalTimeSyncEngine.validateRule(candidate)
            if (err != null) {
                errors.add("Line ${rowIdx + 1}: $err")
            } else {
                rules.add(candidate.copy(contentHash = ExternalTimeSyncEngine.computeContentHash(candidate)))
            }
        }
        return ParseOutcome(rules = rules, skippedErrors = errors)
    }

    private fun parseCustomSchedules(array: JSONArray?): List<ExternalCustomSchedule> {
        if (array == null) return emptyList()
        val list = mutableListOf<ExternalCustomSchedule>()
        for (i in 0 until array.length().coerceAtMost(14)) {
            val item = array.optJSONObject(i) ?: continue
            val start = item.optIntOrNull("startMinuteOfDay", "startMinute")
                ?: parseTimeOfDayMinutes(item.optNonBlank("startTime"))
                ?: continue
            val end = item.optIntOrNull("endMinuteOfDay", "endMinute")
                ?: parseTimeOfDayMinutes(item.optNonBlank("endTime"))
                ?: continue
            val mask = parseDaysMask(item.opt("activeDaysMask") ?: item.opt("activeDays")) ?: 127
            list.add(ExternalCustomSchedule(start, end, mask))
        }
        return list
    }

    private fun findForbiddenKey(obj: JSONObject): String? {
        val iter = obj.keys()
        while (iter.hasNext()) {
            val k = iter.next()
            if (ExternalTimeSyncEngine.isForbiddenSensitiveKey(k)) return k
        }
        return null
    }

    private fun JSONObject.optNonBlank(vararg keys: String): String? {
        for (key in keys) {
            if (has(key) && !isNull(key)) {
                val value = optString(key, "").trim()
                if (value.isNotEmpty()) return value
            }
        }
        return null
    }

    private fun JSONObject.optLongOrNull(vararg keys: String): Long? {
        for (key in keys) {
            if (has(key) && !isNull(key)) {
                val raw = opt(key)
                when (raw) {
                    is Number -> return raw.toLong()
                    is String -> raw.trim().toLongOrNull()?.let { return it }
                }
            }
        }
        return null
    }

    private fun JSONObject.optIntOrNull(vararg keys: String): Int? =
        optLongOrNull(*keys)?.toInt()

    private fun JSONObject.optRawValue(vararg keys: String): Any? {
        for (key in keys) {
            if (has(key) && !isNull(key)) return opt(key)
        }
        return null
    }

    internal fun parseTimeOfDayMinutes(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val match = Regex("^([01]?\\d|2[0-3]):([0-5]\\d)$").matchEntire(raw.trim()) ?: return null
        val h = match.groupValues[1].toInt()
        val m = match.groupValues[2].toInt()
        return h * 60 + m
    }

    internal fun parseDaysMask(raw: Any?): Int? {
        return when (raw) {
            null -> null
            is Number -> raw.toInt().takeIf { it in 0..127 }
            is JSONArray -> {
                var mask = 0
                for (i in 0 until raw.length()) {
                    val token = raw.opt(i)?.toString()?.trim()?.lowercase().orEmpty()
                    val bit = dayTokenToBit(token) ?: continue
                    mask = mask or (1 shl bit)
                }
                mask
            }
            is String -> {
                val s = raw.trim()
                if (s.isEmpty()) return null
                s.toIntOrNull()?.let { return it.takeIf { v -> v in 0..127 } }
                val tokens = s.split(',', ';', '|', ' ').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
                if (tokens.isEmpty()) return null
                var mask = 0
                var matched = false
                for (token in tokens) {
                    val bit = dayTokenToBit(token) ?: continue
                    mask = mask or (1 shl bit)
                    matched = true
                }
                if (matched) mask else null
            }
            else -> null
        }
    }

    private fun dayTokenToBit(token: String): Int? = when {
        token == "0" || token.startsWith("sun") -> 0
        token == "1" || token.startsWith("mon") -> 1
        token == "2" || token.startsWith("tue") -> 2
        token == "3" || token.startsWith("wed") -> 3
        token == "4" || token.startsWith("thu") -> 4
        token == "5" || token.startsWith("fri") -> 5
        token == "6" || token.startsWith("sat") -> 6
        else -> null
    }

    private fun parseEpochOrIso(raw: Any?): Long? {
        return when (raw) {
            null -> null
            is Number -> raw.toLong().takeIf { it >= 0L }
            is String -> {
                val s = raw.trim()
                if (s.isEmpty()) return null
                s.toLongOrNull()?.let { return it.takeIf { v -> v >= 0L } }
                val patterns = listOf(
                    "yyyy-MM-dd'T'HH:mm:ss'Z'",
                    "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                    "yyyy-MM-dd'T'HH:mm:ssXXX",
                    "yyyy-MM-dd HH:mm:ss",
                    "yyyy-MM-dd"
                )
                for (pattern in patterns) {
                    runCatching {
                        val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                        }
                        sdf.parse(s)?.time
                    }.getOrNull()?.let { return it }
                }
                null
            }
            else -> null
        }
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.setLength(0)
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }
}

/**
 * Adapter 1: Structured JSON/CSV import via Android Storage Access Framework (zero storage permissions).
 */
class SafFileAdapter : ExternalTimeSourceAdapter {
    override val sourceType: ExternalSourceType = ExternalSourceType.SAF_FILE
    override val defaultSourceId: String = "saf_file_default"

    override fun describeCapability(): ExternalSourceCapability = ExternalSourceCapability(
        sourceType = sourceType,
        supported = true,
        status = ExternalConnectionStatus.SUPPORTED_CONNECTED,
        summaryFa = "واردسازی دستی فایل JSON یا CSV از طریق انتخابگر رسمی فایل اندروید (SAF). این مسیر اتصال خودکار نیست.",
        summaryEn = "Manual JSON/CSV import via Android's zero-permission Storage Access Framework. Not an automatic background link.",
        permissionGuideFa = "هیچ مجوز حافظه‌ای لازم نیست؛ فقط فایل خروجی را از انتخابگر رسمی انتخاب کنید.",
        permissionGuideEn = "No storage permission needed; pick your exported file using the system file picker."
    )

    override fun fetch(
        config: ExternalSourceConfig,
        rawPayload: String?,
        decryptedToken: String?
    ): ExternalFetchResult {
        if (rawPayload.isNullOrBlank()) {
            return ExternalFetchResult.Failure(
                status = ExternalConnectionStatus.NOT_CONNECTED,
                messageFa = "هیچ فایلی انتخاب نشده است.",
                messageEn = "No file was selected."
            )
        }
        val outcome = ExternalTimeParser.detectAndParse(
            raw = rawPayload,
            sourceId = config.sourceId.ifBlank { defaultSourceId },
            sourceType = sourceType,
            fileNameHint = config.lastFileName
        )
        if (outcome.securityRejected) {
            return ExternalFetchResult.Failure(
                status = ExternalConnectionStatus.FETCH_ERROR,
                messageFa = "فایل به دلیل امنیتی رد شد: ${outcome.securityReason}",
                messageEn = "File rejected for security: ${outcome.securityReason}",
                isSecurityError = true
            )
        }
        if (outcome.rules.isEmpty()) {
            val detail = outcome.skippedErrors.firstOrNull() ?: "No valid rules found"
            return ExternalFetchResult.Failure(
                status = ExternalConnectionStatus.FETCH_ERROR,
                messageFa = "خطا در خواندن فایل: $detail",
                messageEn = "File parse failed: $detail"
            )
        }
        return ExternalFetchResult.Success(
            rules = outcome.rules,
            isCompleteSnapshot = true,
            payloadHash = ExternalTimeSyncEngine.computePayloadHash(rawPayload),
            sourceLabel = config.lastFileName.ifBlank { "SAF File" }
        )
    }
}

/**
 * Adapter 2: Official Android ACTION_SEND / ACTION_VIEW sharing intent receiver.
 */
class ShareIntentAdapter : ExternalTimeSourceAdapter {
    override val sourceType: ExternalSourceType = ExternalSourceType.SHARE_INTENT
    override val defaultSourceId: String = "share_intent_default"

    override fun describeCapability(): ExternalSourceCapability = ExternalSourceCapability(
        sourceType = sourceType,
        supported = true,
        status = ExternalConnectionStatus.SUPPORTED_CONNECTED,
        summaryFa = "دریافت مستقیم تنظیمات ساختاریافته از طریق منوی اشتراک‌گذاری اندروید (Share / Open With).",
        summaryEn = "Receives structured JSON/CSV rules via official Android Share / Open With intents.",
        permissionGuideFa = "مجوز اضافی نیاز نیست. فقط وقتی ماژول فعال باشد Intentها پردازش می‌شوند.",
        permissionGuideEn = "No extra permission required. Intents are processed only while this module is enabled."
    )

    override fun fetch(
        config: ExternalSourceConfig,
        rawPayload: String?,
        decryptedToken: String?
    ): ExternalFetchResult {
        if (rawPayload.isNullOrBlank()) {
            return ExternalFetchResult.Failure(
                status = ExternalConnectionStatus.NOT_CONNECTED,
                messageFa = "داده‌ای از اشتراک‌گذاری دریافت نشده است.",
                messageEn = "No shared payload received."
            )
        }
        val outcome = ExternalTimeParser.detectAndParse(
            raw = rawPayload,
            sourceId = config.sourceId.ifBlank { defaultSourceId },
            sourceType = sourceType,
            fileNameHint = config.lastFileName
        )
        if (outcome.securityRejected) {
            return ExternalFetchResult.Failure(
                status = ExternalConnectionStatus.FETCH_ERROR,
                messageFa = "داده اشتراکی به دلیل امنیتی رد شد: ${outcome.securityReason}",
                messageEn = "Shared payload rejected for security: ${outcome.securityReason}",
                isSecurityError = true
            )
        }
        if (outcome.rules.isEmpty()) {
            val detail = outcome.skippedErrors.firstOrNull() ?: "No valid rules found"
            return ExternalFetchResult.Failure(
                status = ExternalConnectionStatus.FETCH_ERROR,
                messageFa = "داده اشتراکی معتبر نیست: $detail",
                messageEn = "Invalid shared payload: $detail"
            )
        }
        return ExternalFetchResult.Success(
            rules = outcome.rules,
            isCompleteSnapshot = false,
            payloadHash = ExternalTimeSyncEngine.computePayloadHash(rawPayload),
            sourceLabel = config.lastFileName.ifBlank { "Shared Intent" }
        )
    }
}

/**
 * Adapter 3: Official HTTPS JSON feed/API with optional Bearer token and ETag incremental sync.
 * Uses the shared [AppHttpClient.base] pool to keep RAM/battery overhead minimal.
 */
class HttpsFeedAdapter(
    private val httpClient: OkHttpClient = AppHttpClient.base,
    private val allowLoopbackForTesting: Boolean = false
) : ExternalTimeSourceAdapter {
    override val sourceType: ExternalSourceType = ExternalSourceType.HTTPS_API
    override val defaultSourceId: String = "https_api_default"

    override fun describeCapability(): ExternalSourceCapability = ExternalSourceCapability(
        sourceType = sourceType,
        supported = true,
        status = ExternalConnectionStatus.NOT_CONNECTED,
        summaryFa = "اتصال خودکار یا دستی به فید JSON رسمی از طریق HTTPS با پشتیبانی ETag و توکن رمزنگاری‌شده.",
        summaryEn = "Automatic or manual sync from an official HTTPS JSON feed with ETag caching and Keystore-encrypted token.",
        permissionGuideFa = "فقط آدرس HTTPS معتبر وارد کنید. توکن احراز هویت با Android Keystore (AES-256-GCM) ذخیره می‌شود.",
        permissionGuideEn = "Provide a valid HTTPS endpoint URL. Optional Bearer tokens are encrypted via Android Keystore (AES-256-GCM)."
    )

    internal fun validateEndpointUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return "Endpoint URL is empty"
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return "Malformed URL"
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank()) return "Missing host in URL"

        val isLoopback = host == "127.0.0.1" || host == "localhost" || host == "::1"
        if (allowLoopbackForTesting && isLoopback && (scheme == "http" || scheme == "https")) {
            return null
        }
        if (scheme != "https") {
            return "Only HTTPS URLs are allowed for security"
        }
        if (!allowLoopbackForTesting) {
            val addr = runCatching { InetAddress.getByName(host) }.getOrNull()
            if (addr != null && (addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress || addr.isAnyLocalAddress)) {
                return "Private/local network addresses are blocked for security"
            }
        }
        return null
    }

    override fun fetch(
        config: ExternalSourceConfig,
        rawPayload: String?,
        decryptedToken: String?
    ): ExternalFetchResult {
        val urlErr = validateEndpointUrl(config.endpointUrl)
        if (urlErr != null) {
            return ExternalFetchResult.Failure(
                status = ExternalConnectionStatus.FETCH_ERROR,
                messageFa = "آدرس API از نظر امنیتی رد شد: $urlErr",
                messageEn = "Endpoint rejected: $urlErr",
                isSecurityError = true
            )
        }

        val reqBuilder = Request.Builder()
            .url(config.endpointUrl.trim())
            .get()
            .header("Accept", "application/json")
        if (!decryptedToken.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer ${decryptedToken.trim()}")
        }
        if (config.lastEtag.isNotBlank()) {
            reqBuilder.header("If-None-Match", config.lastEtag.trim())
        }

        return try {
            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                when {
                    response.code == 304 -> ExternalFetchResult.NotModified(
                        etag = response.header("ETag") ?: config.lastEtag
                    )
                    response.code == 401 || response.code == 403 -> ExternalFetchResult.Failure(
                        status = ExternalConnectionStatus.PERMISSION_REQUIRED,
                        messageFa = "دسترسی API رد شد (کد ${response.code}). توکن یا مجوز را بررسی کنید.",
                        messageEn = "API authorization failed (HTTP ${response.code}). Check your token or permissions.",
                        isSecurityError = true
                    )
                    !response.isSuccessful -> ExternalFetchResult.Failure(
                        status = ExternalConnectionStatus.LAST_SYNC_FAILED,
                        messageFa = "پاسخ ناموفق سرور (کد ${response.code}).",
                        messageEn = "Server returned HTTP ${response.code}."
                    )
                    else -> {
                        val contentLength = response.body?.contentLength() ?: -1L
                        if (contentLength > ExternalTimeSyncEngine.MAX_PAYLOAD_BYTES) {
                            return ExternalFetchResult.Failure(
                                status = ExternalConnectionStatus.FETCH_ERROR,
                                messageFa = "حجم پاسخ سرور بیش از حد مجاز است.",
                                messageEn = "Server response exceeds maximum allowed size.",
                                isSecurityError = true
                            )
                        }
                        val source = response.body?.source()
                            ?: return ExternalFetchResult.Failure(
                                status = ExternalConnectionStatus.FETCH_ERROR,
                                messageFa = "پاسخ سرور خالی است.",
                                messageEn = "Server returned an empty body."
                            )
                        source.request((ExternalTimeSyncEngine.MAX_PAYLOAD_BYTES + 1).toLong())
                        val bytes = source.buffer.readByteArray()
                        if (bytes.size > ExternalTimeSyncEngine.MAX_PAYLOAD_BYTES) {
                            return ExternalFetchResult.Failure(
                                status = ExternalConnectionStatus.FETCH_ERROR,
                                messageFa = "حجم پاسخ سرور بیش از حد مجاز است.",
                                messageEn = "Server response exceeds maximum allowed size.",
                                isSecurityError = true
                            )
                        }
                        val bodyText = bytes.toString(Charsets.UTF_8)
                        val hash = ExternalTimeSyncEngine.computePayloadHash(bodyText)
                        val etag = response.header("ETag")
                        if (config.lastPayloadHash.isNotBlank() && hash == config.lastPayloadHash) {
                            return ExternalFetchResult.NotModified(
                                etag = etag,
                                message = "Payload hash unchanged"
                            )
                        }
                        val outcome = ExternalTimeParser.detectAndParse(
                            raw = bodyText,
                            sourceId = config.sourceId.ifBlank { defaultSourceId },
                            sourceType = sourceType,
                            fileNameHint = "feed.json"
                        )
                        if (outcome.securityRejected) {
                            return ExternalFetchResult.Failure(
                                status = ExternalConnectionStatus.FETCH_ERROR,
                                messageFa = "پاسخ به دلیل امنیتی رد شد: ${outcome.securityReason}",
                                messageEn = "Response rejected for security: ${outcome.securityReason}",
                                isSecurityError = true
                            )
                        }
                        if (outcome.rules.isEmpty()) {
                            return ExternalFetchResult.Failure(
                                status = ExternalConnectionStatus.FETCH_ERROR,
                                messageFa = "قانون معتبری در پاسخ یافت نشد: ${outcome.skippedErrors.firstOrNull().orEmpty()}",
                                messageEn = "No valid rules found: ${outcome.skippedErrors.firstOrNull().orEmpty()}"
                            )
                        }
                        ExternalFetchResult.Success(
                            rules = outcome.rules,
                            isCompleteSnapshot = true,
                            payloadHash = hash,
                            etag = etag,
                            sourceLabel = config.endpointUrl.trim()
                        )
                    }
                }
            }
        } catch (e: SSLException) {
            ExternalFetchResult.Failure(
                status = ExternalConnectionStatus.FETCH_ERROR,
                messageFa = "خطای امنیتی گواهی TLS/SSL: ${e.message ?: "connection refused"}",
                messageEn = "TLS/SSL security error: ${e.message ?: "handshake failed"}",
                isSecurityError = true
            )
        } catch (e: IOException) {
            ExternalFetchResult.Failure(
                status = ExternalConnectionStatus.LAST_SYNC_FAILED,
                messageFa = "عدم دسترسی به منبع خارجی: ${e.message ?: "network error"}",
                messageEn = "External source unreachable: ${e.message ?: "network error"}"
            )
        }
    }
}

/**
 * Honest disclosure adapter for Android Digital Wellbeing.
 * Android exposes NO public API to read App Timers or Digital Wellbeing limits.
 */
class DigitalWellbeingUnsupportedAdapter : ExternalTimeSourceAdapter {
    override val sourceType: ExternalSourceType = ExternalSourceType.ANDROID_DIGITAL_WELLBEING
    override val defaultSourceId: String = "android_digital_wellbeing"

    override fun describeCapability(): ExternalSourceCapability = ExternalSourceCapability(
        sourceType = sourceType,
        supported = false,
        status = ExternalConnectionStatus.UNSUPPORTED,
        summaryFa = "اندروید هیچ API عمومی برای خواندن تایمرهای Digital Wellbeing ارائه نمی‌دهد. اتصال جعلی یا استخراج غیررسمی ساخته نشده است؛ از واردسازی فایل JSON/CSV استفاده کنید.",
        summaryEn = "Android offers no public API to read Digital Wellbeing App Timers. No fake connection or scraping is used; import a structured JSON/CSV file instead.",
        permissionGuideFa = "این منبع با مجوزهای رسمی اندروید قابل خواندن نیست. مسیر جایگزین واقعی: «فایل ساختاریافته JSON/CSV».",
        permissionGuideEn = "Cannot be read with public Android permissions. Use the manual Structured File (JSON/CSV) adapter instead."
    )

    override fun fetch(
        config: ExternalSourceConfig,
        rawPayload: String?,
        decryptedToken: String?
    ): ExternalFetchResult = ExternalFetchResult.Failure(
        status = ExternalConnectionStatus.UNSUPPORTED,
        messageFa = "Digital Wellbeing اندروید API عمومی برای خواندن تایمرها ندارد. لطفاً از واردسازی فایل JSON/CSV استفاده کنید.",
        messageEn = "Android Digital Wellbeing has no public App Timer API. Please use manual JSON/CSV file import."
    )
}

/**
 * Registry holding all active ExternalTimeSourceAdapter implementations.
 */
class ExternalAdapterRegistry(
    adapters: List<ExternalTimeSourceAdapter> = listOf(
        SafFileAdapter(),
        ShareIntentAdapter(),
        HttpsFeedAdapter(),
        DigitalWellbeingUnsupportedAdapter()
    )
) {
    private val byType: Map<ExternalSourceType, ExternalTimeSourceAdapter> =
        adapters.associateBy { it.sourceType }

    fun allAdapters(): List<ExternalTimeSourceAdapter> = byType.values.toList()

    fun get(sourceType: ExternalSourceType): ExternalTimeSourceAdapter =
        byType[sourceType] ?: DigitalWellbeingUnsupportedAdapter()

    fun capabilities(): List<ExternalSourceCapability> =
        ExternalSourceType.entries.map { get(it).describeCapability() }
}
