package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.model.AppCategory
import com.example.data.model.AppPolicy
import com.example.data.model.ExtensionQuotaState
import com.example.data.model.ExtensionTier
import com.example.data.model.InstalledAppInfo
import com.example.data.model.LimitTimerRule
import com.example.data.model.LocalAppUsageSummary
import com.example.data.model.PolicyListType
import com.example.data.model.SharedQuota
import com.example.ui.screens.limits.ActiveLimitsView
import com.example.ui.screens.limits.AppSelectionView
import com.example.ui.screens.limits.LimitsDashboardView
import com.example.ui.screens.limits.SetTimerView
import com.example.ui.theme.FocusMotion

private enum class LimitsRoute {
    DASHBOARD,
    APP_SELECTION,
    SET_TIMER,
    ACTIVE_LIMITS
}

/**
 * Samsung Digital Wellbeing-inspired Limits orchestrator.
 * Manages clean transitions across:
 * 1. Limits Dashboard (donut chart, categories, app timers, screen time goal arc)
 * 2. App Selection (12 collapsible OS-backed categories, Selected apps strip, Done)
 * 3. Set Timer (unified white card, alerts, multi-schedule, collapsed advanced controls, Cancel|Save)
 * 4. Active Limits list (toggle, progress, edit, duplicate, delete)
 */
@Composable
fun LimitsScreen(
    installedApps: List<InstalledAppInfo>,
    policies: List<AppPolicy>,
    quotas: List<SharedQuota>,
    limitRules: List<LimitTimerRule> = emptyList(),
    usageSummary: LocalAppUsageSummary = LocalAppUsageSummary(0L, emptyMap(), emptyMap(), List(24) { 0L }, List(7) { 0L }, false),
    dailyScreenTimeGoalMinutes: Long = 180L,
    reduceMotion: Boolean = false,
    onSetDailyScreenTimeGoal: (Long) -> Unit = {},
    onSaveRule: (LimitTimerRule, LimitTimerRule?) -> Unit = { _, _ -> },
    onToggleRule: (LimitTimerRule, Boolean) -> Unit = { _, _ -> },
    onDuplicateRule: (LimitTimerRule) -> Unit = {},
    onDeleteRule: (LimitTimerRule) -> Unit = {},
    onRequestOverride: ((packageId: String, minutes: Long, reason: String) -> Unit)? = null,
    onSavePolicy: (AppPolicy) -> Unit = {},
    onDeletePolicy: (String) -> Unit = {},
    onApplyGroupLimit: (AppCategory, Long) -> Unit = { _, _ -> },
    extensionQuotaState: ExtensionQuotaState = ExtensionQuotaState(),
    onSaveExtensionQuotas: (Map<ExtensionTier, Int>) -> Unit = {},
    availableDevices: List<com.example.data.model.DeviceRecord> = emptyList(),
    currentDeviceId: String = "",
    onSubScreenChanged: (Boolean) -> Unit = {},
    scrollToTopTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val layoutDirection = LocalLayoutDirection.current
    val dirSign = if (layoutDirection == LayoutDirection.Rtl) -1 else 1

    var route by remember { mutableStateOf(LimitsRoute.DASHBOARD) }
    var returnAfterAppSelect by remember { mutableStateOf(LimitsRoute.SET_TIMER) }
    var returnAfterSetTimer by remember { mutableStateOf(LimitsRoute.DASHBOARD) }
    var editingOriginalRule by remember { mutableStateOf<LimitTimerRule?>(null) }
    var draftRule by remember { mutableStateOf(LimitTimerRule(id = "")) }

    // Notify parent shell so floating capsule bottom nav hides smoothly on sub-screens
    LaunchedEffect(route) {
        onSubScreenChanged(route != LimitsRoute.DASHBOARD)
    }

    val mergedApps = remember(installedApps, policies) {
        val byPkg = linkedMapOf<String, InstalledAppInfo>()
        installedApps.forEach { byPkg[it.packageId] = it }
        policies.forEach { p ->
            if (!byPkg.containsKey(p.packageId)) {
                byPkg[p.packageId] = InstalledAppInfo(
                    packageId = p.packageId,
                    label = p.appLabel,
                    category = AppCategory.fromRaw(p.category)
                )
            }
        }
        byPkg.values.toList()
    }

    BackHandler(enabled = route != LimitsRoute.DASHBOARD) {
        route = when (route) {
            LimitsRoute.APP_SELECTION -> returnAfterAppSelect
            LimitsRoute.SET_TIMER -> returnAfterSetTimer
            LimitsRoute.ACTIVE_LIMITS -> LimitsRoute.DASHBOARD
            LimitsRoute.DASHBOARD -> LimitsRoute.DASHBOARD
        }
    }

    fun startNewRule(
        presetType: PolicyListType = PolicyListType.LIMITED,
        openAppPickerFirst: Boolean = false,
        fromRoute: LimitsRoute = route
    ) {
        editingOriginalRule = null
        draftRule = LimitTimerRule(
            id = "rule_${System.currentTimeMillis()}",
            listType = presetType,
            dailyLimitMinutes = if (presetType == PolicyListType.ALWAYS_BLOCKED) 0L else 60L,
            weeklyLimitMinutes = if (presetType == PolicyListType.ALWAYS_BLOCKED) 0L else 420L,
            alertMinutesBefore = listOf(1, 5, 10),
            sharedQuota = true,
            enabled = true
        )
        returnAfterSetTimer = fromRoute
        if (openAppPickerFirst) {
            returnAfterAppSelect = LimitsRoute.SET_TIMER
            route = LimitsRoute.APP_SELECTION
        } else {
            route = LimitsRoute.SET_TIMER
        }
    }

    fun startEditRule(rule: LimitTimerRule, fromRoute: LimitsRoute = route) {
        editingOriginalRule = rule
        draftRule = rule
        returnAfterSetTimer = fromRoute
        route = LimitsRoute.SET_TIMER
    }

    AnimatedContent(
        targetState = route,
        transitionSpec = {
            if (reduceMotion) {
                fadeIn(FocusMotion.fastTween(true)) togetherWith fadeOut(FocusMotion.fastTween(true))
            } else if (targetState == LimitsRoute.DASHBOARD) {
                (slideInHorizontally(FocusMotion.standardSpring(false)) { -it / 6 * dirSign } + fadeIn(FocusMotion.fastTween(false))) togetherWith
                    (slideOutHorizontally(FocusMotion.standardSpring(false)) { it / 4 * dirSign } + fadeOut(FocusMotion.fastTween(false)))
            } else {
                (slideInHorizontally(FocusMotion.standardSpring(false)) { it / 4 * dirSign } + fadeIn(FocusMotion.fastTween(false))) togetherWith
                    (slideOutHorizontally(FocusMotion.standardSpring(false)) { -it / 6 * dirSign } + fadeOut(FocusMotion.fastTween(false)))
            }
        },
        modifier = modifier.fillMaxSize(),
        label = "limits_route_transition"
    ) { current ->
        when (current) {
            LimitsRoute.DASHBOARD -> LimitsDashboardView(
                installedApps = mergedApps,
                limitRules = limitRules,
                quotas = quotas,
                usageSummary = usageSummary,
                dailyGoalMinutes = dailyScreenTimeGoalMinutes,
                onSetDailyGoal = onSetDailyScreenTimeGoal,
                onCreateTimer = { startNewRule(fromRoute = LimitsRoute.DASHBOARD) },
                onCreateWithPresetType = { type -> startNewRule(presetType = type, openAppPickerFirst = true, fromRoute = LimitsRoute.DASHBOARD) },
                onEditTimer = { rule -> startEditRule(rule, fromRoute = LimitsRoute.DASHBOARD) },
                onOpenActiveLimits = { route = LimitsRoute.ACTIVE_LIMITS },
                onOpenAppSelectionForNew = { startNewRule(openAppPickerFirst = true, fromRoute = LimitsRoute.DASHBOARD) },
                extensionQuotaState = extensionQuotaState,
                onSaveExtensionQuotas = onSaveExtensionQuotas,
                scrollToTopTrigger = scrollToTopTrigger
            )

            LimitsRoute.APP_SELECTION -> AppSelectionView(
                installedApps = mergedApps,
                initialSelectedPackages = draftRule.packageIds.toSet(),
                initialSelectedCategories = draftRule.categories.toSet(),
                onCancel = { route = returnAfterAppSelect },
                onDone = { pkgs, cats ->
                    draftRule = draftRule.copy(
                        packageIds = pkgs.toList(),
                        categories = cats.toList()
                    )
                    route = returnAfterAppSelect
                }
            )

            LimitsRoute.SET_TIMER -> SetTimerView(
                installedApps = mergedApps,
                draftRule = draftRule,
                onDraftChange = { draftRule = it },
                onOpenAppSelection = {
                    returnAfterAppSelect = LimitsRoute.SET_TIMER
                    route = LimitsRoute.APP_SELECTION
                },
                onCancel = { route = returnAfterSetTimer },
                onSave = { finalRule ->
                    onSaveRule(finalRule, editingOriginalRule)
                    route = returnAfterSetTimer
                },
                onRequestOverride = onRequestOverride,
                availableDevices = availableDevices,
                currentDeviceId = currentDeviceId
            )

            LimitsRoute.ACTIVE_LIMITS -> ActiveLimitsView(
                installedApps = mergedApps,
                limitRules = limitRules,
                quotas = quotas,
                usageSummary = usageSummary,
                onBack = { route = LimitsRoute.DASHBOARD },
                onCreateTimer = { startNewRule(fromRoute = LimitsRoute.ACTIVE_LIMITS) },
                onEditTimer = { rule -> startEditRule(rule, fromRoute = LimitsRoute.ACTIVE_LIMITS) },
                onToggleRule = onToggleRule,
                onDuplicateRule = onDuplicateRule,
                onDeleteRule = onDeleteRule
            )
        }
    }
}
