package com.example.data.model

import androidx.compose.ui.graphics.Color

/**
 * 12 Digital Wellbeing display categories inspired by Samsung Digital Wellbeing.
 * Maps cleanly back to Firestore-validated [AppCategory] enum values when persisting policies.
 */
enum class WellbeingAppCategory(
    val labelFa: String,
    val labelEn: String,
    val colorHex: Long
) {
    SOCIAL("شبکه‌های اجتماعی", "Social", 0xFF3B82F6),
    COMMUNICATION("ارتباطات", "Communication", 0xFF0EA5E9),
    GAMES("بازی‌ها", "Games", 0xFF6366F1),
    ENTERTAINMENT("سرگرمی", "Entertainment", 0xFFEC4899),
    AUDIO("صدا و موسیقی", "Audio", 0xFF8B5CF6),
    VIDEO("ویدئو", "Video", 0xFFEF4444),
    PRODUCTIVITY("بهره‌وری", "Productivity", 0xFF14B8A6),
    EDUCATION("آموزش", "Education", 0xFFF59E0B),
    BROWSERS("مرورگرها", "Browsers", 0xFF2563EB),
    FINANCE("مالی", "Finance", 0xFF10B981),
    HEALTH("سلامت", "Health", 0xFF22C55E),
    TOOLS("ابزارها", "Tools", 0xFF64748B);

    val accentColor: Color
        get() = Color(colorHex)

    fun toAppCategory(): AppCategory = when (this) {
        SOCIAL -> AppCategory.SOCIAL
        COMMUNICATION -> AppCategory.MESSAGING
        GAMES -> AppCategory.GAMES
        ENTERTAINMENT -> AppCategory.ENTERTAINMENT
        AUDIO -> AppCategory.ENTERTAINMENT
        VIDEO -> AppCategory.VIDEO
        PRODUCTIVITY -> AppCategory.WORK
        EDUCATION -> AppCategory.EDUCATION
        BROWSERS -> AppCategory.BROWSERS
        FINANCE -> AppCategory.FINANCE
        HEALTH -> AppCategory.HEALTH
        TOOLS -> AppCategory.OTHER
    }

    companion object {
        fun fromRaw(raw: String?): WellbeingAppCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TOOLS

        fun fromAppCategory(cat: AppCategory): WellbeingAppCategory = when (cat) {
            AppCategory.SOCIAL -> SOCIAL
            AppCategory.MESSAGING -> COMMUNICATION
            AppCategory.GAMES -> GAMES
            AppCategory.ENTERTAINMENT -> ENTERTAINMENT
            AppCategory.VIDEO -> VIDEO
            AppCategory.BROWSERS -> BROWSERS
            AppCategory.EDUCATION -> EDUCATION
            AppCategory.WORK -> PRODUCTIVITY
            AppCategory.FINANCE -> FINANCE
            AppCategory.HEALTH -> HEALTH
            AppCategory.OTHER -> TOOLS
        }
    }
}

/**
 * A single allowed/active schedule window attached to a [LimitTimerRule].
 * @param daysMask bitmask where bit 0 = Sunday, 1 = Monday, ..., 6 = Saturday (127 = every day).
 */
data class TimerSchedule(
    val id: String,
    val startMin: Int = 9 * 60,
    val endMin: Int = 22 * 60,
    val daysMask: Int = 127,
    val enabled: Boolean = true
) {
    fun formattedRange(): String {
        val sh = (startMin / 60).coerceIn(0, 23)
        val sm = (startMin % 60).coerceIn(0, 59)
        val eh = (endMin / 60).coerceIn(0, 23)
        val em = (endMin % 60).coerceIn(0, 59)
        return "%02d:%02d – %02d:%02d".format(sh, sm, eh, em)
    }

    fun formattedDays(isFa: Boolean): String {
        if (daysMask == 127) return if (isFa) "هر روز" else "Every day"
        if (daysMask == 62) return if (isFa) "روزهای کاری" else "Weekdays"
        if (daysMask == 65) return if (isFa) "آخر هفته" else "Weekends"
        val labels = if (isFa) {
            listOf("ی", "د", "س", "چ", "پ", "ج", "ش")
        } else {
            listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        }
        val selected = (0..6).filter { (daysMask and (1 shl it)) != 0 }.map { labels[it] }
        return if (selected.isEmpty()) (if (isFa) "بدون روز" else "No days")
        else selected.joinToString(if (isFa) "، " else ", ")
    }
}

/**
 * Named app timer rule supporting single apps, multiple apps, whole categories,
 * multiple schedules, pre-expiry alert intervals, and advanced FocusSync controls.
 *
 * Each rule cleanly maps onto underlying [AppPolicy] records persisted in Room and Firestore.
 */
enum class PolicySyncScope(val labelFa: String, val labelEn: String) {
    SHARED_ALL("سهمیه مشترک", "Shared Quota"),
    SEPARATE_PER_DEVICE("جداگانه هر گوشی", "Separate/Phone"),
    LOCAL_ONLY("فقط همین گوشی", "This Phone");

    companion object {
        fun fromRaw(raw: String?, fallbackShared: Boolean = true): PolicySyncScope =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: if (fallbackShared) SHARED_ALL else SEPARATE_PER_DEVICE
    }
}

data class LimitTimerRule(
    val id: String,
    val name: String = "",
    val packageIds: List<String> = emptyList(),
    val categories: List<WellbeingAppCategory> = emptyList(),
    val listType: PolicyListType = PolicyListType.LIMITED,
    val dailyLimitMinutes: Long = 60L,
    val weeklyLimitMinutes: Long = 420L,
    val maxLaunchesPerDay: Long = 0L,
    val minCooldownMinutes: Long = 0L,
    val alertMinutesBefore: List<Int> = listOf(1, 5, 10),
    val schedules: List<TimerSchedule> = emptyList(),
    val sharedQuota: Boolean = true,
    val syncScope: PolicySyncScope = PolicySyncScope.SHARED_ALL,
    val targetDeviceIds: List<String> = emptyList(),
    val strictLocked: Boolean = false,
    val holidayExempt: Boolean = false,
    val enabled: Boolean = true,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
) {
    fun primarySchedule(): TimerSchedule? = schedules.firstOrNull { it.enabled } ?: schedules.firstOrNull()

    fun displayTitle(apps: List<InstalledAppInfo>, isFa: Boolean): String {
        if (name.isNotBlank()) return name
        val catNames = categories.map { if (isFa) it.labelFa else it.labelEn }
        val appNames = packageIds.take(3).map { pkg ->
            apps.firstOrNull { it.packageId == pkg }?.label ?: pkg.substringAfterLast('.')
        }
        val combined = (catNames + appNames).distinct()
        return when {
            combined.isEmpty() -> if (isFa) "محدودیت جدید" else "Untitled timer"
            combined.size == 1 -> combined.first()
            else -> combined.take(2).joinToString(if (isFa) "، " else ", ")
        }
    }

    fun effectivePackages(apps: List<InstalledAppInfo>): List<String> {
        val fromCats = if (categories.isEmpty()) emptyList()
        else apps.filter { it.displayCategory in categories }.map { it.packageId }
        return (packageIds + fromCats).distinct()
    }
}
