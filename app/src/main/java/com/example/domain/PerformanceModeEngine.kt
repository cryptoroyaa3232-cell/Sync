package com.example.domain

/**
 * Pure-Kotlin 4-mode Performance, Monitoring & Battery Engine.
 * Zero Android dependencies so every priority rule, threshold edge case,
 * legacy migration, and interval invariant is strictly JVM-unit-testable.
 *
 * Device-local invariant: PerformanceMode NEVER alters the shared time balance
 * across linked phones and NEVER overrides another device's local mode.
 */
enum class PerformanceMode(
    val id: String,
    val titleEn: String,
    val titleFa: String,
    val shortTitleEn: String,
    val shortTitleFa: String,
    val descriptionEn: String,
    val descriptionFa: String,
    val batteryCostEn: String,
    val batteryCostFa: String,
    val batteryTier: Int, // 4 = Highest, 1 = Lowest
    val responseSpeedEn: String,
    val responseSpeedFa: String,
    val impactBulletsEn: List<String>,
    val impactBulletsFa: List<String>,
) {
    MAXIMUM_ENFORCEMENT(
        id = "maximum_enforcement",
        titleEn = "Maximum Enforcement",
        titleFa = "حداکثر نظارت",
        shortTitleEn = "Maximum",
        shortTitleFa = "حداکثر",
        descriptionEn = "Fastest restricted-app detection, quicker sync heartbeats, and tighter service health checks within Android OS limits.",
        descriptionFa = "سریع‌ترین تشخیص برنامه‌های محدودشده، همگام‌سازی سریع‌تر و پایش دقیق‌تر سلامت سرویس‌ها در چارچوب محدودیت‌های اندروید.",
        batteryCostEn = "High",
        batteryCostFa = "بالا",
        batteryTier = 4,
        responseSpeedEn = "Fastest (~1–3s)",
        responseSpeedFa = "سریع‌ترین (حدود ۱ تا ۳ ثانیه)",
        impactBulletsEn = listOf(
            "Faster foreground monitoring & enforcement checks",
            "Shorter device heartbeat & status sync intervals",
            "Refreshes usage totals & previous-week trends frequently",
            "Full fluid motion and glass visual effects enabled",
        ),
        impactBulletsFa = listOf(
            "پایش سریع‌تر برنامه‌های فعال و اعمال فوری‌تر محدودیت‌ها",
            "کاهش فاصله ارسال وضعیت و همگام‌سازی دستگاه‌ها",
            "به‌روزرسانی سریع‌تر آمار مصرف و مقایسه هفته قبل",
            "حفظ کامل انیمیشن‌ها و افکت‌های بصری روان",
        ),
    ),
    BALANCED(
        id = "balanced",
        titleEn = "Balanced",
        titleFa = "متعادل",
        shortTitleEn = "Balanced",
        shortTitleFa = "متعادل",
        descriptionEn = "Recommended everyday balance between reliable enforcement, timely sync, smooth motion, and sensible battery use.",
        descriptionFa = "تعادل پیشنهادی روزانه بین نظارت مطمئن، همگام‌سازی به‌موقع، انیمیشن روان و مصرف متعادل باتری.",
        batteryCostEn = "Medium",
        batteryCostFa = "متوسط",
        batteryTier = 3,
        responseSpeedEn = "Fast (~1.5–6s)",
        responseSpeedFa = "سریع (حدود ۱.۵ تا ۶ ثانیه)",
        impactBulletsEn = listOf(
            "Reliable enforcement cadence with adaptive screen-off backoff",
            "Standard cross-device heartbeat intervals",
            "Refreshes usage stats & weekly comparison smoothly",
            "Balanced motion without wasteful background loops",
        ),
        impactBulletsFa = listOf(
            "پایش پایدار همراه با کاهش هوشمند فعالیت در زمان خاموشی صفحه",
            "فاصله استاندارد همگام‌سازی و بررسی سلامت دستگاه‌ها",
            "به‌روزرسانی متعادل آمار روزانه و مقایسه هفته قبل",
            "انیمیشن‌های متعادل بدون حلقه‌های پردازشی اضافی",
        ),
    ),
    OPTIMIZED(
        id = "optimized",
        titleEn = "Optimized",
        titleFa = "بهینه",
        shortTitleEn = "Optimized",
        shortTitleFa = "بهینه",
        descriptionEn = "Lower background wake frequency and lighter visual effects while preserving all core limits, blocking, and security.",
        descriptionFa = "کاهش فعالیت‌های پس‌زمینه و سبک‌سازی افکت‌های بصری همراه با حفظ کامل قوانین، مسدودسازی و امنیت.",
        batteryCostEn = "Low",
        batteryCostFa = "کم",
        batteryTier = 2,
        responseSpeedEn = "Moderate (~3–12s)",
        responseSpeedFa = "متوسط (حدود ۳ تا ۱۲ ثانیه)",
        impactBulletsEn = listOf(
            "Longer background polling & usage scan intervals",
            "Relaxed heartbeat cadence when idle",
            "Core limits and blocking stay active without weakening rules",
            "Decorative animations toned down to lower GPU work",
        ),
        impactBulletsFa = listOf(
            "افزایش فاصله بررسی‌های پس‌زمینه و محاسبه آمار مصرف",
            "ارسال بافاصله‌تر وضعیت دستگاه در حالت بی‌کاری",
            "حفظ کامل قوانین و مسدودسازی بدون هیچ‌گونه تضعیف امنیتی",
            "کاهش انیمیشن‌های تزئینی برای مصرف کمتر پردازنده گرافیکی",
        ),
    ),
    ULTRA_BATTERY_SAVER(
        id = "ultra_battery_saver",
        titleEn = "Ultra Battery Saver",
        titleFa = "صرفه‌جویی حداکثری",
        shortTitleEn = "Ultra Saver",
        shortTitleFa = "صرفه‌جویی شدید",
        descriptionEn = "Minimum background work, longest safe scan intervals, and lite motion for low-battery hours. Response may be delayed.",
        descriptionFa = "حداقل پردازش پس‌زمینه، بیشترین فاصله ایمن پایش و انیمیشن سبک برای شارژ کم؛ ممکن است واکنش‌ها با تأخیر انجام شوند.",
        batteryCostEn = "Very Low",
        batteryCostFa = "بسیار کم",
        batteryTier = 1,
        responseSpeedEn = "Delayed (~5–20s)",
        responseSpeedFa = "با تأخیر (حدود ۵ تا ۲۰ ثانیه)",
        impactBulletsEn = listOf(
            "Longest safe monitoring & screen-off idle intervals",
            "Defers previous-week history scan until opened or charged",
            "Minimal heartbeat cadence; never deletes or pauses rules",
            "Lite motion policy with decorative effects disabled",
        ),
        impactBulletsFa = listOf(
            "طولانی‌ترین فاصله ایمن پایش و استراحت در زمان خاموشی صفحه",
            "تعویق اسکن تاریخچه هفته قبل تا هنگام باز کردن یا اتصال شارژر",
            "حداقل ارسال وضعیت پس‌زمینه؛ قوانین هیچ‌گاه غیرفعال نمی‌شوند",
            "حالت حرکت سبک و غیرفعال‌سازی انیمیشن‌های تزئینی",
        ),
    );

    fun title(isFa: Boolean): String = if (isFa) titleFa else titleEn
    fun shortTitle(isFa: Boolean): String = if (isFa) shortTitleFa else shortTitleEn
    fun description(isFa: Boolean): String = if (isFa) descriptionFa else descriptionEn
    fun batteryCost(isFa: Boolean): String = if (isFa) batteryCostFa else batteryCostEn
    fun responseSpeed(isFa: Boolean): String = if (isFa) responseSpeedFa else responseSpeedEn
    fun impactBullets(isFa: Boolean): List<String> = if (isFa) impactBulletsFa else impactBulletsEn

    fun toConfig(): PerformanceModeConfig = PerformanceModeConfig.forMode(this)

    companion object {
        val DEFAULT: PerformanceMode = BALANCED

        /**
         * Parses stored mode names including legacy 3-tier BatteryProfile raw values:
         * - ECO -> OPTIMIZED
         * - BALANCED -> BALANCED
         * - ULTRA -> ULTRA_BATTERY_SAVER
         * - unknown / null -> BALANCED
         */
        fun fromRaw(raw: String?): PerformanceMode {
            val normalized = raw?.trim()?.uppercase() ?: return DEFAULT
            return when (normalized) {
                "MAXIMUM_ENFORCEMENT", "MAXIMUM", "MAX" -> MAXIMUM_ENFORCEMENT
                "BALANCED" -> BALANCED
                "OPTIMIZED", "ECO" -> OPTIMIZED
                "ULTRA_BATTERY_SAVER", "ULTRA", "ULTRA_SAVER" -> ULTRA_BATTERY_SAVER
                else -> DEFAULT
            }
        }
    }
}

enum class PerformanceMotionPolicy {
    FULL,
    BALANCED,
    BALANCED_LITE,
    LITE;

    val forcesReducedMotion: Boolean
        get() = this == LITE || this == BALANCED_LITE
}

/**
 * Concrete bounded execution intervals for a [PerformanceMode].
 * All values are strictly positive and bounded to avoid infinite loops or
 * runaway CPU wakeups.
 */
data class PerformanceModeConfig(
    val mode: PerformanceMode,
    val pollNoA11yMs: Long,
    val pollWithA11yMs: Long,
    val screenOffIdleMs: Long,
    val usageScanIntervalMs: Long,
    val weeklyScanIntervalMs: Long,
    val uiRefreshIntervalMs: Long,
    val heartbeatIntervalMs: Long,
    val heartbeatIdleMs: Long,
    val includePreviousWeek: Boolean,
    val motionPolicy: PerformanceMotionPolicy,
    val allowDecorativeAnimations: Boolean,
) {
    init {
        require(pollNoA11yMs >= 750L) { "pollNoA11yMs must be safely bounded" }
        require(pollWithA11yMs >= pollNoA11yMs) { "pollWithA11yMs must be >= pollNoA11yMs" }
        require(screenOffIdleMs >= pollWithA11yMs) { "screenOffIdleMs must be >= pollWithA11yMs" }
        require(usageScanIntervalMs >= 10_000L) { "usageScanIntervalMs must be safely bounded" }
        require(weeklyScanIntervalMs >= 60_000L) { "weeklyScanIntervalMs must be safely bounded" }
        require(uiRefreshIntervalMs >= 10_000L) { "uiRefreshIntervalMs must be safely bounded" }
        require(heartbeatIntervalMs >= 15_000L) { "heartbeatIntervalMs must be safely bounded" }
        require(heartbeatIdleMs >= heartbeatIntervalMs) { "heartbeatIdleMs must be >= heartbeatIntervalMs" }
    }

    companion object {
        fun forMode(mode: PerformanceMode): PerformanceModeConfig = when (mode) {
            PerformanceMode.MAXIMUM_ENFORCEMENT -> PerformanceModeConfig(
                mode = mode,
                pollNoA11yMs = 1_500L,
                pollWithA11yMs = 4_500L,
                screenOffIdleMs = 30_000L,
                usageScanIntervalMs = 20_000L,
                weeklyScanIntervalMs = 10 * 60_000L,
                uiRefreshIntervalMs = 25_000L,
                heartbeatIntervalMs = 45_000L,
                heartbeatIdleMs = 120_000L,
                includePreviousWeek = true,
                motionPolicy = PerformanceMotionPolicy.FULL,
                allowDecorativeAnimations = true,
            )
            PerformanceMode.BALANCED -> PerformanceModeConfig(
                mode = mode,
                pollNoA11yMs = 2_500L,
                pollWithA11yMs = 10_000L,
                screenOffIdleMs = 60_000L,
                usageScanIntervalMs = 60_000L,
                weeklyScanIntervalMs = 20 * 60_000L,
                uiRefreshIntervalMs = 60_000L,
                heartbeatIntervalMs = 120_000L,
                heartbeatIdleMs = 300_000L,
                includePreviousWeek = true,
                motionPolicy = PerformanceMotionPolicy.BALANCED,
                allowDecorativeAnimations = false,
            )
            PerformanceMode.OPTIMIZED -> PerformanceModeConfig(
                mode = mode,
                pollNoA11yMs = 4_000L,
                pollWithA11yMs = 20_000L,
                screenOffIdleMs = 120_000L,
                usageScanIntervalMs = 120_000L,
                weeklyScanIntervalMs = 40 * 60_000L,
                uiRefreshIntervalMs = 120_000L,
                heartbeatIntervalMs = 240_000L,
                heartbeatIdleMs = 600_000L,
                includePreviousWeek = true,
                motionPolicy = PerformanceMotionPolicy.BALANCED_LITE,
                allowDecorativeAnimations = false,
            )
            PerformanceMode.ULTRA_BATTERY_SAVER -> PerformanceModeConfig(
                mode = mode,
                pollNoA11yMs = 6_000L,
                pollWithA11yMs = 30_000L,
                screenOffIdleMs = 180_000L,
                usageScanIntervalMs = 180_000L,
                weeklyScanIntervalMs = 90 * 60_000L,
                uiRefreshIntervalMs = 180_000L,
                heartbeatIntervalMs = 360_000L,
                heartbeatIdleMs = 900_000L,
                includePreviousWeek = false,
                motionPolicy = PerformanceMotionPolicy.LITE,
                allowDecorativeAnimations = false,
            )
        }
    }
}

enum class PerformanceRuleSource {
    MANUAL,
    SCHEDULE,
    BATTERY,
    CHARGING,
    SYSTEM_POWER_SAVER,
    DEFAULT;

    fun label(isFa: Boolean): String = when (this) {
        MANUAL -> if (isFa) "انتخاب دستی" else "Manual override"
        SCHEDULE -> if (isFa) "زمان‌بندی فعال" else "Schedule active"
        BATTERY -> if (isFa) "قانون سطح باتری" else "Battery threshold"
        CHARGING -> if (isFa) "هنگام شارژ" else "Charging rule"
        SYSTEM_POWER_SAVER -> if (isFa) "ذخیره انرژی سیستم" else "OS Power Saver"
        DEFAULT -> if (isFa) "پیش‌فرض متعادل" else "Default Balanced"
    }
}

/**
 * Strictly device-local settings governing manual selection and optional
 * consent-gated automation.
 */
data class PerformanceAutomationSettings(
    val selectedMode: PerformanceMode = PerformanceMode.DEFAULT,
    val manualOverrideActive: Boolean = false,
    val autoRulesConsentGranted: Boolean = false,
    val batteryRulesEnabled: Boolean = false,
    val optimizedThresholdPct: Int = DEFAULT_OPTIMIZED_THRESHOLD_PCT,
    val ultraThresholdPct: Int = DEFAULT_ULTRA_THRESHOLD_PCT,
    val chargingModeEnabled: Boolean = false,
    val chargingMode: PerformanceMode = PerformanceMode.BALANCED,
    val scheduleEnabled: Boolean = false,
    val dayStartMin: Int = DEFAULT_DAY_START_MIN,
    val nightStartMin: Int = DEFAULT_NIGHT_START_MIN,
    val dayMode: PerformanceMode = PerformanceMode.BALANCED,
    val nightMode: PerformanceMode = PerformanceMode.OPTIMIZED,
) {
    /** Ensures thresholds are always valid and ultra <= optimized. */
    fun normalized(): PerformanceAutomationSettings {
        val safeOptimized = optimizedThresholdPct.coerceIn(10, 60)
        val safeUltra = ultraThresholdPct.coerceIn(5, safeOptimized)
        val safeDay = dayStartMin.coerceIn(0, MINUTES_PER_DAY - 1)
        val safeNight = nightStartMin.coerceIn(0, MINUTES_PER_DAY - 1)
        return copy(
            optimizedThresholdPct = safeOptimized,
            ultraThresholdPct = safeUltra,
            dayStartMin = safeDay,
            nightStartMin = safeNight,
        )
    }

    companion object {
        const val MINUTES_PER_DAY = 24 * 60
        const val DEFAULT_OPTIMIZED_THRESHOLD_PCT = 30
        const val DEFAULT_ULTRA_THRESHOLD_PCT = 15
        const val DEFAULT_DAY_START_MIN = 7 * 60       // 07:00
        const val DEFAULT_NIGHT_START_MIN = 23 * 60    // 23:00

        fun defaults(): PerformanceAutomationSettings = PerformanceAutomationSettings()
    }
}

data class ResolvedPerformanceState(
    val activeMode: PerformanceMode,
    val config: PerformanceModeConfig,
    val source: PerformanceRuleSource,
    val isAutoSwitched: Boolean,
    val isDelayedByOs: Boolean,
    val awaitingConsentForAutoRules: Boolean,
    val suggestedMode: PerformanceMode?,
    val revertTargetMode: PerformanceMode?,
    val batteryPct: Int?,
    val isCharging: Boolean,
    val isSystemPowerSave: Boolean,
) {
    fun statusReason(isFa: Boolean): String {
        val base = when (source) {
            PerformanceRuleSource.MANUAL ->
                if (isFa) "انتخاب دستی روی این گوشی" else "Manual choice on this device"
            PerformanceRuleSource.SCHEDULE ->
                if (isFa) "اعمال‌شده توسط زمان‌بندی شبانه‌روز" else "Applied by day/night schedule"
            PerformanceRuleSource.BATTERY ->
                if (batteryPct != null) {
                    if (isFa) "اعمال‌شده با سطح باتری $batteryPct٪" else "Applied at $batteryPct% battery"
                } else {
                    if (isFa) "اعمال‌شده توسط قانون باتری" else "Applied by battery rule"
                }
            PerformanceRuleSource.CHARGING ->
                if (isFa) "اعمال‌شده هنگام اتصال شارژر" else "Applied while charging"
            PerformanceRuleSource.SYSTEM_POWER_SAVER ->
                if (isFa) "ذخیره انرژی اندروید فعال است" else "Android Power Saver is active"
            PerformanceRuleSource.DEFAULT ->
                if (isFa) "حالت پیش‌فرض متعادل" else "Default balanced mode"
        }
        return if (isDelayedByOs && source != PerformanceRuleSource.SYSTEM_POWER_SAVER) {
            if (isFa) "$base • محدودیت اندروید ممکن است پاسخ را به تأخیر بیندازد"
            else "$base • OS Power Saver may delay background response"
        } else {
            base
        }
    }
}

/**
 * Deterministic resolver enforcing strict priority order:
 * 1. Manual Override (highest — always respected until user clears/switches)
 * 2. Active Time Schedule (only when enabled AND user consent granted)
 * 3. Battery / Charging Rule (only when enabled AND user consent granted)
 * 4. Default (Balanced) — or user's last selected baseline mode
 *
 * When a rule wants to switch but autoRulesConsentGranted is false, the active
 * mode is NOT mutated; instead `suggestedMode` & `awaitingConsentForAutoRules`
 * are surfaced so the UI can show a transparent banner/prompt.
 */
object PerformanceModeResolver {

    fun isInNightWindow(
        currentMinuteOfDay: Int,
        dayStartMin: Int,
        nightStartMin: Int,
    ): Boolean {
        val m = ((currentMinuteOfDay % PerformanceAutomationSettings.MINUTES_PER_DAY) +
            PerformanceAutomationSettings.MINUTES_PER_DAY) %
            PerformanceAutomationSettings.MINUTES_PER_DAY
        val d = dayStartMin.coerceIn(0, PerformanceAutomationSettings.MINUTES_PER_DAY - 1)
        val n = nightStartMin.coerceIn(0, PerformanceAutomationSettings.MINUTES_PER_DAY - 1)
        if (d == n) return false
        return if (n > d) {
            // Standard: e.g. day 07:00 (420), night 23:00 (1380) -> night is [23:00, 24:00) U [00:00, 07:00)
            m >= n || m < d
        } else {
            // Inverted: e.g. night 01:00 (60), day 09:00 (540) -> night is [01:00, 09:00)
            m in n until d
        }
    }

    fun formatMinuteOfDay(minuteOfDay: Int): String {
        val clamped = ((minuteOfDay % PerformanceAutomationSettings.MINUTES_PER_DAY) +
            PerformanceAutomationSettings.MINUTES_PER_DAY) %
            PerformanceAutomationSettings.MINUTES_PER_DAY
        val h = clamped / 60
        val m = clamped % 60
        return "%02d:%02d".format(h, m)
    }

    fun resolve(
        rawSettings: PerformanceAutomationSettings,
        batteryPct: Int?,
        isCharging: Boolean,
        isSystemPowerSave: Boolean,
        currentMinuteOfDay: Int,
    ): ResolvedPerformanceState {
        val settings = rawSettings.normalized()
        val hasBatteryInfo = batteryPct != null && batteryPct in 0..100

        // Evaluate what schedule / battery / charging rules would pick.
        val scheduleCandidate: PerformanceMode? = if (settings.scheduleEnabled) {
            if (isInNightWindow(currentMinuteOfDay, settings.dayStartMin, settings.nightStartMin)) {
                settings.nightMode
            } else {
                settings.dayMode
            }
        } else {
            null
        }

        val batteryOrChargingCandidate: Pair<PerformanceMode, PerformanceRuleSource>? = when {
            isCharging && settings.chargingModeEnabled ->
                settings.chargingMode to PerformanceRuleSource.CHARGING
            settings.batteryRulesEnabled && isSystemPowerSave && !isCharging ->
                PerformanceMode.ULTRA_BATTERY_SAVER to PerformanceRuleSource.SYSTEM_POWER_SAVER
            settings.batteryRulesEnabled && !isCharging && hasBatteryInfo &&
                batteryPct!! <= settings.ultraThresholdPct ->
                PerformanceMode.ULTRA_BATTERY_SAVER to PerformanceRuleSource.BATTERY
            settings.batteryRulesEnabled && !isCharging && hasBatteryInfo &&
                batteryPct!! <= settings.optimizedThresholdPct ->
                PerformanceMode.OPTIMIZED to PerformanceRuleSource.BATTERY
            else -> null
        }

        // Priority 1: Manual Override (never silently overwritten by automation).
        if (settings.manualOverrideActive) {
            val active = settings.selectedMode
            return ResolvedPerformanceState(
                activeMode = active,
                config = active.toConfig(),
                source = PerformanceRuleSource.MANUAL,
                isAutoSwitched = false,
                isDelayedByOs = isSystemPowerSave && !isCharging,
                awaitingConsentForAutoRules = false,
                suggestedMode = null,
                revertTargetMode = null,
                batteryPct = batteryPct,
                isCharging = isCharging,
                isSystemPowerSave = isSystemPowerSave,
            )
        }

        // Determine highest-priority non-manual rule.
        val candidateMode: PerformanceMode?
        val candidateSource: PerformanceRuleSource?
        when {
            scheduleCandidate != null -> {
                candidateMode = scheduleCandidate
                candidateSource = PerformanceRuleSource.SCHEDULE
            }
            batteryOrChargingCandidate != null -> {
                candidateMode = batteryOrChargingCandidate.first
                candidateSource = batteryOrChargingCandidate.second
            }
            else -> {
                candidateMode = null
                candidateSource = null
            }
        }

        // Consent gate: never auto-switch without explicit user opt-in consent.
        if (candidateMode != null && candidateSource != null) {
            if (settings.autoRulesConsentGranted) {
                return ResolvedPerformanceState(
                    activeMode = candidateMode,
                    config = candidateMode.toConfig(),
                    source = candidateSource,
                    isAutoSwitched = candidateMode != settings.selectedMode || candidateSource != PerformanceRuleSource.DEFAULT,
                    isDelayedByOs = isSystemPowerSave && !isCharging,
                    awaitingConsentForAutoRules = false,
                    suggestedMode = null,
                    revertTargetMode = settings.selectedMode,
                    batteryPct = batteryPct,
                    isCharging = isCharging,
                    isSystemPowerSave = isSystemPowerSave,
                )
            } else {
                // Keep user's selected mode active and surface transparent suggestion.
                val active = settings.selectedMode
                return ResolvedPerformanceState(
                    activeMode = active,
                    config = active.toConfig(),
                    source = if (active == PerformanceMode.DEFAULT) PerformanceRuleSource.DEFAULT else PerformanceRuleSource.MANUAL,
                    isAutoSwitched = false,
                    isDelayedByOs = isSystemPowerSave && !isCharging,
                    awaitingConsentForAutoRules = true,
                    suggestedMode = candidateMode,
                    revertTargetMode = null,
                    batteryPct = batteryPct,
                    isCharging = isCharging,
                    isSystemPowerSave = isSystemPowerSave,
                )
            }
        }

        // Priority 4: Default (or user's baseline selection when rules revert).
        val active = settings.selectedMode
        val source = if (active == PerformanceMode.DEFAULT) {
            PerformanceRuleSource.DEFAULT
        } else {
            PerformanceRuleSource.MANUAL
        }
        return ResolvedPerformanceState(
            activeMode = active,
            config = active.toConfig(),
            source = source,
            isAutoSwitched = false,
            isDelayedByOs = isSystemPowerSave && !isCharging,
            awaitingConsentForAutoRules = false,
            suggestedMode = null,
            revertTargetMode = null,
            batteryPct = batteryPct,
            isCharging = isCharging,
            isSystemPowerSave = isSystemPowerSave,
        )
    }
}
