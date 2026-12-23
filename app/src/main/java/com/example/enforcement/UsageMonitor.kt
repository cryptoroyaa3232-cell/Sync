package com.example.enforcement

import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.data.model.AppCategory
import com.example.data.model.InstalledAppInfo
import com.example.data.model.LocalAppUsageSummary
import com.example.data.model.PermissionStatuses
import com.example.data.model.WellbeingAppCategory
import java.util.Calendar
import kotlin.math.abs

class UsageMonitor(private val context: Context) {

    fun hasUsageStatsPermission(): Boolean {
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun hasOverlayPermission(): Boolean {
        return try {
            Settings.canDrawOverlays(context)
        } catch (_: Exception) {
            false
        }
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.isIgnoringBatteryOptimizations(context.packageName)
        } catch (_: Exception) {
            false
        }
    }

    fun isSystemPowerSaveMode(): Boolean {
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.isPowerSaveMode
        } catch (_: Exception) {
            false
        }
    }

    @Volatile
    private var cachedInstalledAppsBase: List<InstalledAppInfo> = emptyList()
    @Volatile
    private var cachedAppsTimestampMs: Long = 0L
    private val appCacheTtlMs = 10 * 60_000L // 10 minutes — avoids repeated PackageManager IPC scans

    private val usageCacheLock = Any()
    private var cachedSummary: LocalAppUsageSummary? = null
    private var cachedSummaryTimestampMs: Long = 0L
    private var cachedSummaryDayKey: Int = -1
    private var cachedSummaryIncludesPrevWeek: Boolean = false
    private val usageSummaryCacheTtlMs = 12_000L // 12 seconds — coalesces concurrent service/UI scans

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.canScheduleExactAlarms()
            } catch (_: Exception) {
                false
            }
        } else true
    }

    fun hasDndAccess(): Boolean {
        return try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.isNotificationPolicyAccessGranted
        } catch (_: Exception) {
            false
        }
    }

    fun isAccessibilityServiceEnabled(): Boolean {
        return try {
            val expectedComponent = "${context.packageName}/${FocusAccessibilityService::class.java.name}"
            val shortComponent = "${context.packageName}/.enforcement.FocusAccessibilityService"
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            enabledServices.split(':').any { entry ->
                entry.equals(expectedComponent, ignoreCase = true) ||
                    entry.equals(shortComponent, ignoreCase = true)
            } || FocusAccessibilityService.isConnected.value
        } catch (_: Exception) {
            FocusAccessibilityService.isConnected.value
        }
    }

    fun queryPermissionStatuses(): PermissionStatuses = PermissionStatuses(
        usageAccess = hasUsageStatsPermission(),
        notifications = hasNotificationPermission(),
        overlay = hasOverlayPermission(),
        batteryUnrestricted = isIgnoringBatteryOptimizations(),
        exactAlarms = canScheduleExactAlarms(),
        dndAccess = hasDndAccess(),
        accessibilityService = isAccessibilityServiceEnabled()
    )

    fun openUsageAccessSettings() {
        val targeted = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallback = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(targeted) }
            .onFailure { runCatching { context.startActivity(fallback) } }
    }

    fun openOverlayPermissionSettings() {
        val targeted = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallback = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(targeted) }
            .onFailure { runCatching { context.startActivity(fallback) } }
    }

    fun openBatteryOptimizationSettings() {
        // Keep this user-directed: Play policy restricts direct exemption requests.
        // Opening the system list lets users decide whether to exempt Sync themselves.
        val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val appDetailsFallback = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(listIntent) }
            .onFailure { runCatching { context.startActivity(appDetailsFallback) } }
    }

    fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val targeted = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(targeted) }
                .onFailure { runCatching { context.startActivity(fallback) } }
        } else {
            openAppDetailsSettings()
        }
    }

    fun openDndAccessSettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { openAppDetailsSettings() }
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { openAppDetailsSettings() }
    }

    fun openAppDetailsSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    /**
     * Play-compliant launcher app discovery via explicit <queries> launcher intent filter
     * rather than broad QUERY_ALL_PACKAGES.
     */
    fun getLaunchableApps(
        usageSummary: LocalAppUsageSummary? = null,
        forceRescan: Boolean = false
    ): List<InstalledAppInfo> {
        val now = SystemClock.elapsedRealtime()
        val baseApps = if (!forceRescan && cachedInstalledAppsBase.isNotEmpty() && (now - cachedAppsTimestampMs) < appCacheTtlMs) {
            cachedInstalledAppsBase
        } else {
            queryInstalledAppsBase().also {
                cachedInstalledAppsBase = it
                cachedAppsTimestampMs = now
            }
        }
        return baseApps
            .map { app ->
                app.copy(
                    todayMinutes = usageSummary?.perAppMinutes?.get(app.packageId) ?: 0L,
                    todayLaunches = usageSummary?.perAppLaunches?.get(app.packageId) ?: 0L
                )
            }
            .sortedWith(compareByDescending<InstalledAppInfo> { it.todayMinutes }.thenBy { it.label.lowercase() })
    }

    private fun queryInstalledAppsBase(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
        } catch (_: Exception) {
            emptyList()
        }

        val browserPackages = queryIntentPackages(
            pm,
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        )
        val commPackages = queryIntentPackages(
            pm,
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))
        ) + queryIntentPackages(
            pm,
            Intent(Intent.ACTION_DIAL)
        )

        val myPkg = context.packageName
        return resolved
            .mapNotNull { info ->
                val appInfo = info.activityInfo.applicationInfo ?: return@mapNotNull null
                Triple(info.activityInfo.packageName, info.loadLabel(pm).toString(), appInfo)
            }
            .filter { (pkg, _, _) -> pkg != myPkg }
            .distinctBy { it.first }
            .map { (pkg, label, appInfo) ->
                val safeLabel = label.ifBlank { pkg.substringAfterLast('.') }
                val displayCategory = resolveWellbeingCategory(
                    pkg = pkg,
                    label = safeLabel,
                    appInfo = appInfo,
                    browserPackages = browserPackages,
                    commPackages = commPackages
                )
                InstalledAppInfo(
                    packageId = pkg,
                    label = safeLabel,
                    category = displayCategory.toAppCategory(),
                    todayMinutes = 0L,
                    todayLaunches = 0L,
                    displayCategory = displayCategory
                )
            }
    }

    private fun queryIntentPackages(pm: PackageManager, intent: Intent): Set<String> {
        return try {
            val matches = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            matches.map { it.activityInfo.packageName }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun resolveWellbeingCategory(
        pkg: String,
        label: String,
        appInfo: ApplicationInfo,
        browserPackages: Set<String>,
        commPackages: Set<String>
    ): WellbeingAppCategory {
        // 1. Real Android ApplicationInfo.category metadata (API 26+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            when (appInfo.category) {
                ApplicationInfo.CATEGORY_GAME -> return WellbeingAppCategory.GAMES
                ApplicationInfo.CATEGORY_AUDIO -> return WellbeingAppCategory.AUDIO
                ApplicationInfo.CATEGORY_VIDEO -> return WellbeingAppCategory.VIDEO
                ApplicationInfo.CATEGORY_IMAGE -> return WellbeingAppCategory.ENTERTAINMENT
                ApplicationInfo.CATEGORY_SOCIAL -> {
                    return refineSocialOrCommunication(pkg, label)
                }
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> {
                    return refineProductivityCategory(pkg, label)
                }
                ApplicationInfo.CATEGORY_NEWS -> return WellbeingAppCategory.EDUCATION
                ApplicationInfo.CATEGORY_MAPS -> return WellbeingAppCategory.TOOLS
                ApplicationInfo.CATEGORY_ACCESSIBILITY -> return WellbeingAppCategory.TOOLS
            }
        } else {
            @Suppress("DEPRECATION")
            if ((appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0) {
                return WellbeingAppCategory.GAMES
            }
        }

        // 2. Android PackageManager intent capability probes as fallback when category is undefined
        if (pkg in browserPackages) return WellbeingAppCategory.BROWSERS
        if (pkg in commPackages) return WellbeingAppCategory.COMMUNICATION

        // 3. Secondary keyword fallback for apps without ApplicationInfo.category declared
        val s = "$pkg $label".lowercase()
        return when {
            listOf("instagram", "facebook", "tiktok", "twitter", "x.com", "reddit", "snapchat", "threads", "linkedin", "pinterest").any { it in s } -> WellbeingAppCategory.SOCIAL
            listOf("telegram", "whatsapp", "signal", "messenger", "viber", "bale", "eitaa", "rubika", "discord", "slack", "gmail", "outlook", "mail", "chat", "sms", "phone", "dialer", "contacts", "meet", "zoom", "teams").any { it in s } -> WellbeingAppCategory.COMMUNICATION
            listOf("game", "roblox", "clash", "pubg", "cod", "minecraft", "supercell", "chess", "puzzle", "2048", "arrows").any { it in s } -> WellbeingAppCategory.GAMES
            listOf("spotify", "music", "castbox", "podcast", "sound", "audio", "radio", "deezer", "elevenlabs").any { it in s } -> WellbeingAppCategory.AUDIO
            listOf("youtube", "netflix", "twitch", "aparat", "filimo", "vimeo", "video", "mxtech", "vlc").any { it in s } -> WellbeingAppCategory.VIDEO
            listOf("chrome", "firefox", "opera", "brave", "browser", "edge", "safari", "duckduckgo").any { it in s } -> WellbeingAppCategory.BROWSERS
            listOf("duolingo", "coursera", "udemy", "khan", "quizlet", "translate", "book", "kindle", "classroom", "learn", "dictionary", "school", "academy").any { it in s } -> WellbeingAppCategory.EDUCATION
            listOf("bank", "pay", "wallet", "finance", "crypto", "binance", "blu", "snapp", "digipay", "investing", "budget", "money", "stock").any { it in s } -> WellbeingAppCategory.FINANCE
            listOf("health", "fit", "strava", "meditat", "calm", "headspace", "sleep", "run", "water", "workout", "samsung.android.voc", "step").any { it in s } -> WellbeingAppCategory.HEALTH
            listOf("docs", "sheets", "drive", "calendar", "office", "jira", "github", "notes", "keep", "notion", "obsidian", "todo", "task", "chatgpt", "claude", "gemini", "grok", "pdf").any { it in s } -> WellbeingAppCategory.PRODUCTIVITY
            listOf("disney", "hbo", "cinema", "movie", "ticket", "fun", "meme", "fotmob", "sport").any { it in s } -> WellbeingAppCategory.ENTERTAINMENT
            else -> WellbeingAppCategory.TOOLS
        }
    }

    private fun refineSocialOrCommunication(pkg: String, label: String): WellbeingAppCategory {
        val s = "$pkg $label".lowercase()
        val isComm = listOf("telegram", "whatsapp", "signal", "messenger", "viber", "bale", "eitaa", "rubika", "discord", "slack", "sms", "messages", "chat", "talk", "call", "meet", "zoom", "teams").any { it in s }
        return if (isComm) WellbeingAppCategory.COMMUNICATION else WellbeingAppCategory.SOCIAL
    }

    private fun refineProductivityCategory(pkg: String, label: String): WellbeingAppCategory {
        val s = "$pkg $label".lowercase()
        return when {
            listOf("bank", "pay", "wallet", "finance", "crypto", "budget", "money", "invoice").any { it in s } -> WellbeingAppCategory.FINANCE
            listOf("health", "fit", "strava", "meditat", "sleep", "workout", "calm").any { it in s } -> WellbeingAppCategory.HEALTH
            listOf("learn", "duolingo", "coursera", "udemy", "classroom", "quiz", "book", "kindle", "study").any { it in s } -> WellbeingAppCategory.EDUCATION
            listOf("gmail", "outlook", "mail", "email", "slack", "teams", "zoom", "meet").any { it in s } -> WellbeingAppCategory.COMMUNICATION
            else -> WellbeingAppCategory.PRODUCTIVITY
        }
    }

    fun queryTodayUsageSummary(
        includePreviousWeek: Boolean = true,
        forceRefresh: Boolean = false
    ): LocalAppUsageSummary {
        val hasPerm = hasUsageStatsPermission()
        if (!hasPerm) {
            return LocalAppUsageSummary(
                totalMinutesToday = 0L,
                perAppMinutes = emptyMap(),
                perAppLaunches = emptyMap(),
                hourlyMinutes = List(24) { 0L },
                weeklyDailyMinutes = List(7) { 0L },
                hasUsagePermission = false
            )
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        val nowCal = Calendar.getInstance()
        val todayKey = nowCal.get(Calendar.YEAR) * 1000 + nowCal.get(Calendar.DAY_OF_YEAR)
        if (!forceRefresh) {
            synchronized(usageCacheLock) {
                val cached = cachedSummary
                val fresh = (nowElapsed - cachedSummaryTimestampMs) in 0L..usageSummaryCacheTtlMs
                val coversRequest = !includePreviousWeek || cachedSummaryIncludesPrevWeek
                if (cached != null && fresh && cachedSummaryDayKey == todayKey && coversRequest) {
                    return cached
                }
            }
        }

        return try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = nowCal.timeInMillis
            val cal = Calendar.getInstance().apply {
                timeInMillis = now
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val startOfDay = cal.timeInMillis

            val perAppMs = mutableMapOf<String, Long>()
            val perAppLaunches = mutableMapOf<String, Long>()
            val hourlyMs = LongArray(24)

            val events = usm.queryEvents(startOfDay, now)
            val event = UsageEvents.Event()
            val activeStarts = mutableMapOf<String, Long>()
            var lastForegroundPkg: String? = null
            var unlockCountToday = 0L

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName ?: continue
                when (event.eventType) {
                    UsageEvents.Event.KEYGUARD_HIDDEN -> {
                        unlockCountToday++
                    }
                    UsageEvents.Event.ACTIVITY_RESUMED -> {
                        if (pkg != context.packageName) {
                            if (!activeStarts.containsKey(pkg)) {
                                activeStarts[pkg] = event.timeStamp
                            }
                            if (lastForegroundPkg != pkg) {
                                perAppLaunches[pkg] = (perAppLaunches[pkg] ?: 0L) + 1L
                                lastForegroundPkg = pkg
                            }
                        } else {
                            lastForegroundPkg = context.packageName
                        }
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED -> {
                        if (pkg != context.packageName) {
                            val started = activeStarts.remove(pkg) ?: continue
                            val endMs = event.timeStamp.coerceIn(started, started + 4 * 3_600_000L)
                            val delta = (endMs - started).coerceAtLeast(0L)
                            perAppMs[pkg] = (perAppMs[pkg] ?: 0L) + delta
                            addDurationAcrossHours(hourlyMs, started, endMs)
                        }
                    }
                }
            }

            // Close any currently open foreground activity up to now
            activeStarts.forEach { (pkg, started) ->
                val endMs = now.coerceIn(started, started + 3_600_000L)
                val delta = (endMs - started).coerceAtLeast(0L)
                perAppMs[pkg] = (perAppMs[pkg] ?: 0L) + delta
                addDurationAcrossHours(hourlyMs, started, endMs)
            }

            val perAppMinutes = perAppMs.mapValues { (it.value / 60_000L).coerceAtLeast(0L) }
                .filterValues { it > 0L }
            // Sum raw milliseconds across all apps before truncating so sub-minute usage isn't lost
            val totalMinutes = (perAppMs.values.sum() / 60_000L).coerceAtLeast(0L)
            val totalLaunchesToday = perAppLaunches.values.sum()
            val hourlyMinutes = hourlyMs.map { (it / 60_000L).coerceAtLeast(0L) }
            val nightUsageMinutes = (0..5).sumOf { hourlyMinutes.getOrElse(it) { 0L } } +
                (22..23).sumOf { hourlyMinutes.getOrElse(it) { 0L } }

            // Query weekly totals (last 7 days) using a single non-overlapping daily bucket scan
            val windowDays = if (includePreviousWeek) 13 else 6
            val earliestStart = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, -windowDays)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val dailyStatsMs = mutableMapOf<Int, Long>()
            val allDailyStats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, earliestStart, now)
            val bucketCal = Calendar.getInstance()
            allDailyStats
                .filter { it.packageName != context.packageName && it.totalTimeInForeground > 0L }
                .forEach { stat ->
                    bucketCal.timeInMillis = stat.lastTimeStamp.coerceIn(earliestStart, now)
                    val dayKey = bucketCal.get(Calendar.YEAR) * 1000 + bucketCal.get(Calendar.DAY_OF_YEAR)
                    dailyStatsMs[dayKey] = (dailyStatsMs[dayKey] ?: 0L) + stat.totalTimeInForeground
                }

            val dayCursor = Calendar.getInstance()
            val weeklyMinutes = ArrayList<Long>(7)
            for (daysAgo in 6 downTo 0) {
                if (daysAgo == 0) {
                    weeklyMinutes.add(totalMinutes)
                } else {
                    dayCursor.timeInMillis = now
                    dayCursor.add(Calendar.DAY_OF_YEAR, -daysAgo)
                    val dayKey = dayCursor.get(Calendar.YEAR) * 1000 + dayCursor.get(Calendar.DAY_OF_YEAR)
                    val sumMin = (dailyStatsMs[dayKey] ?: 0L) / 60_000L
                    weeklyMinutes.add(sumMin.coerceIn(0L, 1440L))
                }
            }

            val yesterdayTotal = weeklyMinutes.getOrNull(weeklyMinutes.size - 2) ?: 0L

            var lastWeekTotal = 0L
            if (includePreviousWeek) {
                for (daysAgo in 13 downTo 7) {
                    dayCursor.timeInMillis = now
                    dayCursor.add(Calendar.DAY_OF_YEAR, -daysAgo)
                    val dayKey = dayCursor.get(Calendar.YEAR) * 1000 + dayCursor.get(Calendar.DAY_OF_YEAR)
                    val sumMin = (dailyStatsMs[dayKey] ?: 0L) / 60_000L
                    lastWeekTotal += sumMin.coerceIn(0L, 1440L)
                }
            }

            val summary = LocalAppUsageSummary(
                totalMinutesToday = totalMinutes,
                perAppMinutes = perAppMinutes,
                perAppLaunches = perAppLaunches,
                hourlyMinutes = hourlyMinutes,
                weeklyDailyMinutes = weeklyMinutes,
                hasUsagePermission = true,
                unlockCountToday = unlockCountToday,
                totalLaunchesToday = totalLaunchesToday,
                yesterdayTotalMinutes = yesterdayTotal,
                lastWeekTotalMinutes = lastWeekTotal,
                nightUsageMinutes = nightUsageMinutes
            )
            synchronized(usageCacheLock) {
                cachedSummary = summary
                cachedSummaryTimestampMs = SystemClock.elapsedRealtime()
                cachedSummaryDayKey = todayKey
                cachedSummaryIncludesPrevWeek = includePreviousWeek
            }
            summary
        } catch (_: Exception) {
            LocalAppUsageSummary(0L, emptyMap(), emptyMap(), List(24) { 0L }, List(7) { 0L }, true)
        }
    }

    /**
     * Detects potential wall-clock tampering by comparing elapsed wall-clock time
     * against monotonic SystemClock.elapsedRealtime().
     */
    fun detectClockDriftMinutes(lastWallMs: Long, lastElapsedMs: Long): Long {
        if (lastWallMs <= 0L || lastElapsedMs <= 0L) return 0L
        val currentElapsed = SystemClock.elapsedRealtime()
        if (currentElapsed < lastElapsedMs) {
            // Device rebooted since last anchor; not necessarily tampering
            return 0L
        }
        val expectedWallDelta = currentElapsed - lastElapsedMs
        val actualWallDelta = System.currentTimeMillis() - lastWallMs
        val driftMs = abs(actualWallDelta - expectedWallDelta)
        return if (driftMs > 5 * 60_000L) driftMs / 60_000L else 0L
    }

    private fun addDurationAcrossHours(hourlyMs: LongArray, startMs: Long, endMs: Long) {
        if (endMs <= startMs) return
        val cal = Calendar.getInstance()
        var cursor = startMs
        while (cursor < endMs) {
            cal.timeInMillis = cursor
            val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
            cal.add(Calendar.HOUR_OF_DAY, 1)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val nextHourBoundary = cal.timeInMillis
            val segmentEnd = minOf(endMs, nextHourBoundary)
            if (segmentEnd <= cursor) break
            hourlyMs[hour] += (segmentEnd - cursor)
            cursor = segmentEnd
        }
    }

    fun isScreenInteractive(): Boolean {
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.isInteractive
        } catch (_: Exception) {
            true
        }
    }

    /**
     * Discovers default home launchers so the background enforcement service never blocks
     * the home screen or traps the user outside navigation.
     */
    fun getHomeLauncherPackages(): Set<String> {
        return try {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val pm = context.packageManager
            val matches = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(homeIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            matches.mapNotNull { it.activityInfo?.packageName }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    /**
     * Returns the package name of the currently resumed foreground app using recent UsageEvents.
     * Falls back to a slightly longer lookback if no event occurred in the immediate window.
     */
    fun getCurrentForegroundPackage(lookbackMs: Long = 10 * 60_000L): String? {
        if (!hasUsageStatsPermission()) return null
        return try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val events = usm.queryEvents((now - lookbackMs).coerceAtLeast(0L), now)
            val event = UsageEvents.Event()
            var lastResumedPkg: String? = null
            var lastResumedTs = -1L
            var lastPausedPkg: String? = null
            var lastPausedTs = -1L

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName ?: continue
                when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> {
                        if (event.timeStamp >= lastResumedTs) {
                            lastResumedTs = event.timeStamp
                            lastResumedPkg = pkg
                        }
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED -> {
                        if (event.timeStamp >= lastPausedTs) {
                            lastPausedTs = event.timeStamp
                            lastPausedPkg = pkg
                        }
                    }
                }
            }
            when {
                lastResumedPkg != null && lastResumedTs >= lastPausedTs -> lastResumedPkg
                lastResumedPkg != null && lastResumedPkg != lastPausedPkg -> lastResumedPkg
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Queries the most recent exit timestamp (ACTIVITY_PAUSED/STOPPED) per app
     * so minCooldownMinutes works accurately even immediately after a service restart.
     */
    fun getRecentAppExitTimestamps(lookbackMs: Long = 4 * 3_600_000L): Map<String, Long> {
        if (!hasUsageStatsPermission()) return emptyMap()
        return try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val events = usm.queryEvents((now - lookbackMs).coerceAtLeast(0L), now)
            val event = UsageEvents.Event()
            val exits = mutableMapOf<String, Long>()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName ?: continue
                if (pkg == context.packageName) continue
                if (event.eventType == UsageEvents.Event.ACTIVITY_PAUSED ||
                    event.eventType == UsageEvents.Event.ACTIVITY_STOPPED
                ) {
                    val prev = exits[pkg] ?: 0L
                    if (event.timeStamp > prev) exits[pkg] = event.timeStamp
                }
            }
            exits
        } catch (_: Exception) {
            emptyMap()
        }
    }

    /**
     * Computes actual 7-day rolling per-app usage in minutes so weeklyLimitMinutes
     * is enforced against real device usage history.
     */
    fun getLast7DaysPerAppMinutes(todayPerAppMinutes: Map<String, Long> = emptyMap()): Map<String, Long> {
        if (!hasUsageStatsPermission()) return todayPerAppMinutes
        return try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val startOfToday = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val weekStart = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, -6)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, weekStart, now)
            val totalsMs = mutableMapOf<String, Long>()
            stats.filter { it.packageName != context.packageName && it.totalTimeInForeground > 0L }
                .forEach { stat ->
                    // Avoid double-counting today if caller supplied exact todayPerAppMinutes
                    if (todayPerAppMinutes.isNotEmpty() && stat.lastTimeStamp >= startOfToday) return@forEach
                    totalsMs[stat.packageName] = (totalsMs[stat.packageName] ?: 0L) + stat.totalTimeInForeground
                }
            val result = totalsMs.mapValues { (it.value / 60_000L).coerceAtLeast(0L) }.toMutableMap()
            todayPerAppMinutes.forEach { (pkg, mins) ->
                result[pkg] = (result[pkg] ?: 0L) + mins.coerceAtLeast(0L)
            }
            result
        } catch (_: Exception) {
            todayPerAppMinutes
        }
    }

    fun monotonicNowMs(): Long = SystemClock.elapsedRealtime()
}
