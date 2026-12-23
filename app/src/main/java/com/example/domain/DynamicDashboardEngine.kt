package com.example.domain

import kotlin.math.abs

/**
 * 8 thematic families × 5 predefined scenarios each = 40 dynamic Home dashboard states.
 * Pure Kotlin (zero Android/Compose deps) for deterministic JVM verification.
 */
enum class DashboardStateCategory(val labelFa: String, val labelEn: String) {
    QUOTA_BALANCE("سهمیه و تعادل", "Quota & Balance"),
    FOCUS_DEEP_WORK("تمرکز عمیق", "Deep Work"),
    TIME_RHYTHM("ریتم روزانه", "Daily Rhythm"),
    APP_PATTERNS("الگوی مصرف", "Usage Patterns"),
    WEEKLY_TRENDS("روند هفتگی", "Weekly Trends"),
    MULTI_DEVICE_SYNC("دستگاه و همگام‌سازی", "Devices & Sync"),
    BATTERY_PERFORMANCE("عملکرد و باتری", "Battery & Mode"),
    GOVERNANCE_ONBOARDING("قوانین و شروع", "Governance & Start"),
}

enum class DashboardChartType {
    BALANCE_RING,
    HOURLY_PEAK_BARS,
    WEEKLY_GOAL_BARS,
    CUMULATIVE_PACE_LINE,
    APP_SHARE_DONUT,
    USAGE_DELTA_LOLLIPOP,
    UNLOCK_RHYTHM_TIMELINE,
    STREAK_CALENDAR_STRIP,
    DEVICE_DISTRIBUTION_BARS,
    FOCUS_SESSION_ARC,
}

enum class DashboardAccentKind {
    PRIMARY,
    ONLINE,
    WARNING,
    DANGER,
    ACCENT,
}

enum class DashboardActionType {
    OPEN_ANALYTICS,
    OPEN_LIMITS,
    OPEN_FOCUS,
    OPEN_DEVICES,
    OPEN_SETTINGS_PERMISSIONS,
    OPEN_SETTINGS_PERFORMANCE,
    OPEN_TIME_GOVERNANCE,
    OPEN_RULE_PROFILES,
    FORCE_SYNC,
}

enum class DashboardScenarioId {
    // 1. Quota & Balance (1-5)
    S01_CALM_START,
    S02_STEADY_PACE,
    S03_MINDFUL_MIDDAY,
    S04_NEAR_LIMIT,
    S05_LIMIT_REACHED,

    // 2. Focus & Deep Work (6-10)
    S06_FOCUS_STRICT_ACTIVE,
    S07_FOCUS_FLEXIBLE_ACTIVE,
    S08_FOCUS_PAUSED,
    S09_POST_SESSION_MOMENTUM,
    S10_STREAK_SURGE,

    // 3. Time of Day Rhythm (11-15)
    S11_EARLY_DAWN_QUIET,
    S12_MORNING_LAUNCHPAD,
    S13_AFTERNOON_DIP,
    S14_EVENING_WIND_DOWN,
    S15_BEDTIME_GUARD_ACTIVE,

    // 4. App Usage Patterns (16-20)
    S16_PEAK_HOUR_SPIKE,
    S17_FRAGMENTED_CHECKING,
    S18_SINGLE_APP_DOMINANCE,
    S19_BALANCED_APP_SPREAD,
    S20_DIGITAL_SABBATH_ZERO,

    // 5. Weekly Trends & Momentum (21-25)
    S21_WEEKLY_WIN_DOWN,
    S22_GENTLE_IMPROVEMENT,
    S23_FLAT_CONSISTENCY,
    S24_RISING_USAGE_ALERT,
    S25_HEAVY_SURGE_WARNING,

    // 6. Multi-Device & Sync (26-30)
    S26_MULTI_DEVICE_HARMONY,
    S27_OFFLINE_PROTECTED,
    S28_SYNC_QUEUE_PENDING,
    S29_SINGLE_DEVICE_LOCAL,
    S30_DEVICE_DISCONNECTED,

    // 7. Battery & Performance Engine (31-35)
    S31_MAX_ENFORCEMENT_ACTIVE,
    S32_BALANCED_EVERYDAY,
    S33_OPTIMIZED_FLOW,
    S34_ULTRA_SAVER_STATIC,
    S35_BATTERY_AUTO_SUGGESTION,

    // 8. Governance, Rules & Onboarding (36-40)
    S36_PERMISSIONS_SOFT_GUIDE,
    S37_PENDING_TIME_REQUEST,
    S38_RULE_PROFILE_SPOTLIGHT,
    S39_RESERVED_POOL_ACTIVE,
    S40_FIRST_DAY_WELCOME,
}

data class DashboardScenarioSpec(
    val id: DashboardScenarioId,
    val index: Int,
    val category: DashboardStateCategory,
    val titleFa: String,
    val titleEn: String,
    val subtitleFa: String,
    val subtitleEn: String,
    val insightFa: String,
    val insightEn: String,
    val primaryChart: DashboardChartType,
    val secondaryChart: DashboardChartType? = null,
    val accentKind: DashboardAccentKind = DashboardAccentKind.PRIMARY,
    val actionType: DashboardActionType = DashboardActionType.OPEN_ANALYTICS,
    val actionLabelFa: String,
    val actionLabelEn: String,
)

data class DashboardSignals(
    val usedRatio: Float = 0f,
    val usedPercent: Int = 0,
    val totalConsumedMin: Long = 0L,
    val totalDailyQuotaMin: Long = 180L,
    val remainingMin: Long = 180L,
    val activeFocusStrict: Boolean = false,
    val activeFocusFlexible: Boolean = false,
    val activeFocusPaused: Boolean = false,
    val activeFocusElapsedRatio: Float = 0f,
    val activeFocusMinutesLeft: Long = 0L,
    val focusCompletedMinutesToday: Long = 0L,
    val dailyFocusGoalMinutes: Long = 90L,
    val focusStreakDays: Long = 0L,
    val currentHour: Int = 12,
    val bedtimeEnabled: Boolean = false,
    val isBedtimeWindow: Boolean = false,
    val peakHourIndex: Int = 0,
    val peakHourMin: Long = 0L,
    val hourlyMinutes: List<Long> = emptyList(),
    val weeklyMinutes: List<Long> = emptyList(),
    val yesterdayTotalMin: Long = 0L,
    val lastWeekTotalMin: Long = 0L,
    val unlockCountToday: Long = 0L,
    val totalLaunchesToday: Long = 0L,
    val topAppShareRatio: Float = 0f,
    val topAppLabel: String = "",
    val distinctAppsUsedToday: Int = 0,
    val enabledPolicyCount: Int = 0,
    val zeroBlockPolicyCount: Int = 0,
    val devicesCount: Int = 0,
    val onlineCount: Int = 0,
    val pendingQueueCount: Int = 0,
    val isOffline: Boolean = false,
    val reservedTotalMin: Long = 0L,
    val performanceMode: PerformanceMode = PerformanceMode.BALANCED,
    val perfSuggestionActive: Boolean = false,
    val permissionsGranted: Int = 0,
    val permissionsTotal: Int = 7,
    val pendingTimeRequestsCount: Int = 0,
    val hasActiveRuleProfile: Boolean = false,
)

data class DynamicStatItem(
    val labelFa: String,
    val labelEn: String,
    val value: String,
)

data class LabeledValue(
    val label: String,
    val value: Float,
    val secondary: Boolean = false,
)

data class DynamicChartModel(
    val primaryRatio: Float,
    val centerValue: String,
    val centerLabelFa: String,
    val centerLabelEn: String,
    val hourlyBars: List<Long>,
    val peakHourIndex: Int,
    val weeklyBars: List<Long>,
    val dailyGoalMin: Long,
    val cumulativeActual: List<Float>,
    val cumulativeBudget: List<Float>,
    val appSlices: List<LabeledValue>,
    val deltaLeftLabelFa: String,
    val deltaLeftLabelEn: String,
    val deltaLeftValue: Float,
    val deltaRightLabelFa: String,
    val deltaRightLabelEn: String,
    val deltaRightValue: Float,
    val unlockBins: List<Int>,
    val streakDots: List<Boolean>,
    val distributionBars: List<LabeledValue>,
    val stats: List<DynamicStatItem>,
    val isSampleData: Boolean,
)

object DynamicDashboardEngine {

    val allSpecs: List<DashboardScenarioSpec> = listOf(
        // 1. Quota & Balance (1–5)
        DashboardScenarioSpec(
            id = DashboardScenarioId.S01_CALM_START, index = 1, category = DashboardStateCategory.QUOTA_BALANCE,
            titleFa = "شروع آرام روز", titleEn = "Calm Start",
            subtitleFa = "کمتر از ۱۵٪ از سهمیه مصرف شده", subtitleEn = "Under 15% of daily budget used",
            insightFa = "فضای آزاد کافی دارید؛ بهترین زمان برای کار عمیق و حفظ تعادل است.", insightEn = "Plenty of headroom left — ideal time for mindful deep work.",
            primaryChart = DashboardChartType.BALANCE_RING, secondaryChart = null,
            accentKind = DashboardAccentKind.ONLINE, actionType = DashboardActionType.OPEN_FOCUS,
            actionLabelFa = "شروع تمرکز", actionLabelEn = "Start Focus"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S02_STEADY_PACE, index = 2, category = DashboardStateCategory.QUOTA_BALANCE,
            titleFa = "ریتم متعادل امروز", titleEn = "Steady Pace",
            subtitleFa = "مصرف بین ۱۵٪ تا ۵۰٪ سهمیه", subtitleEn = "Using 15%–50% of daily balance",
            insightFa = "روند مصرف شما هماهنگ با هدف روزانه پیش می‌رود.", insightEn = "Your screen-time rhythm aligns comfortably with today's goal.",
            primaryChart = DashboardChartType.BALANCE_RING, secondaryChart = DashboardChartType.HOURLY_PEAK_BARS,
            accentKind = DashboardAccentKind.PRIMARY, actionType = DashboardActionType.OPEN_ANALYTICS,
            actionLabelFa = "جزئیات آمار", actionLabelEn = "View Analytics"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S03_MINDFUL_MIDDAY, index = 3, category = DashboardStateCategory.QUOTA_BALANCE,
            titleFa = "نیمه‌راه آگاهانه", titleEn = "Mindful Midday",
            subtitleFa = "بین ۵۰٪ تا ۷۵٪ سهمیه مصرف شده", subtitleEn = "Between 50%–75% of budget used",
            insightFa = "مقایسه خط مصرف واقعی با بودجه ایده‌آل به مدیریت عصر کمک می‌کند.", insightEn = "Comparing actual pace against ideal budget keeps evening calm.",
            primaryChart = DashboardChartType.CUMULATIVE_PACE_LINE, secondaryChart = DashboardChartType.BALANCE_RING,
            accentKind = DashboardAccentKind.PRIMARY, actionType = DashboardActionType.OPEN_LIMITS,
            actionLabelFa = "بررسی محدودیت‌ها", actionLabelEn = "Review Limits"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S04_NEAR_LIMIT, index = 4, category = DashboardStateCategory.QUOTA_BALANCE,
            titleFa = "نزدیک به سقف امروز", titleEn = "Near Daily Limit",
            subtitleFa = "مصرف از ۷۵٪ گذشته است", subtitleEn = "Over 75% of daily allowance used",
            insightFa = "برای باقی روز یک استراحت کوتاه بدون صفحه‌نمایش پیشنهاد می‌شود.", insightEn = "A short screen-free break helps stretch your remaining balance.",
            primaryChart = DashboardChartType.BALANCE_RING, secondaryChart = DashboardChartType.CUMULATIVE_PACE_LINE,
            accentKind = DashboardAccentKind.WARNING, actionType = DashboardActionType.OPEN_TIME_GOVERNANCE,
            actionLabelFa = "مدیریت زمان", actionLabelEn = "Manage Time"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S05_LIMIT_REACHED, index = 5, category = DashboardStateCategory.QUOTA_BALANCE,
            titleFa = "سهمیه امروز تکمیل شد", titleEn = "Daily Limit Reached",
            subtitleFa = "محافظت سقف روزانه فعال است", subtitleEn = "Daily quota shield is active",
            insightFa = "سقف مشترک یا محدودیت برنامه‌ها به ۱۰۰٪ رسیده است.", insightEn = "Shared quota or enabled app limits have reached 100%.",
            primaryChart = DashboardChartType.BALANCE_RING, secondaryChart = DashboardChartType.APP_SHARE_DONUT,
            accentKind = DashboardAccentKind.DANGER, actionType = DashboardActionType.OPEN_TIME_GOVERNANCE,
            actionLabelFa = "درخواست زمان", actionLabelEn = "Request Time"
        ),

        // 2. Focus & Deep Work (6–10)
        DashboardScenarioSpec(
            id = DashboardScenarioId.S06_FOCUS_STRICT_ACTIVE, index = 6, category = DashboardStateCategory.FOCUS_DEEP_WORK,
            titleFa = "تمرکز سخت‌گیرانه فعال", titleEn = "Strict Focus Active",
            subtitleFa = "حواس‌پرتی‌ها مسدود شده‌اند", subtitleEn = "Distractions are locked out",
            insightFa = "تا پایان این جلسه، برنامه‌های محدودشده قفل می‌مانند.", insightEn = "Blocked apps remain paused until this session completes.",
            primaryChart = DashboardChartType.FOCUS_SESSION_ARC, secondaryChart = null,
            accentKind = DashboardAccentKind.ONLINE, actionType = DashboardActionType.OPEN_FOCUS,
            actionLabelFa = "مشاهده جلسه", actionLabelEn = "Open Session"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S07_FOCUS_FLEXIBLE_ACTIVE, index = 7, category = DashboardStateCategory.FOCUS_DEEP_WORK,
            titleFa = "جلسه تمرکز منعطف", titleEn = "Flexible Focus Active",
            subtitleFa = "همراهی آرام بدون قفل سخت", subtitleEn = "Calm guidance without hard lock",
            insightFa = "پیشرفت جلسه شما به‌صورت پیوسته ثبت می‌شود.", insightEn = "Session progress is tracked smoothly while you stay aware.",
            primaryChart = DashboardChartType.FOCUS_SESSION_ARC, secondaryChart = DashboardChartType.UNLOCK_RHYTHM_TIMELINE,
            accentKind = DashboardAccentKind.PRIMARY, actionType = DashboardActionType.OPEN_FOCUS,
            actionLabelFa = "مدیریت جلسه", actionLabelEn = "Manage Session"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S08_FOCUS_PAUSED, index = 8, category = DashboardStateCategory.FOCUS_DEEP_WORK,
            titleFa = "جلسه تمرکز متوقف است", titleEn = "Focus Paused",
            subtitleFa = "هر زمان آماده بودید ادامه دهید", subtitleEn = "Resume whenever you are ready",
            insightFa = "استراحت کوتاه خوب است؛ برای حفظ ریتم به جلسه برگردید.", insightEn = "A brief pause helps — resume to finish your block.",
            primaryChart = DashboardChartType.FOCUS_SESSION_ARC, secondaryChart = null,
            accentKind = DashboardAccentKind.WARNING, actionType = DashboardActionType.OPEN_FOCUS,
            actionLabelFa = "ادامه تمرکز", actionLabelEn = "Resume Focus"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S09_POST_SESSION_MOMENTUM, index = 9, category = DashboardStateCategory.FOCUS_DEEP_WORK,
            titleFa = "شتاب مثبت پس از تمرکز", titleEn = "Post-Focus Momentum",
            subtitleFa = "هدف تمرکز امروز در حال تکمیل است", subtitleEn = "Daily focus goal progress climbing",
            insightFa = "دقایق تمرکز تکمیل‌شده امروز به تعادل کل هفته کمک می‌کند.", insightEn = "Completed focus minutes today lift your whole weekly balance.",
            primaryChart = DashboardChartType.WEEKLY_GOAL_BARS, secondaryChart = DashboardChartType.STREAK_CALENDAR_STRIP,
            accentKind = DashboardAccentKind.ONLINE, actionType = DashboardActionType.OPEN_FOCUS,
            actionLabelFa = "جلسه بعدی", actionLabelEn = "Next Session"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S10_STREAK_SURGE, index = 10, category = DashboardStateCategory.FOCUS_DEEP_WORK,
            titleFa = "روند پیوستگی عالی", titleEn = "Focus Streak Surge",
            subtitleFa = "چند روز متوالی با نظم دیجیتال", subtitleEn = "Consecutive mindful days running",
            insightFa = "تداوم کوچک روزانه بسیار مؤثرتر از سخت‌گیری‌های مقطعی است.", insightEn = "Small daily consistency beats occasional strict resets.",
            primaryChart = DashboardChartType.STREAK_CALENDAR_STRIP, secondaryChart = DashboardChartType.BALANCE_RING,
            accentKind = DashboardAccentKind.ONLINE, actionType = DashboardActionType.OPEN_ANALYTICS,
            actionLabelFa = "مشاهده روند", actionLabelEn = "View Trend"
        ),

        // 3. Time of Day Rhythm (11–15)
        DashboardScenarioSpec(
            id = DashboardScenarioId.S11_EARLY_DAWN_QUIET, index = 11, category = DashboardStateCategory.TIME_RHYTHM,
            titleFa = "بامداد آرام و کم‌سر‌وصدا", titleEn = "Early Dawn Quiet",
            subtitleFa = "ساعات استراحت عمیق بامداد", subtitleEn = "Quiet overnight hours",
            insightFa = "مصرف کم در ساعات بامداد کیفیت خواب و انرژی صبح را بالا می‌برد.", insightEn = "Low late-night screen time protects deeper sleep and energy.",
            primaryChart = DashboardChartType.HOURLY_PEAK_BARS, secondaryChart = null,
            accentKind = DashboardAccentKind.ACCENT, actionType = DashboardActionType.OPEN_ANALYTICS,
            actionLabelFa = "گزارش شبانه", actionLabelEn = "Night Report"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S12_MORNING_LAUNCHPAD, index = 12, category = DashboardStateCategory.TIME_RHYTHM,
            titleFa = "نقطه شروع صبحگاهی", titleEn = "Morning Launchpad",
            subtitleFa = "برنامه‌ریزی ملایم برای کل روز", subtitleEn = "Set a calm tone for today",
            insightFa = "تقسیم سهمیه بین صبح و عصر از جهش مصرف شبانه جلوگیری می‌کند.", insightEn = "Spacing usage across the day keeps evening spikes away.",
            primaryChart = DashboardChartType.BALANCE_RING, secondaryChart = DashboardChartType.CUMULATIVE_PACE_LINE,
            accentKind = DashboardAccentKind.PRIMARY, actionType = DashboardActionType.OPEN_FOCUS,
            actionLabelFa = "تمرکز صبح", actionLabelEn = "Morning Focus"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S13_AFTERNOON_DIP, index = 13, category = DashboardStateCategory.TIME_RHYTHM,
            titleFa = "میانه روز و بازبینی ریتم", titleEn = "Afternoon Check-In",
            subtitleFa = "مرور ساعات پرمصرف تا این لحظه", subtitleEn = "Snapshot of peak hours so far",
            insightFa = "ساعات اوج مصرف معمولاً در بازه استراحت ظهر رخ می‌دهد.", insightEn = "Short midday drifts often explain sudden afternoon totals.",
            primaryChart = DashboardChartType.HOURLY_PEAK_BARS, secondaryChart = DashboardChartType.BALANCE_RING,
            accentKind = DashboardAccentKind.PRIMARY, actionType = DashboardActionType.OPEN_ANALYTICS,
            actionLabelFa = "تحلیل ساعات", actionLabelEn = "Hourly View"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S14_EVENING_WIND_DOWN, index = 14, category = DashboardStateCategory.TIME_RHYTHM,
            titleFa = "آرام‌سازی عصر و شب", titleEn = "Evening Wind-Down",
            subtitleFa = "کاهش تدریجی کار با صفحه‌نمایش", subtitleEn = "Tapering screen time calmly",
            insightFa = "کاهش مصرف در دو ساعت مانده به خواب، ذهن را آرام‌تر می‌کند.", insightEn = "Easing off bright apps before bed helps your mind settle.",
            primaryChart = DashboardChartType.CUMULATIVE_PACE_LINE, secondaryChart = DashboardChartType.HOURLY_PEAK_BARS,
            accentKind = DashboardAccentKind.ACCENT, actionType = DashboardActionType.OPEN_FOCUS,
            actionLabelFa = "استراحت کوتاه", actionLabelEn = "Wind Down"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S15_BEDTIME_GUARD_ACTIVE, index = 15, category = DashboardStateCategory.TIME_RHYTHM,
            titleFa = "محافظ خواب فعال است", titleEn = "Bedtime Guard Active",
            subtitleFa = "ساعت خواب و سکوت شبانه", subtitleEn = "Overnight calm protection window",
            insightFa = "زمان استراحت شبانه در جریان است؛ صبح با انرژی تازه برگردید.", insightEn = "Quiet bedtime hours are active to protect restful sleep.",
            primaryChart = DashboardChartType.BALANCE_RING, secondaryChart = DashboardChartType.STREAK_CALENDAR_STRIP,
            accentKind = DashboardAccentKind.ACCENT, actionType = DashboardActionType.OPEN_ANALYTICS,
            actionLabelFa = "خلاصه امروز", actionLabelEn = "Today Summary"
        ),

        // 4. App Usage Patterns (16–20)
        DashboardScenarioSpec(
            id = DashboardScenarioId.S16_PEAK_HOUR_SPIKE, index = 16, category = DashboardStateCategory.APP_PATTERNS,
            titleFa = "جهش در ساعت اوج", titleEn = "Peak-Hour Spike",
            subtitleFa = "تمرکز بالای مصرف در یک ساعت مشخص", subtitleEn = "Concentrated usage in one hour",
            insightFa = "شناسایی ساعت اوج کمک می‌کند فقط همان بازه را محدود کنید.", insightEn = "Pinpointing your peak hour lets you set smarter limits.",
            primaryChart = DashboardChartType.HOURLY_PEAK_BARS, secondaryChart = DashboardChartType.APP_SHARE_DONUT,
            accentKind = DashboardAccentKind.WARNING, actionType = DashboardActionType.OPEN_LIMITS,
            actionLabelFa = "تنظیم سقف", actionLabelEn = "Tune Limits"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S17_FRAGMENTED_CHECKING, index = 17, category = DashboardStateCategory.APP_PATTERNS,
            titleFa = "چک‌کردن‌های پراکنده", titleEn = "Fragmented Checking",
            subtitleFa = "تعداد بالای قفل‌گشایی و اجرا", subtitleEn = "Frequent quick phone unlocks",
            insightFa = "کاهش دفعات قفل‌گشایی، تمرکز ذهنی را سریع‌تر بازیابی می‌کند.", insightEn = "Batching notifications cuts distracting micro-checks.",
            primaryChart = DashboardChartType.UNLOCK_RHYTHM_TIMELINE, secondaryChart = DashboardChartType.HOURLY_PEAK_BARS,
            accentKind = DashboardAccentKind.WARNING, actionType = DashboardActionType.OPEN_FOCUS,
            actionLabelFa = "قفل موقت", actionLabelEn = "Quiet Block"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S18_SINGLE_APP_DOMINANCE, index = 18, category = DashboardStateCategory.APP_PATTERNS,
            titleFa = "سلطه یک برنامه بر امروز", titleEn = "Single-App Dominance",
            subtitleFa = "بیش از ۵۵٪ مصرف از یک برنامه است", subtitleEn = "One app accounts for over 55%",
            insightFa = "یک محدودیت هدفمند روی برنامه غالب، کل تراز روز را متعادل می‌کند.", insightEn = "One focused cap on the top app frees up major time.",
            primaryChart = DashboardChartType.APP_SHARE_DONUT, secondaryChart = DashboardChartType.BALANCE_RING,
            accentKind = DashboardAccentKind.WARNING, actionType = DashboardActionType.OPEN_LIMITS,
            actionLabelFa = "محدودسازی", actionLabelEn = "Cap Top App"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S19_BALANCED_APP_SPREAD, index = 19, category = DashboardStateCategory.APP_PATTERNS,
            titleFa = "توزیع متوازن برنامه‌ها", titleEn = "Balanced App Spread",
            subtitleFa = "هیچ برنامه‌ای سهم افراطی ندارد", subtitleEn = "Healthy split across apps",
            insightFa = "پراکندگی متعادل نشانه استفاده آگاهانه و هدفمند است.", insightEn = "Even distribution across apps reflects intentional use.",
            primaryChart = DashboardChartType.APP_SHARE_DONUT, secondaryChart = DashboardChartType.WEEKLY_GOAL_BARS,
            accentKind = DashboardAccentKind.ONLINE, actionType = DashboardActionType.OPEN_ANALYTICS,
            actionLabelFa = "مشاهده برنامه‌ها", actionLabelEn = "Top Apps"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S20_DIGITAL_SABBATH_ZERO, index = 20, category = DashboardStateCategory.APP_PATTERNS,
            titleFa = "روز پاک دیجیتال", titleEn = "Digital Sabbath",
            subtitleFa = "مصرف امروز صفر ثبت شده است", subtitleEn = "Zero screen time recorded today",
            insightFa = "آرامش کامل دیجیتال؛ هر زمان نیاز بود، قوانین آماده محافظت هستند.", insightEn = "A spotless quiet day — limits stay ready whenever you need.",
            primaryChart = DashboardChartType.STREAK_CALENDAR_STRIP, secondaryChart = DashboardChartType.BALANCE_RING,
            accentKind = DashboardAccentKind.ONLINE, actionType = DashboardActionType.OPEN_LIMITS,
            actionLabelFa = "مرور قوانین", actionLabelEn = "Review Rules"
        ),

        // 5. Weekly Trends & Momentum (21–25)
        DashboardScenarioSpec(
            id = DashboardScenarioId.S21_WEEKLY_WIN_DOWN, index = 21, category = DashboardStateCategory.WEEKLY_TRENDS,
            titleFa = "برد بزرگ هفتگی", titleEn = "Big Weekly Win",
            subtitleFa = "کاهش ۱۵٪ یا بیشتر نسبت به هفته قبل", subtitleEn = "Down 15%+ versus last week",
            insightFa = "عملکرد فوق‌العاده؛ روند کاهشی خود را با همین آرامش حفظ کنید.", insightEn = "Strong drop in screen time — keep this gentle rhythm going.",
            primaryChart = DashboardChartType.WEEKLY_GOAL_BARS, secondaryChart = DashboardChartType.USAGE_DELTA_LOLLIPOP,
            accentKind = DashboardAccentKind.ONLINE, actionType = DashboardActionType.OPEN_ANALYTICS,
            actionLabelFa = "گزارش هفتگی", actionLabelEn = "Weekly Report"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S22_GENTLE_IMPROVEMENT, index = 22, category = DashboardStateCategory.WEEKLY_TRENDS,
            titleFa = "بهبود ملایم و پایدار", titleEn = "Gentle Improvement",
            subtitleFa = "کاهش ۵٪ تا ۱۵٪ در مقایسه هفتگی", subtitleEn = "5%–15% lighter than last week",
            insightFa = "پیشرفت پیوسته و کم‌فشار ماندگارترین تغییر عادت است.", insightEn = "Steady, gentle gains build habits that actually last.",
            primaryChart = DashboardChartType.USAGE_DELTA_LOLLIPOP, secondaryChart = DashboardChartType.WEEKLY_GOAL_BARS,
            accentKind = DashboardAccentKind.ONLINE, actionType = DashboardActionType.OPEN_ANALYTICS,
            actionLabelFa = "جزئیات تغییر", actionLabelEn = "See Delta"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S23_FLAT_CONSISTENCY, index = 23, category = DashboardStateCategory.WEEKLY_TRENDS,
            titleFa = "ثبات و تعادل هفتگی", titleEn = "Steady Weekly Rhythm",
            subtitleFa = "مصرف نزدیک به میانگین هفته قبل", subtitleEn = "Consistent within ±5% of last week",
            insightFa = "ریتم شما قابل پیش‌بینی و باثبات است.", insightEn = "Your weekly rhythm is calm, steady, and predictable.",
            primaryChart = DashboardChartType.WEEKLY_GOAL_BARS, secondaryChart = null,
            accentKind = DashboardAccentKind.PRIMARY, actionType = DashboardActionType.OPEN_ANALYTICS,
            actionLabelFa = "مقایسه کامل", actionLabelEn = "Compare"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S24_RISING_USAGE_ALERT, index = 24, category = DashboardStateCategory.WEEKLY_TRENDS,
            titleFa = "هشدار رشد ملایم مصرف", titleEn = "Rising Usage Alert",
            subtitleFa = "افزایش ۱۵٪ تا ۳۰٪ نسبت به دیروز", subtitleEn = "Up 15%–30% over baseline",
            insightFa = "بررسی یک برنامه پرمصرف می‌تواند روند را به تعادل برگرداند.", insightEn = "Checking your top app helps nudge usage back down.",
            primaryChart = DashboardChartType.USAGE_DELTA_LOLLIPOP, secondaryChart = DashboardChartType.HOURLY_PEAK_BARS,
            accentKind = DashboardAccentKind.WARNING, actionType = DashboardActionType.OPEN_LIMITS,
            actionLabelFa = "اصلاح سقف‌ها", actionLabelEn = "Adjust Caps"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S25_HEAVY_SURGE_WARNING, index = 25, category = DashboardStateCategory.WEEKLY_TRENDS,
            titleFa = "جهش سنگین مصرف", titleEn = "Heavy Usage Surge",
            subtitleFa = "بیش از ۳۰٪ افزایش نسبت به الگو", subtitleEn = "Over 30% above recent baseline",
            insightFa = "فعال‌سازی یک جلسه تمرکز کوتاه کمک می‌کند کنترل را پس بگیرید.", insightEn = "Starting a short reset block helps regain calm control.",
            primaryChart = DashboardChartType.USAGE_DELTA_LOLLIPOP, secondaryChart = DashboardChartType.APP_SHARE_DONUT,
            accentKind = DashboardAccentKind.DANGER, actionType = DashboardActionType.OPEN_FOCUS,
            actionLabelFa = "شروع بازنشانی", actionLabelEn = "Reset Focus"
        ),

        // 6. Multi-Device & Sync (26–30)
        DashboardScenarioSpec(
            id = DashboardScenarioId.S26_MULTI_DEVICE_HARMONY, index = 26, category = DashboardStateCategory.MULTI_DEVICE_SYNC,
            titleFa = "هماهنگی چنددستگاهی", titleEn = "Multi-Device Harmony",
            subtitleFa = "همه دستگاه‌های متصل آنلاین هستند", subtitleEn = "Linked devices synced in harmony",
            insightFa = "سهمیه مشترک بین گوشی‌های متصل به‌طور دقیق همگام است.", insightEn = "Shared screen-time quota stays synchronized across phones.",
            primaryChart = DashboardChartType.DEVICE_DISTRIBUTION_BARS, secondaryChart = DashboardChartType.BALANCE_RING,
            accentKind = DashboardAccentKind.ONLINE, actionType = DashboardActionType.OPEN_DEVICES,
            actionLabelFa = "دستگاه‌ها", actionLabelEn = "Devices"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S27_OFFLINE_PROTECTED, index = 27, category = DashboardStateCategory.MULTI_DEVICE_SYNC,
            titleFa = "حالت آفلاین محافظت‌شده", titleEn = "Offline Protected",
            subtitleFa = "قوانین محلی و سهمیه رزرو فعال است", subtitleEn = "Local rules & reserve guard active",
            insightFa = "بدون نیاز به اینترنت، محدودیت‌ها روی همین گوشی اجرا می‌شوند.", insightEn = "Local rules and reserved pool keep enforcing without internet.",
            primaryChart = DashboardChartType.BALANCE_RING, secondaryChart = DashboardChartType.DEVICE_DISTRIBUTION_BARS,
            accentKind = DashboardAccentKind.ACCENT, actionType = DashboardActionType.FORCE_SYNC,
            actionLabelFa = "تلاش همگام‌سازی", actionLabelEn = "Retry Sync"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S28_SYNC_QUEUE_PENDING, index = 28, category = DashboardStateCategory.MULTI_DEVICE_SYNC,
            titleFa = "تغییرات در صف ارسال", titleEn = "Sync Queue Pending",
            subtitleFa = "تغییرات محلی منتظر ارسال هستند", subtitleEn = "Local updates queued for sync",
            insightFa = "به‌محض اتصال پایدار، همه رکوردها به‌صورت خودکار ارسال می‌شوند.", insightEn = "Queued changes upload automatically once connection returns.",
            primaryChart = DashboardChartType.DEVICE_DISTRIBUTION_BARS, secondaryChart = DashboardChartType.HOURLY_PEAK_BARS,
            accentKind = DashboardAccentKind.WARNING, actionType = DashboardActionType.FORCE_SYNC,
            actionLabelFa = "همگام‌سازی فوری", actionLabelEn = "Sync Now"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S29_SINGLE_DEVICE_LOCAL, index = 29, category = DashboardStateCategory.MULTI_DEVICE_SYNC,
            titleFa = "مدیریت محلی تک‌دستگاه", titleEn = "Local Single-Device",
            subtitleFa = "ساده، سریع و مستقل روی همین گوشی", subtitleEn = "Fast private mode on this phone",
            insightFa = "تمام آمار و قوانین به‌صورت مستقل روی این دستگاه ذخیره می‌شوند.", insightEn = "Rules and history run independently right on this device.",
            primaryChart = DashboardChartType.BALANCE_RING, secondaryChart = DashboardChartType.HOURLY_PEAK_BARS,
            accentKind = DashboardAccentKind.PRIMARY, actionType = DashboardActionType.OPEN_DEVICES,
            actionLabelFa = "اتصال دستگاه", actionLabelEn = "Link Device"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S30_DEVICE_DISCONNECTED, index = 30, category = DashboardStateCategory.MULTI_DEVICE_SYNC,
            titleFa = "دستگاه متصل آفلاین است", titleEn = "Linked Device Offline",
            subtitleFa = "یکی از دستگاه‌های گروه در دسترس نیست", subtitleEn = "One or more group devices offline",
            insightFa = "وضعیت سلامت و آخرین زمان اتصال را در مرکز دستگاه‌ها بررسی کنید.", insightEn = "Check device health and last heartbeat in Devices.",
            primaryChart = DashboardChartType.DEVICE_DISTRIBUTION_BARS, secondaryChart = null,
            accentKind = DashboardAccentKind.WARNING, actionType = DashboardActionType.OPEN_DEVICES,
            actionLabelFa = "بررسی سلامت", actionLabelEn = "Check Health"
        ),

        // 7. Battery & Performance Engine (31–35)
        DashboardScenarioSpec(
            id = DashboardScenarioId.S31_MAX_ENFORCEMENT_ACTIVE, index = 31, category = DashboardStateCategory.BATTERY_PERFORMANCE,
            titleFa = "حداکثر نظارت فعال", titleEn = "Maximum Enforcement",
            subtitleFa = "سریع‌ترین تشخیص و واکنش در لحظه", subtitleEn = "Fastest real-time detection cadence",
            insightFa = "نظارت با حساسیت بالا فعال است و مصرف باتری بیشتری دارد.", insightEn = "Fastest enforcement cadence active — higher battery use.",
            primaryChart = DashboardChartType.BALANCE_RING, secondaryChart = DashboardChartType.HOURLY_PEAK_BARS,
            accentKind = DashboardAccentKind.DANGER, actionType = DashboardActionType.OPEN_SETTINGS_PERFORMANCE,
            actionLabelFa = "تنظیم حالت", actionLabelEn = "Tune Mode"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S32_BALANCED_EVERYDAY, index = 32, category = DashboardStateCategory.BATTERY_PERFORMANCE,
            titleFa = "عملکرد متعادل روزمره", titleEn = "Balanced Performance",
            subtitleFa = "تعادل بهینه بین دقت و مصرف باتری", subtitleEn = "Balanced speed and battery draw",
            insightFa = "بهترین انتخاب برای استفاده روزانه با انیمیشن و واکنش آرام.", insightEn = "Recommended everyday mix of responsiveness and efficiency.",
            primaryChart = DashboardChartType.BALANCE_RING, secondaryChart = DashboardChartType.WEEKLY_GOAL_BARS,
            accentKind = DashboardAccentKind.PRIMARY, actionType = DashboardActionType.OPEN_SETTINGS_PERFORMANCE,
            actionLabelFa = "حالت‌های باتری", actionLabelEn = "Battery Modes"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S33_OPTIMIZED_FLOW, index = 33, category = DashboardStateCategory.BATTERY_PERFORMANCE,
            titleFa = "جریان بهینه و کم‌مصرف", titleEn = "Optimized Low-Power",
            subtitleFa = "کاهش کار پس‌زمینه برای دوام بیشتر", subtitleEn = "Lighter polling for longer battery",
            insightFa = "قوانین مسدودسازی کامل فعال‌اند و مصرف انرژی کاهش یافته است.", insightEn = "All rules stay active with lighter background sampling.",
            primaryChart = DashboardChartType.CUMULATIVE_PACE_LINE, secondaryChart = DashboardChartType.BALANCE_RING,
            accentKind = DashboardAccentKind.ONLINE, actionType = DashboardActionType.OPEN_SETTINGS_PERFORMANCE,
            actionLabelFa = "تنظیم عملکرد", actionLabelEn = "Performance"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S34_ULTRA_SAVER_STATIC, index = 34, category = DashboardStateCategory.BATTERY_PERFORMANCE,
            titleFa = "ذخیره فوق‌العاده باتری", titleEn = "Ultra Battery Saver",
            subtitleFa = "نمایش ایستا بدون انیمیشن اضافی", subtitleEn = "Static charts with zero extra motion",
            insightFa = "حداقل مصرف منابع و کاملاً سازگار با محدودیت‌های شدید باتری.", insightEn = "Static, ultra-light display built to conserve battery.",
            primaryChart = DashboardChartType.BALANCE_RING, secondaryChart = null,
            accentKind = DashboardAccentKind.ACCENT, actionType = DashboardActionType.OPEN_SETTINGS_PERFORMANCE,
            actionLabelFa = "تغییر حالت", actionLabelEn = "Switch Mode"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S35_BATTERY_AUTO_SUGGESTION, index = 35, category = DashboardStateCategory.BATTERY_PERFORMANCE,
            titleFa = "پیشنهاد تغییر حالت باتری", titleEn = "Battery Mode Suggestion",
            subtitleFa = "شرایط باتری یا زمان‌بندی مهیاست", subtitleEn = "Rule qualifies for a calmer mode",
            insightFa = "برای افزایش دوام شارژ می‌توانید حالت عملکرد را بهینه‌تر کنید.", insightEn = "Switching to a calmer mode can stretch remaining charge.",
            primaryChart = DashboardChartType.DEVICE_DISTRIBUTION_BARS, secondaryChart = DashboardChartType.BALANCE_RING,
            accentKind = DashboardAccentKind.WARNING, actionType = DashboardActionType.OPEN_SETTINGS_PERFORMANCE,
            actionLabelFa = "مشاهده پیشنهاد", actionLabelEn = "Review"
        ),

        // 8. Governance, Rules & Onboarding (36–40)
        DashboardScenarioSpec(
            id = DashboardScenarioId.S36_PERMISSIONS_SOFT_GUIDE, index = 36, category = DashboardStateCategory.GOVERNANCE_ONBOARDING,
            titleFa = "آمادگی حفاظت سیستم", titleEn = "Protection Readiness",
            subtitleFa = "بخشی از مجوزهای سیستمی هنوز کامل نیست", subtitleEn = "Some system permissions need setup",
            insightFa = "جزئیات کامل ۷ مجوز و راهنمای برند گوشی در تنظیمات قرار دارد.", insightEn = "Full 7-permission matrix and OEM guide live in Settings.",
            primaryChart = DashboardChartType.DEVICE_DISTRIBUTION_BARS, secondaryChart = DashboardChartType.BALANCE_RING,
            accentKind = DashboardAccentKind.WARNING, actionType = DashboardActionType.OPEN_SETTINGS_PERMISSIONS,
            actionLabelFa = "تنظیم مجوزها", actionLabelEn = "Setup"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S37_PENDING_TIME_REQUEST, index = 37, category = DashboardStateCategory.GOVERNANCE_ONBOARDING,
            titleFa = "درخواست زمان در انتظار", titleEn = "Pending Time Request",
            subtitleFa = "درخواست اضافه زمان ثبت شده است", subtitleEn = "Extra time request awaits review",
            insightFa = "جزئیات و تاریخچه تغییر سهمیه را در پنل درخواست‌ها ببینید.", insightEn = "Review or record compensating notes in Time Requests.",
            primaryChart = DashboardChartType.USAGE_DELTA_LOLLIPOP, secondaryChart = DashboardChartType.BALANCE_RING,
            accentKind = DashboardAccentKind.WARNING, actionType = DashboardActionType.OPEN_TIME_GOVERNANCE,
            actionLabelFa = "بررسی درخواست", actionLabelEn = "Review Request"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S38_RULE_PROFILE_SPOTLIGHT, index = 38, category = DashboardStateCategory.GOVERNANCE_ONBOARDING,
            titleFa = "پروفایل قوانین فعال", titleEn = "Rule Profile Active",
            subtitleFa = "الگوی محدودیت‌ها روی برنامه‌ها اعمال شده", subtitleEn = "Preset rules shaping today's balance",
            insightFa = "پروفایل‌های آماده امکان جابه‌جایی سریع بین کار، مطالعه و استراحت را می‌دهند.", insightEn = "Reusable profiles switch quickly between work, study, and rest.",
            primaryChart = DashboardChartType.APP_SHARE_DONUT, secondaryChart = DashboardChartType.DEVICE_DISTRIBUTION_BARS,
            accentKind = DashboardAccentKind.ACCENT, actionType = DashboardActionType.OPEN_RULE_PROFILES,
            actionLabelFa = "پروفایل‌ها", actionLabelEn = "Profiles"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S39_RESERVED_POOL_ACTIVE, index = 39, category = DashboardStateCategory.GOVERNANCE_ONBOARDING,
            titleFa = "سهمیه رزروشده فعال است", titleEn = "Reserved Pool Active",
            subtitleFa = "بخشی از زمان برای آفلاین ذخیره شده", subtitleEn = "Quota reserved for offline continuity",
            insightFa = "زمان رزروشده از تخطی از سقف مشترک در زمان قطع اینترنت جلوگیری می‌کند.", insightEn = "Reserved balance guards shared limits during offline periods.",
            primaryChart = DashboardChartType.DEVICE_DISTRIBUTION_BARS, secondaryChart = DashboardChartType.BALANCE_RING,
            accentKind = DashboardAccentKind.ACCENT, actionType = DashboardActionType.OPEN_LIMITS,
            actionLabelFa = "جزئیات سهمیه", actionLabelEn = "Quota Pool"
        ),
        DashboardScenarioSpec(
            id = DashboardScenarioId.S40_FIRST_DAY_WELCOME, index = 40, category = DashboardStateCategory.GOVERNANCE_ONBOARDING,
            titleFa = "خوش آمدید به تعادل", titleEn = "Welcome to Balance",
            subtitleFa = "همه چیز آماده شروع یک روز آگاهانه است", subtitleEn = "Ready for your first mindful day",
            insightFa = "یک محدودیت ساده یا اولین جلسه تمرکز کوتاه را همین حالا امتحان کنید.", insightEn = "Try adding one gentle limit or starting a short focus block.",
            primaryChart = DashboardChartType.BALANCE_RING, secondaryChart = DashboardChartType.STREAK_CALENDAR_STRIP,
            accentKind = DashboardAccentKind.PRIMARY, actionType = DashboardActionType.OPEN_LIMITS,
            actionLabelFa = "افزودن محدودیت", actionLabelEn = "Add First Limit"
        ),
    )

    private val specsById: Map<DashboardScenarioId, DashboardScenarioSpec> =
        allSpecs.associateBy { it.id }

    fun specFor(id: DashboardScenarioId): DashboardScenarioSpec =
        specsById.getValue(id)

    fun specsForCategory(category: DashboardStateCategory?): List<DashboardScenarioSpec> =
        if (category == null) allSpecs else allSpecs.filter { it.category == category }

    /**
     * Deterministically chooses the single most meaningful scenario from live signals.
     */
    fun resolve(signals: DashboardSignals): DashboardScenarioSpec {
        val ratio = signals.usedRatio.coerceIn(0f, 1.5f)
        val hasWeekly = signals.weeklyMinutes.any { it > 0L }
        val weekDeltaPct = if (signals.lastWeekTotalMin > 0L && hasWeekly) {
            val thisWeek = signals.weeklyMinutes.sum()
            ((thisWeek - signals.lastWeekTotalMin).toFloat() / signals.lastWeekTotalMin.toFloat()) * 100f
        } else 0f
        val dayDeltaPct = if (signals.yesterdayTotalMin > 0L && signals.totalConsumedMin > 0L) {
            ((signals.totalConsumedMin - signals.yesterdayTotalMin).toFloat() / signals.yesterdayTotalMin.toFloat()) * 100f
        } else 0f

        val chosenId = when {
            // 1. Live Focus Sessions take highest priority
            signals.activeFocusPaused -> DashboardScenarioId.S08_FOCUS_PAUSED
            signals.activeFocusStrict -> DashboardScenarioId.S06_FOCUS_STRICT_ACTIVE
            signals.activeFocusFlexible -> DashboardScenarioId.S07_FOCUS_FLEXIBLE_ACTIVE

            // 2. Limit Reached / Bedtime Guard
            signals.totalConsumedMin > 0L && ratio >= 1f -> DashboardScenarioId.S05_LIMIT_REACHED
            signals.bedtimeEnabled && signals.isBedtimeWindow -> DashboardScenarioId.S15_BEDTIME_GUARD_ACTIVE

            // 3. Governance & Actionable Signals
            signals.pendingTimeRequestsCount > 0 -> DashboardScenarioId.S37_PENDING_TIME_REQUEST
            signals.perfSuggestionActive -> DashboardScenarioId.S35_BATTERY_AUTO_SUGGESTION
            signals.pendingQueueCount > 0 -> DashboardScenarioId.S28_SYNC_QUEUE_PENDING
            signals.devicesCount > 1 && signals.onlineCount < signals.devicesCount -> DashboardScenarioId.S30_DEVICE_DISCONNECTED
            signals.isOffline -> DashboardScenarioId.S27_OFFLINE_PROTECTED

            // 4. Severe Usage Alerts & Patterns
            dayDeltaPct >= 30f || weekDeltaPct >= 30f -> DashboardScenarioId.S25_HEAVY_SURGE_WARNING
            ratio >= 0.75f -> DashboardScenarioId.S04_NEAR_LIMIT
            signals.topAppShareRatio >= 0.55f && signals.totalConsumedMin >= 20L -> DashboardScenarioId.S18_SINGLE_APP_DOMINANCE
            signals.unlockCountToday >= 45L -> DashboardScenarioId.S17_FRAGMENTED_CHECKING
            signals.peakHourMin >= 45L -> DashboardScenarioId.S16_PEAK_HOUR_SPIKE

            // 5. Positive Momentum & Wins
            signals.focusStreakDays >= 3L -> DashboardScenarioId.S10_STREAK_SURGE
            signals.focusCompletedMinutesToday >= 25L -> DashboardScenarioId.S09_POST_SESSION_MOMENTUM
            hasWeekly && weekDeltaPct <= -15f -> DashboardScenarioId.S21_WEEKLY_WIN_DOWN
            hasWeekly && weekDeltaPct <= -5f -> DashboardScenarioId.S22_GENTLE_IMPROVEMENT
            dayDeltaPct >= 15f -> DashboardScenarioId.S24_RISING_USAGE_ALERT

            // 6. Battery & Sync Highlights
            signals.performanceMode == PerformanceMode.ULTRA_BATTERY_SAVER -> DashboardScenarioId.S34_ULTRA_SAVER_STATIC
            signals.performanceMode == PerformanceMode.MAXIMUM_ENFORCEMENT -> DashboardScenarioId.S31_MAX_ENFORCEMENT_ACTIVE
            signals.reservedTotalMin > 0L -> DashboardScenarioId.S39_RESERVED_POOL_ACTIVE
            signals.devicesCount > 1 && signals.onlineCount == signals.devicesCount -> DashboardScenarioId.S26_MULTI_DEVICE_HARMONY
            signals.hasActiveRuleProfile -> DashboardScenarioId.S38_RULE_PROFILE_SPOTLIGHT

            // 7. Mid-day Balance & App Spread
            ratio >= 0.50f -> DashboardScenarioId.S03_MINDFUL_MIDDAY
            signals.distinctAppsUsedToday >= 4 && signals.topAppShareRatio < 0.45f && signals.totalConsumedMin >= 20L ->
                DashboardScenarioId.S19_BALANCED_APP_SPREAD
            signals.totalConsumedMin == 0L && signals.enabledPolicyCount == 0 && signals.focusStreakDays == 0L ->
                DashboardScenarioId.S40_FIRST_DAY_WELCOME
            signals.totalConsumedMin == 0L && signals.currentHour >= 10 ->
                DashboardScenarioId.S20_DIGITAL_SABBATH_ZERO

            // 8. Time-of-Day Rhythm
            signals.currentHour in 0..5 -> DashboardScenarioId.S11_EARLY_DAWN_QUIET
            signals.currentHour in 6..10 -> DashboardScenarioId.S12_MORNING_LAUNCHPAD
            signals.currentHour in 18..22 -> DashboardScenarioId.S14_EVENING_WIND_DOWN

            // 9. Steady / Quota Defaults
            signals.performanceMode == PerformanceMode.OPTIMIZED -> DashboardScenarioId.S33_OPTIMIZED_FLOW
            hasWeekly && abs(weekDeltaPct) <= 5f && signals.totalConsumedMin >= 15L -> DashboardScenarioId.S23_FLAT_CONSISTENCY
            ratio >= 0.15f -> DashboardScenarioId.S02_STEADY_PACE
            signals.permissionsGranted < signals.permissionsTotal -> DashboardScenarioId.S36_PERMISSIONS_SOFT_GUIDE
            signals.currentHour in 11..17 && signals.totalConsumedMin > 0L -> DashboardScenarioId.S13_AFTERNOON_DIP
            signals.devicesCount <= 1 && signals.totalConsumedMin > 0L -> DashboardScenarioId.S29_SINGLE_DEVICE_LOCAL
            signals.totalConsumedMin == 0L -> DashboardScenarioId.S01_CALM_START
            else -> DashboardScenarioId.S32_BALANCED_EVERYDAY
        }

        return specFor(chosenId)
    }

    /**
     * Builds chart data for a scenario. Uses real user metrics whenever present;
     * when the user is manually previewing an inactive scenario without backing data,
     * supplies honest preview curves flagged with [DynamicChartModel.isSampleData] = true.
     */
    fun buildChartModel(
        spec: DashboardScenarioSpec,
        signals: DashboardSignals,
        isPreview: Boolean,
        topApps: List<Pair<String, Long>> = emptyList(),
        deviceShares: List<Pair<String, Long>> = emptyList(),
    ): DynamicChartModel {
        val useSample = isPreview && (signals.totalConsumedMin == 0L || needsPreviewShape(spec.id))
        val safeQuota = signals.totalDailyQuotaMin.coerceAtLeast(60L)
        val hourlyRaw = if (signals.hourlyMinutes.size >= 24) signals.hourlyMinutes.take(24)
        else List(24) { idx -> signals.hourlyMinutes.getOrElse(idx) { 0L } }
        val weeklyRaw = if (signals.weeklyMinutes.size >= 7) signals.weeklyMinutes.take(7)
        else List(7) { idx -> signals.weeklyMinutes.getOrElse(idx) { 0L } }

        val hourlyBars = if (useSample || hourlyRaw.all { it == 0L } && isPreview) sampleHourlyFor(spec.id) else hourlyRaw
        val peakIdx = hourlyBars.indices.maxByOrNull { hourlyBars[it] } ?: 0
        val weeklyBars = if (useSample || weeklyRaw.all { it == 0L } && isPreview) sampleWeeklyFor(spec.id, safeQuota) else weeklyRaw

        val primaryRatio = when {
            spec.primaryChart == DashboardChartType.FOCUS_SESSION_ARC ->
                if (useSample) 0.62f else signals.activeFocusElapsedRatio.coerceIn(0f, 1f)
            spec.id == DashboardScenarioId.S36_PERMISSIONS_SOFT_GUIDE ->
                (signals.permissionsGranted.toFloat() / signals.permissionsTotal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            useSample -> sampleRatioFor(spec.id)
            else -> signals.usedRatio.coerceIn(0f, 1f)
        }

        val cumActual = mutableListOf<Float>()
        val cumBudget = mutableListOf<Float>()
        var running = 0f
        val maxStep = (hourlyBars.sum().toFloat()).coerceAtLeast(safeQuota.toFloat()).coerceAtLeast(1f)
        for (h in 0 until 24) {
            running += hourlyBars[h].toFloat()
            cumActual.add((running / maxStep).coerceIn(0f, 1f))
            val ideal = (safeQuota.toFloat() * ((h + 1) / 24f)) / maxStep
            cumBudget.add(ideal.coerceIn(0f, 1f))
        }

        val appSlices = when {
            topApps.isNotEmpty() && !useSample -> topApps.take(5).map { (name, min) ->
                LabeledValue(label = name, value = min.coerceAtLeast(1L).toFloat())
            }
            isPreview -> sampleSlicesFor(spec.id)
            else -> emptyList()
        }

        val distBars = when {
            spec.id == DashboardScenarioId.S36_PERMISSIONS_SOFT_GUIDE -> listOf(
                LabeledValue("Ready", signals.permissionsGranted.toFloat()),
                LabeledValue("Remaining", (signals.permissionsTotal - signals.permissionsGranted).coerceAtLeast(0).toFloat(), secondary = true),
            )
            spec.id == DashboardScenarioId.S39_RESERVED_POOL_ACTIVE -> listOf(
                LabeledValue("Used", signals.totalConsumedMin.toFloat().coerceAtLeast(if (useSample) 45f else 0f)),
                LabeledValue("Reserved", signals.reservedTotalMin.toFloat().coerceAtLeast(if (useSample) 30f else 0f), secondary = true),
            )
            deviceShares.isNotEmpty() && !useSample -> deviceShares.take(4).map { (name, min) ->
                LabeledValue(label = name, value = min.toFloat().coerceAtLeast(1f))
            }
            isPreview -> sampleDistributionFor(spec.id)
            else -> listOf(
                LabeledValue("Online", signals.onlineCount.toFloat()),
                LabeledValue("Offline", (signals.devicesCount - signals.onlineCount).coerceAtLeast(0).toFloat(), secondary = true),
            )
        }

        val (deltaLeft, deltaRight) = if (useSample) {
            sampleDeltaFor(spec.id)
        } else {
            val left = if (spec.category == DashboardStateCategory.WEEKLY_TRENDS) {
                signals.lastWeekTotalMin.toFloat()
            } else {
                signals.yesterdayTotalMin.toFloat()
            }
            val right = if (spec.category == DashboardStateCategory.WEEKLY_TRENDS) {
                weeklyBars.sum().toFloat()
            } else {
                signals.totalConsumedMin.toFloat()
            }
            left to right
        }

        val unlockBins = if (useSample) {
            sampleUnlockBinsFor(spec.id)
        } else {
            // Group 24 hours into 12 two-hour bins for calm dot density
            List(12) { bin ->
                val hSum = hourlyBars.getOrElse(bin * 2) { 0L } + hourlyBars.getOrElse(bin * 2 + 1) { 0L }
                when {
                    hSum >= 45L -> 4
                    hSum >= 25L -> 3
                    hSum >= 10L -> 2
                    hSum > 0L -> 1
                    else -> 0
                }
            }
        }

        val streakCount = if (useSample && signals.focusStreakDays == 0L) 6 else signals.focusStreakDays.toInt().coerceIn(0, 14)
        val streakDots = List(14) { idx -> idx >= (14 - streakCount) }

        val centerValue = when {
            spec.primaryChart == DashboardChartType.FOCUS_SESSION_ARC ->
                if (useSample) "18m" else "${signals.activeFocusMinutesLeft.coerceAtLeast(0L)}m"
            spec.id == DashboardScenarioId.S36_PERMISSIONS_SOFT_GUIDE ->
                "${signals.permissionsGranted}/${signals.permissionsTotal}"
            else -> "${(primaryRatio * 100f).toInt().coerceIn(0, 100)}%"
        }

        val (centerLabelFa, centerLabelEn) = when {
            spec.primaryChart == DashboardChartType.FOCUS_SESSION_ARC -> "باقی‌مانده" to "left"
            spec.id == DashboardScenarioId.S36_PERMISSIONS_SOFT_GUIDE -> "مجوز فعال" to "granted"
            spec.id == DashboardScenarioId.S05_LIMIT_REACHED -> "تکمیل‌شده" to "reached"
            else -> "مصرف امروز" to "used today"
        }

        val displayConsumed = if (useSample) (safeQuota * primaryRatio).toLong() else signals.totalConsumedMin
        val displayRemaining = (safeQuota - displayConsumed).coerceAtLeast(0L)
        val stats = listOf(
            DynamicStatItem("مصرف", "Used", "${displayConsumed}m"),
            DynamicStatItem("باقی‌مانده", "Left", "${displayRemaining}m"),
            DynamicStatItem("قفل‌گشایی", "Unlocks", "${if (useSample && signals.unlockCountToday == 0L) 18L else signals.unlockCountToday}"),
        )

        return DynamicChartModel(
            primaryRatio = primaryRatio,
            centerValue = centerValue,
            centerLabelFa = centerLabelFa,
            centerLabelEn = centerLabelEn,
            hourlyBars = hourlyBars,
            peakHourIndex = peakIdx,
            weeklyBars = weeklyBars,
            dailyGoalMin = safeQuota,
            cumulativeActual = cumActual,
            cumulativeBudget = cumBudget,
            appSlices = appSlices,
            deltaLeftLabelFa = if (spec.category == DashboardStateCategory.WEEKLY_TRENDS) "هفته قبل" else "دیروز",
            deltaLeftLabelEn = if (spec.category == DashboardStateCategory.WEEKLY_TRENDS) "Last wk" else "Yesterday",
            deltaLeftValue = deltaLeft,
            deltaRightLabelFa = if (spec.category == DashboardStateCategory.WEEKLY_TRENDS) "این هفته" else "امروز",
            deltaRightLabelEn = if (spec.category == DashboardStateCategory.WEEKLY_TRENDS) "This wk" else "Today",
            deltaRightValue = deltaRight,
            unlockBins = unlockBins,
            streakDots = streakDots,
            distributionBars = distBars,
            stats = stats,
            isSampleData = useSample,
        )
    }

    private fun needsPreviewShape(id: DashboardScenarioId): Boolean = when (id) {
        DashboardScenarioId.S05_LIMIT_REACHED,
        DashboardScenarioId.S06_FOCUS_STRICT_ACTIVE,
        DashboardScenarioId.S07_FOCUS_FLEXIBLE_ACTIVE,
        DashboardScenarioId.S08_FOCUS_PAUSED,
        DashboardScenarioId.S18_SINGLE_APP_DOMINANCE,
        DashboardScenarioId.S21_WEEKLY_WIN_DOWN,
        DashboardScenarioId.S25_HEAVY_SURGE_WARNING -> true
        else -> false
    }

    private fun sampleRatioFor(id: DashboardScenarioId): Float = when (id) {
        DashboardScenarioId.S01_CALM_START, DashboardScenarioId.S11_EARLY_DAWN_QUIET, DashboardScenarioId.S20_DIGITAL_SABBATH_ZERO -> 0.08f
        DashboardScenarioId.S02_STEADY_PACE, DashboardScenarioId.S32_BALANCED_EVERYDAY -> 0.36f
        DashboardScenarioId.S03_MINDFUL_MIDDAY, DashboardScenarioId.S13_AFTERNOON_DIP -> 0.62f
        DashboardScenarioId.S04_NEAR_LIMIT -> 0.86f
        DashboardScenarioId.S05_LIMIT_REACHED -> 1.0f
        DashboardScenarioId.S40_FIRST_DAY_WELCOME -> 0.0f
        else -> 0.44f
    }

    private fun sampleHourlyFor(id: DashboardScenarioId): List<Long> = when (id) {
        DashboardScenarioId.S11_EARLY_DAWN_QUIET -> List(24) { if (it in 0..2) 6L else 0L }
        DashboardScenarioId.S16_PEAK_HOUR_SPIKE -> List(24) { if (it == 15) 52L else if (it in 9..21) (it % 4 * 5L) else 0L }
        DashboardScenarioId.S14_EVENING_WIND_DOWN -> List(24) { when { it in 12..17 -> 18L; it in 18..20 -> 10L; it >= 21 -> 3L; else -> 4L } }
        else -> listOf(0, 0, 0, 0, 0, 0, 4, 8, 12, 18, 15, 22, 28, 19, 14, 24, 17, 15, 11, 8, 6, 3, 0, 0).map { it.toLong() }
    }

    private fun sampleWeeklyFor(id: DashboardScenarioId, goal: Long): List<Long> = when (id) {
        DashboardScenarioId.S21_WEEKLY_WIN_DOWN -> listOf(0.85f, 0.72f, 0.64f, 0.58f, 0.52f, 0.48f, 0.42f).map { (goal * it).toLong() }
        DashboardScenarioId.S25_HEAVY_SURGE_WARNING -> listOf(0.6f, 0.75f, 0.88f, 1.05f, 1.15f, 1.2f, 1.25f).map { (goal * it).toLong() }
        else -> listOf(0.55f, 0.68f, 0.48f, 0.72f, 0.60f, 0.52f, 0.46f).map { (goal * it).toLong() }
    }

    private fun sampleSlicesFor(id: DashboardScenarioId): List<LabeledValue> = when (id) {
        DashboardScenarioId.S18_SINGLE_APP_DOMINANCE -> listOf(
            LabeledValue("Video", 62f),
            LabeledValue("Social", 20f, secondary = true),
            LabeledValue("Other", 18f, secondary = true),
        )
        else -> listOf(
            LabeledValue("Social", 28f),
            LabeledValue("Video", 24f),
            LabeledValue("Browser", 22f, secondary = true),
            LabeledValue("Other", 26f, secondary = true),
        )
    }

    private fun sampleDistributionFor(id: DashboardScenarioId): List<LabeledValue> = when (id) {
        DashboardScenarioId.S30_DEVICE_DISCONNECTED -> listOf(
            LabeledValue("Phone A", 58f),
            LabeledValue("Phone B (offline)", 0f, secondary = true),
        )
        DashboardScenarioId.S35_BATTERY_AUTO_SUGGESTION -> listOf(
            LabeledValue("Current", 65f),
            LabeledValue("Optimized", 35f, secondary = true),
        )
        else -> listOf(
            LabeledValue("Primary", 54f),
            LabeledValue("Tablet", 32f, secondary = true),
        )
    }

    private fun sampleDeltaFor(id: DashboardScenarioId): Pair<Float, Float> = when (id) {
        DashboardScenarioId.S21_WEEKLY_WIN_DOWN -> 740f to 560f
        DashboardScenarioId.S22_GENTLE_IMPROVEMENT -> 680f to 610f
        DashboardScenarioId.S24_RISING_USAGE_ALERT -> 120f to 148f
        DashboardScenarioId.S25_HEAVY_SURGE_WARNING -> 115f to 168f
        else -> 130f to 122f
    }

    private fun sampleUnlockBinsFor(id: DashboardScenarioId): List<Int> = when (id) {
        DashboardScenarioId.S17_FRAGMENTED_CHECKING -> listOf(0, 0, 1, 3, 4, 4, 3, 4, 4, 3, 2, 1)
        else -> listOf(0, 0, 0, 1, 2, 2, 1, 2, 1, 1, 0, 0)
    }
}
