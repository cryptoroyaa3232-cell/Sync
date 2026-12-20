package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.AppPreferences
import com.example.data.local.BatteryProfile
import com.example.data.local.ExtensionQuotaStore
import com.example.data.local.FocusSyncDatabase
import com.example.data.local.LimitTimersStore
import com.example.data.local.LocalPreferencesStore
import com.example.data.model.AppLanguage
import com.example.data.model.UiState
import com.example.data.remote.FocusSyncRepository
import com.example.data.remote.GeminiRecommenderService
import com.example.enforcement.NetworkMonitor
import com.example.enforcement.NotificationHelper
import com.example.enforcement.UsageMonitor
import com.example.ui.components.CapsuleNavItem
import com.example.ui.components.DockedNavBar
import com.example.ui.components.FloatingNavCapsule
import com.example.ui.components.FocusSurfaceBackground
import com.example.ui.components.GlassSidebar
import com.example.ui.components.backdropSource
import com.example.data.model.ThemeMode
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.isSystemInDarkTheme
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.attemptAutoSignIn
import com.example.ui.screens.BlockShieldDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.FocusScreen
import com.example.ui.screens.LimitsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.signOutUser
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.FocusSyncTheme
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalBackdropState
import com.example.ui.theme.LocalBlurEnabled
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.rememberFocusBackdropState
import com.example.viewmodel.FocusSyncViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class SecondaryRoute {
    NONE,
    DEVICES,
    SETTINGS
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestHighRefreshRate()
        NotificationHelper.ensureChannels(this)
        setContent {
            FocusSyncAppRoot()
        }
    }

    private fun requestHighRefreshRate() {
        runCatching {
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return
            val currentMode = activeDisplay.mode
            val bestMode = activeDisplay.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
                ?: return
            if (bestMode.refreshRate > currentMode.refreshRate + 1f) {
                val attrs = window.attributes
                attrs.preferredDisplayModeId = bestMode.modeId
                window.attributes = attrs
            }
        }
    }
}

@Composable
private fun FocusSyncAppRoot() {
    val context = LocalContext.current
    val prefsStore = remember(context) { LocalPreferencesStore(context.applicationContext) }
    val prefsOrNull by prefsStore.preferencesFlow.collectAsStateWithLifecycle(initialValue = null)
    val prefs = prefsOrNull ?: AppPreferences()
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val firebaseReady = remember(context) {
        runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
    }
    val firebaseAuth = remember(firebaseReady) {
        if (firebaseReady) runCatching { Firebase.auth }.getOrNull() else null
    }

    var currentUser by remember { mutableStateOf(firebaseAuth?.currentUser) }
    var showExplicitSignIn by rememberSaveable { mutableStateOf(false) }
    var autoSignInChecked by rememberSaveable { mutableStateOf(firebaseAuth?.currentUser != null || !firebaseReady) }

    DisposableEffect(firebaseAuth) {
        if (firebaseAuth == null) return@DisposableEffect onDispose {}
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser != null) {
                showExplicitSignIn = false
                autoSignInChecked = true
            }
        }
        firebaseAuth.addAuthStateListener(listener)
        onDispose { firebaseAuth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(prefsOrNull != null, firebaseAuth) {
        if (prefsOrNull == null) return@LaunchedEffect
        if (firebaseAuth == null) {
            autoSignInChecked = true
            return@LaunchedEffect
        }
        if (firebaseAuth.currentUser != null) {
            autoSignInChecked = true
            if (!prefs.onboardingDismissed) {
                scope.launch { prefsStore.setOnboardingDismissed(true) }
            }
            return@LaunchedEffect
        }
        if (!autoSignInChecked) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = {
                    currentUser = firebaseAuth.currentUser
                    showExplicitSignIn = false
                    autoSignInChecked = true
                    scope.launch { prefsStore.setOnboardingDismissed(true) }
                },
                onUnauthenticated = {
                    autoSignInChecked = true
                }
            )
        }
    }

    FocusSyncTheme(
        themeMode = prefs.themeMode,
        language = prefs.language,
        reduceMotion = prefs.reduceMotion,
        blurEnabled = prefs.blurEnabled
    ) {
        val loadedPrefs = prefsOrNull
        if (loadedPrefs == null) {
            FocusSurfaceBackground {
                Box(modifier = Modifier.fillMaxSize())
            }
            return@FocusSyncTheme
        }

        val user = currentUser
        val strings = LocalAppStrings.current
        val isFirstRunPending = user == null && !loadedPrefs.onboardingDismissed
        val shouldWaitForFirstRunAutoSignIn = isFirstRunPending && !autoSignInChecked && !showExplicitSignIn

        when {
            shouldWaitForFirstRunAutoSignIn -> {
                FocusSurfaceBackground {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }

            showExplicitSignIn || isFirstRunPending -> {
                BackHandler(enabled = showExplicitSignIn && loadedPrefs.onboardingDismissed) {
                    showExplicitSignIn = false
                }
                AuthScreen(
                    onToggleLanguage = { lang: AppLanguage ->
                        scope.launch { prefsStore.setLanguage(lang) }
                    },
                    onAuthSuccess = {
                        currentUser = firebaseAuth?.currentUser
                        showExplicitSignIn = false
                        scope.launch { prefsStore.setOnboardingDismissed(true) }
                    },
                    onContinueOffline = {
                        showExplicitSignIn = false
                        scope.launch { prefsStore.setOnboardingDismissed(true) }
                    }
                )
            }

            else -> {
                val vmKey = user?.uid ?: "local_offline_session"
                key(vmKey) {
                    val vm: FocusSyncViewModel = viewModel(
                        key = vmKey,
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY])
                                val dbId = app.getString(R.string.firestore_database_id)
                                val firestore = if (firebaseReady) {
                                    runCatching { FirebaseFirestore.getInstance(dbId) }.getOrNull()
                                } else null
                                val localDb = FocusSyncDatabase.getInstance(app)
                                FocusSyncViewModel(
                                    repository = FocusSyncRepository(firestore, localDb, firebaseAuth),
                                    prefsStore = LocalPreferencesStore(app),
                                    usageMonitor = UsageMonitor(app),
                                    recommender = GeminiRecommenderService(),
                                    networkMonitor = NetworkMonitor(app),
                                    currentUserId = user?.uid.orEmpty(),
                                    displayName = user?.displayName ?: strings.localOfflineAccountLabel,
                                    email = user?.email,
                                    limitTimersStore = LimitTimersStore(app),
                                    appContext = app,
                                    extensionQuotaStore = ExtensionQuotaStore(app)
                                )
                            }
                        }
                    )
                    FocusSyncMainShell(
                        viewModel = vm,
                        userEmail = user?.email.orEmpty(),
                        userName = user?.displayName ?: strings.localOfflineAccountLabel,
                        isSignedIn = user != null,
                        onRequestSignIn = { showExplicitSignIn = true }
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusSyncMainShell(
    viewModel: FocusSyncViewModel,
    userEmail: String,
    userName: String,
    isSignedIn: Boolean = true,
    onRequestSignIn: () -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 4 })
    var secondaryRoute by rememberSaveable { mutableStateOf(SecondaryRoute.NONE) }
    var inLimitsSubScreen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val limitTimers by viewModel.limitTimers.collectAsStateWithLifecycle()
    val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()
    val groupsState by viewModel.groupsState.collectAsStateWithLifecycle()
    val policiesState by viewModel.policiesState.collectAsStateWithLifecycle()
    val quotasState by viewModel.quotasState.collectAsStateWithLifecycle()
    val commandsState by viewModel.commandsState.collectAsStateWithLifecycle()
    val focusState by viewModel.focusSessionsState.collectAsStateWithLifecycle()
    val goalsState by viewModel.goalsState.collectAsStateWithLifecycle()
    val tamperState by viewModel.tamperEventsState.collectAsStateWithLifecycle()
    val overrideState by viewModel.overrideLogsState.collectAsStateWithLifecycle()
    val recsState by viewModel.recommendationsState.collectAsStateWithLifecycle()
    val activeHousehold by viewModel.activeHousehold.collectAsStateWithLifecycle()
    val activePairingToken by viewModel.activePairingToken.collectAsStateWithLifecycle()
    val isPairingBusy by viewModel.isPairingBusy.collectAsStateWithLifecycle()
    val pairingError by viewModel.pairingError.collectAsStateWithLifecycle()
    val selectedDeviceApps by viewModel.selectedDeviceApps.collectAsStateWithLifecycle()

    val currentDeviceId by viewModel.currentDeviceId.collectAsStateWithLifecycle()
    val usageSummary by viewModel.usageSummary.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val pendingQueueCount by viewModel.pendingQueueCount.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val lastSyncEpochMs by viewModel.lastSyncEpochMs.collectAsStateWithLifecycle()
    val lastSyncError by viewModel.lastSyncError.collectAsStateWithLifecycle()
    val reservedQuotas by viewModel.reservedQuotas.collectAsStateWithLifecycle()
    val breakAlertPolicy by viewModel.breakAlertPolicy.collectAsStateWithLifecycle()
    val isAnalyzingRecs by viewModel.isAnalyzingRecs.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val focusSecondsLeft by viewModel.focusSecondsLeft.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val shieldApp by viewModel.shieldApp.collectAsStateWithLifecycle()
    val hasUsagePerm by viewModel.hasUsagePermission.collectAsStateWithLifecycle()
    val hasNotifPerm by viewModel.hasNotifPermission.collectAsStateWithLifecycle()
    val permissionStatuses by viewModel.permissionStatuses.collectAsStateWithLifecycle()
    val isSystemPowerSave by viewModel.isSystemPowerSaveMode.collectAsStateWithLifecycle()
    val isProtectionActive by viewModel.isProtectionActive.collectAsStateWithLifecycle()
    val extensionQuotaState by viewModel.extensionQuotaState.collectAsStateWithLifecycle()

    val effectiveBlurEnabled = prefs.blurEnabled &&
        prefs.batteryProfile != BatteryProfile.ULTRA &&
        !isSystemPowerSave
    val effectiveReduceMotion = prefs.reduceMotion ||
        prefs.batteryProfile == BatteryProfile.ULTRA ||
        isSystemPowerSave

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onAppForegroundChanged(true)
                Lifecycle.Event.ON_RESUME -> viewModel.refreshLocalUsageAndPermissions()
                Lifecycle.Event.ON_STOP -> viewModel.onAppForegroundChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { viewModel.refreshLocalUsageAndPermissions() }
    )

    LaunchedEffect(bannerMessage) {
        bannerMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBannerMessage()
        }
    }

    val navigateToPage: (Int) -> Unit = { page ->
        secondaryRoute = SecondaryRoute.NONE
        if (pagerState.currentPage != page) {
            scope.launch {
                if (effectiveReduceMotion) {
                    pagerState.scrollToPage(page)
                } else {
                    pagerState.animateScrollToPage(page)
                }
            }
        }
    }

    BackHandler(enabled = secondaryRoute != SecondaryRoute.NONE || pagerState.currentPage != 0) {
        if (secondaryRoute != SecondaryRoute.NONE) {
            secondaryRoute = SecondaryRoute.NONE
        } else {
            navigateToPage(0)
        }
    }

    val navItems = remember(strings) {
        listOf(
            CapsuleNavItem(0, strings.navDashboard, Icons.Filled.Home, Icons.Outlined.Home, "nav_dashboard"),
            CapsuleNavItem(1, strings.navLimits, Icons.Filled.Shield, Icons.Outlined.Shield, "nav_limits"),
            CapsuleNavItem(2, strings.navFocus, Icons.Filled.SelfImprovement, Icons.Outlined.SelfImprovement, "nav_focus"),
            CapsuleNavItem(3, strings.navAnalytics, Icons.Filled.BarChart, Icons.Outlined.BarChart, "nav_analytics")
        )
    }

    val devices = (devicesState as? UiState.Success)?.data.orEmpty()
    val groups = (groupsState as? UiState.Success)?.data.orEmpty()
    val policies = (policiesState as? UiState.Success)?.data.orEmpty()
    val quotas = (quotasState as? UiState.Success)?.data.orEmpty()
    val commands = (commandsState as? UiState.Success)?.data.orEmpty()
    val focusSessions = (focusState as? UiState.Success)?.data.orEmpty()
    val goals = (goalsState as? UiState.Success)?.data.orEmpty()
    val tamperEvents = (tamperState as? UiState.Success)?.data.orEmpty()
    val overrideLogs = (overrideState as? UiState.Success)?.data.orEmpty()
    val recommendations = (recsState as? UiState.Success)?.data.orEmpty()

    val directionSign = if (layoutDirection == LayoutDirection.Rtl) -1 else 1

    val backdropState = rememberFocusBackdropState()
    val tokens = LocalGlassTokens.current
    val systemDark = isSystemInDarkTheme()
    var scrubFractionOverride by remember { mutableFloatStateOf(-1f) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useSidebar = maxWidth >= 768.dp

        val showCapsule = !useSidebar && secondaryRoute == SecondaryRoute.NONE && !(pagerState.currentPage == 1 && inLimitsSubScreen)
        val showDockedSettingsBar = !useSidebar && secondaryRoute == SecondaryRoute.SETTINGS
        val shouldCaptureBackdrop = effectiveBlurEnabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            showCapsule

        LaunchedEffect(shouldCaptureBackdrop) {
            if (!shouldCaptureBackdrop) {
                backdropState.reset()
            }
        }

        CompositionLocalProvider(
            LocalBlurEnabled provides effectiveBlurEnabled,
            LocalReduceMotion provides effectiveReduceMotion,
            LocalBackdropState provides if (shouldCaptureBackdrop) backdropState else null
        ) {
            FocusSurfaceBackground {

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.padding(
                            horizontal = 20.dp,
                            vertical = when {
                                showCapsule -> 96.dp
                                showDockedSettingsBar -> 78.dp
                                else -> 16.dp
                            }
                        )
                    ) { data ->
                        Surface(
                            shape = RoundedCornerShape(FocusRadius.pill),
                            color = if (tokens.isDark) Color(0xFF2B2924).copy(alpha = 0.96f)
                            else Color(0xFF111827).copy(alpha = 0.95f),
                            border = BorderStroke(1.dp, tokens.glassBorder.copy(alpha = if (tokens.isDark) 0.7f else 0.16f)),
                            shadowElevation = 6.dp
                        ) {
                            Text(
                                text = data.visuals.message,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFFF5F2EC),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .backdropSource(
                            backdropState = backdropState,
                            enabled = shouldCaptureBackdrop,
                            pauseRecording = pagerState.isScrollInProgress
                        )
                        .statusBarsPadding()
                ) {
                    if (useSidebar) {
                        GlassSidebar(
                            items = navItems,
                            selectedPage = pagerState.currentPage,
                            onSelectPage = navigateToPage,
                            onOpenDevices = { secondaryRoute = SecondaryRoute.DEVICES },
                            onOpenSettings = { secondaryRoute = SecondaryRoute.SETTINGS },
                            isDevicesSelected = secondaryRoute == SecondaryRoute.DEVICES,
                            isSettingsSelected = secondaryRoute == SecondaryRoute.SETTINGS,
                            onToggleTheme = {
                                val nextTheme = when (prefs.themeMode) {
                                    ThemeMode.DARK -> ThemeMode.LIGHT
                                    ThemeMode.LIGHT -> ThemeMode.DARK
                                    ThemeMode.SYSTEM -> if (systemDark) ThemeMode.LIGHT else ThemeMode.DARK
                                }
                                viewModel.setThemeMode(nextTheme)
                            },
                            onToggleLanguage = {
                                val nextLang = if (prefs.language == AppLanguage.FA) AppLanguage.EN else AppLanguage.FA
                                viewModel.setLanguage(nextLang)
                            }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        AnimatedContent(
                            targetState = secondaryRoute,
                            transitionSpec = {
                                if (prefs.reduceMotion) {
                                    fadeIn(FocusMotion.fastTween(true)) togetherWith fadeOut(FocusMotion.fastTween(true))
                                } else if (targetState != SecondaryRoute.NONE) {
                                    (slideInHorizontally(FocusMotion.standardSpring(false)) { it / 4 * directionSign } + fadeIn(FocusMotion.fastTween(false))) togetherWith
                                        (slideOutHorizontally(FocusMotion.standardSpring(false)) { -it / 6 * directionSign } + fadeOut(FocusMotion.fastTween(false)))
                                } else {
                                    (slideInHorizontally(FocusMotion.standardSpring(false)) { -it / 6 * directionSign } + fadeIn(FocusMotion.fastTween(false))) togetherWith
                                        (slideOutHorizontally(FocusMotion.standardSpring(false)) { it / 4 * directionSign } + fadeOut(FocusMotion.fastTween(false)))
                                }
                            },
                            label = "secondary_route_transition"
                        ) { route ->
                            when (route) {
                                SecondaryRoute.NONE -> {
                                    HorizontalPager(
                                        state = pagerState,
                                        beyondViewportPageCount = 1,
                                        userScrollEnabled = !(pagerState.currentPage == 1 && inLimitsSubScreen),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("main_horizontal_pager")
                                    ) { page ->
                                        when (page) {
                                            0 -> DashboardScreen(
                                                devices = devices,
                                                policies = policies,
                                                quotas = quotas,
                                                focusSessions = focusSessions,
                                                recommendations = recommendations,
                                                usageSummary = usageSummary,
                                                prefs = prefs,
                                                hasUsagePermission = hasUsagePerm,
                                                isProtectionActive = isProtectionActive,
                                                permissionStatuses = permissionStatuses,
                                                pendingQueueCount = pendingQueueCount,
                                                syncState = syncState,
                                                reservedQuotas = reservedQuotas,
                                                breakAlertPolicy = breakAlertPolicy,
                                                isAnalyzingRecs = isAnalyzingRecs,
                                                isSyncing = isSyncing,
                                                focusSecondsLeft = focusSecondsLeft,
                                                onGrantUsageAccess = viewModel::openUsageAccessSettings,
                                                onForceSync = { viewModel.forceSyncNow(silent = false) },
                                                onDismissBreakAlert = viewModel::dismissBreakAlert,
                                                onOpenFocus = { navigateToPage(2) },
                                                onQuickStartFocus = { minutes ->
                                                    viewModel.startFocusSession(
                                                        title = strings.focusTitle,
                                                        durationMinutes = minutes,
                                                        blockedPackages = policies.filter { it.enabled }.map { it.packageId },
                                                        allowedEssentials = emptyList(),
                                                        strictMode = true,
                                                        crossDevice = isSignedIn,
                                                        participatingIds = if (isSignedIn) devices.map { it.id } else emptyList()
                                                    )
                                                    navigateToPage(2)
                                                },
                                                onOpenLimits = { navigateToPage(1) },
                                                onOpenDevices = { secondaryRoute = SecondaryRoute.DEVICES },
                                                onOpenSettings = { secondaryRoute = SecondaryRoute.SETTINGS },
                                                onSelectProfile = viewModel::setActiveProfile,
                                                onToggleBedtime = { enabled ->
                                                    viewModel.setBedtimeConfig(
                                                        enabled,
                                                        prefs.bedtimeStartMin,
                                                        prefs.bedtimeEndMin,
                                                        prefs.bedtimeDndEnabled
                                                    )
                                                },
                                                onPreviewShield = viewModel::openShieldPreview,
                                                onAnalyzeHabits = viewModel::generateSmartRecommendations,
                                                onApplyRecommendation = viewModel::applyRecommendation,
                                                onDismissRecommendation = viewModel::dismissRecommendation
                                            )

                                            1 -> LimitsScreen(
                                                installedApps = installedApps,
                                                policies = policies,
                                                quotas = quotas,
                                                limitRules = limitTimers,
                                                usageSummary = usageSummary,
                                                dailyScreenTimeGoalMinutes = prefs.dailyScreenTimeGoalMinutes,
                                                reduceMotion = prefs.reduceMotion,
                                                onSetDailyScreenTimeGoal = viewModel::setDailyScreenTimeGoalMinutes,
                                                onSaveRule = viewModel::saveLimitTimerRule,
                                                onToggleRule = viewModel::toggleLimitTimerRule,
                                                onDuplicateRule = viewModel::duplicateLimitTimerRule,
                                                onDeleteRule = viewModel::deleteLimitTimerRule,
                                                onRequestOverride = viewModel::logEmergencyOverride,
                                                onSavePolicy = viewModel::savePolicy,
                                                onDeletePolicy = viewModel::deletePolicy,
                                                onApplyGroupLimit = viewModel::applyGroupLimit,
                                                extensionQuotaState = extensionQuotaState,
                                                onSaveExtensionQuotas = viewModel::updateExtensionWeeklyQuotas,
                                                onSubScreenChanged = { inSub -> inLimitsSubScreen = inSub }
                                            )

                                            2 -> FocusScreen(
                                                focusSessions = focusSessions,
                                                devices = devices,
                                                policies = policies,
                                                overrideLogs = overrideLogs,
                                                focusSecondsLeft = focusSecondsLeft,
                                                prefs = prefs,
                                                onStartSession = viewModel::startFocusSession,
                                                onUpdateSessionStatus = viewModel::updateFocusStatus,
                                                onLogOverride = viewModel::logEmergencyOverride
                                            )

                                            else -> AnalyticsScreen(
                                                devices = devices,
                                                policies = policies,
                                                quotas = quotas,
                                                goals = goals,
                                                overrideLogs = overrideLogs,
                                                usageSummary = usageSummary,
                                                prefs = prefs,
                                                onOpenSettings = { secondaryRoute = SecondaryRoute.SETTINGS }
                                            )
                                        }
                                    }
                                }

                                SecondaryRoute.DEVICES -> DevicesScreen(
                                    devices = devices,
                                    groups = groups,
                                    commands = commands,
                                    tamperEvents = tamperEvents,
                                    currentDeviceId = currentDeviceId,
                                    household = activeHousehold,
                                    currentDeviceRole = prefs.deviceRole,
                                    sharedQuotas = quotas,
                                    activePairingToken = activePairingToken,
                                    isPairingBusy = isPairingBusy,
                                    pairingError = pairingError,
                                    selectedDeviceApps = selectedDeviceApps,
                                    onGenerateInvite = viewModel::generatePairingInvite,
                                    onClearInvite = viewModel::clearPairingInvite,
                                    onJoinHousehold = viewModel::joinHouseholdWithCodeOrQr,
                                    onClearPairingError = viewModel::clearPairingError,
                                    onInspectDeviceApps = viewModel::inspectDeviceApps,
                                    onRenameDevice = viewModel::renameDevice,
                                    onCreateGroup = viewModel::createGroup,
                                    onSendCommand = viewModel::sendRemoteCommand,
                                    onRemoveDevice = viewModel::removeDevice,
                                    onBack = { secondaryRoute = SecondaryRoute.NONE }
                                )

                                SecondaryRoute.SETTINGS -> SettingsScreen(
                                    userEmail = userEmail,
                                    userName = userName,
                                    isSignedIn = isSignedIn,
                                    prefs = prefs,
                                    hasUsagePermission = hasUsagePerm,
                                    hasNotifPermission = hasNotifPerm,
                                    permissionStatuses = permissionStatuses,
                                    isSystemPowerSaveMode = isSystemPowerSave,
                                    pendingQueueCount = pendingQueueCount,
                                    syncState = syncState,
                                    lastSyncEpochMs = lastSyncEpochMs,
                                    lastSyncError = lastSyncError,
                                    onSetLanguage = viewModel::setLanguage,
                                    onSetThemeMode = viewModel::setThemeMode,
                                    onSetOfflinePolicy = viewModel::setOfflinePolicy,
                                    onSetBatteryProfile = viewModel::setBatteryProfile,
                                    onSetReduceMotion = viewModel::setReduceMotion,
                                    onSetBlurEnabled = viewModel::setBlurEnabled,
                                    onSetNotificationsEnabled = viewModel::setNotificationsEnabled,
                                    onSetBreakRemindersEnabled = viewModel::setBreakRemindersEnabled,
                                    onSetMindfulPauseEnabled = viewModel::setMindfulPauseEnabled,
                                    onSetBedtimeConfig = viewModel::setBedtimeConfig,
                                    onSetDailyFocusGoalMinutes = viewModel::setDailyFocusGoalMinutes,
                                    onGrantUsageAccess = viewModel::openUsageAccessSettings,
                                    onRequestNotifPermission = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                    onGrantOverlayAccess = viewModel::openOverlayPermissionSettings,
                                    onGrantBatteryUnrestricted = viewModel::openBatteryOptimizationSettings,
                                    onGrantExactAlarms = viewModel::openExactAlarmSettings,
                                    onGrantDndAccess = viewModel::openDndAccessSettings,
                                    onGrantAccessibility = viewModel::openAccessibilitySettings,
                                    onSetTamperGuardEnabled = viewModel::setTamperGuardEnabled,
                                    onOpenAppSettings = viewModel::openAppDetailsSettings,
                                    onForceSync = { viewModel.forceSyncNow(silent = false) },
                                    onRefreshReservations = viewModel::refreshOfflineReservations,
                                    onDeleteReports = viewModel::deleteReports,
                                    onDeleteAccountData = {
                                        viewModel.deleteAllAccountData {
                                            if (isSignedIn) signOutUser(credentialManager, scope)
                                            else onRequestSignIn()
                                        }
                                    },
                                    onSignOut = {
                                        if (isSignedIn) signOutUser(credentialManager, scope)
                                        else onRequestSignIn()
                                    },
                                    isProtectionActive = isProtectionActive,
                                    extensionQuotaState = extensionQuotaState,
                                    onSaveExtensionQuotas = viewModel::updateExtensionWeeklyQuotas,
                                    onBack = { secondaryRoute = SecondaryRoute.NONE }
                                )
                            }
                        }
                    }
                }

                if (showCapsule) {
                    val liveFraction = if (scrubFractionOverride >= 0f) {
                        scrubFractionOverride
                    } else {
                        pagerState.currentPage + pagerState.currentPageOffsetFraction
                    }
                    FloatingNavCapsule(
                        items = navItems,
                        selectedPage = pagerState.currentPage,
                        pageFraction = liveFraction,
                        onScrubPage = { f ->
                            scrubFractionOverride = f
                            val pageIdx = kotlin.math.round(f).toInt().coerceIn(0, 3)
                            val offsetFrac = (f - pageIdx).coerceIn(-0.5f, 0.5f)
                            scope.launch {
                                try {
                                    pagerState.scrollToPage(pageIdx, offsetFrac)
                                } catch (_: Throwable) { }
                            }
                        },
                        onScrubCancel = {
                            scrubFractionOverride = -1f
                        },
                        onSelectPage = { page ->
                            scrubFractionOverride = -1f
                            navigateToPage(page)
                        },
                        reduceMotion = effectiveReduceMotion,
                        blurEnabled = effectiveBlurEnabled,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                } else if (showDockedSettingsBar) {
                    DockedNavBar(
                        items = navItems,
                        selectedPage = -1,
                        onSelectPage = navigateToPage,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
                }
            }
            }
        }
    }

    shieldApp?.let { policy ->
        BlockShieldDialog(
            policy = policy,
            quotaState = extensionQuotaState,
            onDismiss = viewModel::dismissShieldPreview,
            onRequestOverride = viewModel::logEmergencyOverride
        )
    }
}
