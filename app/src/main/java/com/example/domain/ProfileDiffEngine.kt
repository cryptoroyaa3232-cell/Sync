package com.example.domain

import com.example.data.model.AppCategory
import com.example.data.model.AppPolicy
import com.example.data.model.PolicyListType
import com.example.data.model.ProfileApplyMode
import com.example.data.model.RuleProfile
import com.example.data.model.RuleProfilePolicySnapshot
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure reusable Rule Profile engine with built-in system presets, JSON serialization,
 * deterministic Merge/Replace diff calculation, and versioned apply generation.
 */
object ProfileDiffEngine {

    enum class DiffKind {
        ADDED,
        MODIFIED,
        DISABLED,
        UNCHANGED
    }

    data class PolicyDiffItem(
        val packageId: String,
        val appLabel: String,
        val kind: DiffKind,
        val oldLimitMinutes: Long?,
        val newLimitMinutes: Long?,
        val oldListType: String?,
        val newListType: String?
    )

    data class ProfileDiffSummary(
        val profileName: String,
        val mode: ProfileApplyMode,
        val addedCount: Int,
        val modifiedCount: Int,
        val disabledCount: Int,
        val unchangedCount: Int,
        val items: List<PolicyDiffItem>
    ) {
        val totalChanges: Int get() = addedCount + modifiedCount + disabledCount
    }

    fun serializeSnapshots(snapshots: List<RuleProfilePolicySnapshot>): String {
        val arr = JSONArray()
        snapshots.forEach { s ->
            arr.put(
                JSONObject()
                    .put("packageId", s.packageId)
                    .put("appLabel", s.appLabel)
                    .put("category", s.category)
                    .put("listType", s.listType)
                    .put("dailyLimitMinutes", s.dailyLimitMinutes)
                    .put("weeklyLimitMinutes", s.weeklyLimitMinutes)
                    .put("sharedQuota", s.sharedQuota)
                    .put("maxLaunchesPerDay", s.maxLaunchesPerDay)
                    .put("minCooldownMinutes", s.minCooldownMinutes)
                    .put("breakIntervalMinutes", s.breakIntervalMinutes)
                    .put("breakDurationMinutes", s.breakDurationMinutes)
                    .put("scheduleStartMin", s.scheduleStartMin)
                    .put("scheduleEndMin", s.scheduleEndMin)
                    .put("scheduleDaysMask", s.scheduleDaysMask)
                    .put("holidayExempt", s.holidayExempt)
                    .put("strictLocked", s.strictLocked)
                    .put("enabled", s.enabled)
            )
        }
        return arr.toString()
    }

    fun parseSnapshots(json: String): List<RuleProfilePolicySnapshot> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        RuleProfilePolicySnapshot(
                            packageId = o.optString("packageId", ""),
                            appLabel = o.optString("appLabel", ""),
                            category = o.optString("category", AppCategory.OTHER.name),
                            listType = o.optString("listType", PolicyListType.LIMITED.name),
                            dailyLimitMinutes = o.optLong("dailyLimitMinutes", 60L),
                            weeklyLimitMinutes = o.optLong("weeklyLimitMinutes", 420L),
                            sharedQuota = o.optBoolean("sharedQuota", true),
                            maxLaunchesPerDay = o.optLong("maxLaunchesPerDay", 0L),
                            minCooldownMinutes = o.optLong("minCooldownMinutes", 0L),
                            breakIntervalMinutes = o.optLong("breakIntervalMinutes", 30L),
                            breakDurationMinutes = o.optLong("breakDurationMinutes", 5L),
                            scheduleStartMin = o.optLong("scheduleStartMin", 0L),
                            scheduleEndMin = o.optLong("scheduleEndMin", 1439L),
                            scheduleDaysMask = o.optLong("scheduleDaysMask", 127L),
                            holidayExempt = o.optBoolean("holidayExempt", false),
                            strictLocked = o.optBoolean("strictLocked", false),
                            enabled = o.optBoolean("enabled", true)
                        )
                    )
                }
            }.filter { it.packageId.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun computeDiff(
        currentPolicies: List<AppPolicy>,
        profile: RuleProfile,
        mode: ProfileApplyMode
    ): ProfileDiffSummary {
        val activeCurrent = currentPolicies
            .filter { !it.isDeleted }
            .associateBy { it.packageId }
        val incoming = parseSnapshots(profile.policiesJson)
        val incomingByPkg = incoming.associateBy { it.packageId }

        val items = mutableListOf<PolicyDiffItem>()
        var added = 0
        var modified = 0
        var disabled = 0
        var unchanged = 0

        incoming.forEach { snap ->
            val existing = activeCurrent[snap.packageId]
            if (existing == null) {
                added++
                items += PolicyDiffItem(
                    packageId = snap.packageId,
                    appLabel = snap.appLabel.ifBlank { snap.packageId },
                    kind = DiffKind.ADDED,
                    oldLimitMinutes = null,
                    newLimitMinutes = snap.dailyLimitMinutes,
                    oldListType = null,
                    newListType = snap.listType
                )
            } else {
                val changed = existing.listType != snap.listType ||
                    existing.dailyLimitMinutes != snap.dailyLimitMinutes ||
                    existing.weeklyLimitMinutes != snap.weeklyLimitMinutes ||
                    existing.scheduleStartMin != snap.scheduleStartMin ||
                    existing.scheduleEndMin != snap.scheduleEndMin ||
                    existing.scheduleDaysMask != snap.scheduleDaysMask ||
                    existing.maxLaunchesPerDay != snap.maxLaunchesPerDay ||
                    existing.enabled != snap.enabled ||
                    existing.strictLocked != snap.strictLocked
                if (changed) {
                    modified++
                    items += PolicyDiffItem(
                        packageId = snap.packageId,
                        appLabel = snap.appLabel.ifBlank { existing.appLabel },
                        kind = DiffKind.MODIFIED,
                        oldLimitMinutes = existing.dailyLimitMinutes,
                        newLimitMinutes = snap.dailyLimitMinutes,
                        oldListType = existing.listType,
                        newListType = snap.listType
                    )
                } else {
                    unchanged++
                    items += PolicyDiffItem(
                        packageId = snap.packageId,
                        appLabel = snap.appLabel.ifBlank { existing.appLabel },
                        kind = DiffKind.UNCHANGED,
                        oldLimitMinutes = existing.dailyLimitMinutes,
                        newLimitMinutes = snap.dailyLimitMinutes,
                        oldListType = existing.listType,
                        newListType = snap.listType
                    )
                }
            }
        }

        if (mode == ProfileApplyMode.REPLACE) {
            activeCurrent.values.forEach { existing ->
                if (existing.packageId !in incomingByPkg && existing.enabled) {
                    disabled++
                    items += PolicyDiffItem(
                        packageId = existing.packageId,
                        appLabel = existing.appLabel.ifBlank { existing.packageId },
                        kind = DiffKind.DISABLED,
                        oldLimitMinutes = existing.dailyLimitMinutes,
                        newLimitMinutes = null,
                        oldListType = existing.listType,
                        newListType = null
                    )
                }
            }
        }

        return ProfileDiffSummary(
            profileName = profile.name,
            mode = mode,
            addedCount = added,
            modifiedCount = modified,
            disabledCount = disabled,
            unchangedCount = unchanged,
            items = items
        )
    }

    /**
     * Produces the exact list of updated AppPolicy rows to persist/sync for a Merge or Replace apply.
     * Increments logical version deterministically so CrossDeviceEngine HLC resolution propagates cleanly.
     */
    fun applyProfile(
        currentPolicies: List<AppPolicy>,
        profile: RuleProfile,
        mode: ProfileApplyMode,
        actorDeviceId: String,
        nowMs: Long
    ): List<AppPolicy> {
        val activeByPkg = currentPolicies.filter { !it.isDeleted }.associateBy { it.packageId }
        val incoming = parseSnapshots(profile.policiesJson)
        val incomingPkgs = incoming.map { it.packageId }.toSet()
        val result = mutableListOf<AppPolicy>()

        incoming.forEach { snap ->
            val existing = activeByPkg[snap.packageId]
            val id = existing?.id?.ifBlank { null } ?: "pol_${snap.packageId.replace('.', '_')}"
            val nextVersion = (existing?.version ?: 0L) + 1L
            result += snap.toAppPolicy(
                policyId = id,
                targetDeviceIds = profile.targetDeviceIds,
                targetGroupId = profile.targetGroupId,
                version = nextVersion,
                actorDeviceId = actorDeviceId,
                nowMs = nowMs
            )
        }

        if (mode == ProfileApplyMode.REPLACE) {
            activeByPkg.values.forEach { existing ->
                if (existing.packageId !in incomingPkgs && existing.enabled) {
                    result += existing.copy(
                        enabled = false,
                        version = existing.version + 1L,
                        updatedByDeviceId = actorDeviceId,
                        mutationId = "prof_dis_${nowMs}_${existing.packageId.hashCode()}",
                        clientUpdatedAtEpochMs = nowMs
                    )
                }
            }
        }

        return result
    }

    fun systemPresets(isFa: Boolean, householdId: String = ""): List<RuleProfile> {
        val studyRules = listOf(
            RuleProfilePolicySnapshot("com.instagram.android", "Instagram", AppCategory.SOCIAL.name, PolicyListType.ALWAYS_BLOCKED.name, 0L, 0L, enabled = true, scheduleStartMin = 8 * 60L, scheduleEndMin = 14 * 60L),
            RuleProfilePolicySnapshot("com.zhiliaoapp.musically", "TikTok", AppCategory.SOCIAL.name, PolicyListType.ALWAYS_BLOCKED.name, 0L, 0L, enabled = true, scheduleStartMin = 8 * 60L, scheduleEndMin = 14 * 60L),
            RuleProfilePolicySnapshot("com.google.android.youtube", "YouTube", AppCategory.VIDEO.name, PolicyListType.LIMITED.name, 30L, 210L, enabled = true)
        )
        val workRules = listOf(
            RuleProfilePolicySnapshot("com.instagram.android", "Instagram", AppCategory.SOCIAL.name, PolicyListType.LIMITED.name, 20L, 120L, scheduleStartMin = 9 * 60L, scheduleEndMin = 17 * 60L),
            RuleProfilePolicySnapshot("org.telegram.messenger", "Telegram", AppCategory.MESSAGING.name, PolicyListType.LIMITED.name, 45L, 300L),
            RuleProfilePolicySnapshot("com.google.android.youtube", "YouTube", AppCategory.VIDEO.name, PolicyListType.LIMITED.name, 30L, 180L)
        )
        val sleepRules = listOf(
            RuleProfilePolicySnapshot("com.instagram.android", "Instagram", AppCategory.SOCIAL.name, PolicyListType.ALWAYS_BLOCKED.name, 0L, 0L, scheduleStartMin = 22 * 60 + 30L, scheduleEndMin = 7 * 60L),
            RuleProfilePolicySnapshot("com.google.android.youtube", "YouTube", AppCategory.VIDEO.name, PolicyListType.ALWAYS_BLOCKED.name, 0L, 0L, scheduleStartMin = 22 * 60 + 30L, scheduleEndMin = 7 * 60L),
            RuleProfilePolicySnapshot("com.zhiliaoapp.musically", "TikTok", AppCategory.SOCIAL.name, PolicyListType.ALWAYS_BLOCKED.name, 0L, 0L, scheduleStartMin = 22 * 60 + 30L, scheduleEndMin = 7 * 60L)
        )
        val vacationRules = listOf(
            RuleProfilePolicySnapshot("com.instagram.android", "Instagram", AppCategory.SOCIAL.name, PolicyListType.LIMITED.name, 90L, 630L, holidayExempt = true),
            RuleProfilePolicySnapshot("com.google.android.youtube", "YouTube", AppCategory.VIDEO.name, PolicyListType.LIMITED.name, 120L, 840L, holidayExempt = true)
        )
        val freeUseRules = listOf(
            RuleProfilePolicySnapshot("com.instagram.android", "Instagram", AppCategory.SOCIAL.name, PolicyListType.ALWAYS_ALLOWED.name, 0L, 0L, enabled = false),
            RuleProfilePolicySnapshot("com.google.android.youtube", "YouTube", AppCategory.VIDEO.name, PolicyListType.ALWAYS_ALLOWED.name, 0L, 0L, enabled = false)
        )
        val examRules = listOf(
            RuleProfilePolicySnapshot("com.instagram.android", "Instagram", AppCategory.SOCIAL.name, PolicyListType.ALWAYS_BLOCKED.name, 0L, 0L, strictLocked = true),
            RuleProfilePolicySnapshot("com.zhiliaoapp.musically", "TikTok", AppCategory.SOCIAL.name, PolicyListType.ALWAYS_BLOCKED.name, 0L, 0L, strictLocked = true),
            RuleProfilePolicySnapshot("org.telegram.messenger", "Telegram", AppCategory.MESSAGING.name, PolicyListType.LIMITED.name, 15L, 90L, strictLocked = true),
            RuleProfilePolicySnapshot("com.google.android.youtube", "YouTube", AppCategory.VIDEO.name, PolicyListType.LIMITED.name, 20L, 120L, strictLocked = true)
        )

        return listOf(
            RuleProfile("preset_study", householdId, if (isFa) "مطالعه" else "Study", if (isFa) "مسدودسازی شبکه‌های اجتماعی و محدودیت ویدیو" else "Block distracting social apps and cap video", "school", "#4F6EF7", true, "", 1L, true, serializeSnapshots(studyRules)),
            RuleProfile("preset_work", householdId, if (isFa) "کار" else "Work", if (isFa) "تمرکز در ساعات اداری با محدودیت متعادل" else "Balanced limits during working hours", "work", "#0EA5E9", true, "", 1L, true, serializeSnapshots(workRules)),
            RuleProfile("preset_sleep", householdId, if (isFa) "خواب" else "Sleep", if (isFa) "قفل شبانه برنامه‌های سرگرمی از ۲۲:۳۰ تا ۷ صبح" else "Overnight lock for entertainment (22:30–07:00)", "bedtime", "#6366F1", true, "", 1L, true, serializeSnapshots(sleepRules)),
            RuleProfile("preset_vacation", householdId, if (isFa) "تعطیلات" else "Vacation", if (isFa) "سهمیه انعطاف‌پذیرتر برای روزهای استراحت" else "Relaxed daily limits for days off", "beach", "#10B981", true, "", 1L, true, serializeSnapshots(vacationRules)),
            RuleProfile("preset_free", householdId, if (isFa) "استفاده آزاد" else "Free Use", if (isFa) "غیرفعال‌سازی موقت محدودیت‌های پیش‌فرض" else "Temporarily disable default app restrictions", "lock_open", "#F59E0B", true, "", 1L, true, serializeSnapshots(freeUseRules)),
            RuleProfile("preset_exam", householdId, if (isFa) "ایام امتحانات" else "Exam Days", if (isFa) "حداکثر تمرکز با قفل سخت‌گیرانه" else "Maximum focus with strict locks", "shield", "#EF4444", true, "", 1L, true, serializeSnapshots(examRules))
        )
    }
}
