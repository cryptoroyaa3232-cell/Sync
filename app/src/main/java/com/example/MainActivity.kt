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
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.ime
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
import androidx.compose.ui.platform.LocalDensity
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
import com.example.ui.components.FloatingNavCapsule
import com.example.ui.components.FocusSurfaceBackground
import com.example.ui.components.GlassSidebar
import com.example.ui.components.LaunchSplashOverlay
import com.example.update.AppUpdateManager
import com.example.update.UpdateCheckState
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
import com.example.ui.screens.DevicesHubScreen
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
import com.example.viewmodel.FocusSyncViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

import com.example.data.local.LocalLanStore
import com.example.data.model.DeviceMode
import com.example.security.ParentPinManager
import com.example.ui.screens.FamilyOnboardingScreen
import com.example.ui.screens.FamilySpaceScreen
import com.example.ui.screens.GeminiAssistantScreen
import com.example.ui.screens.ParentPinDialog
import com.example.viewmodel.FamilyAndAiCoordinator

private enum class SecondaryRoute {
    NONE,
    DEVICES,
    SETTINGS,
    AI_ASSISTANT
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
    val lanStore = remember(context) { LocalLanStore(context.applicationContext) }
    val prefsOrNull by prefsStore.preferencesFlow.collectAsStateWithLifecycle(initialValue = null)
    val familyCfgOrNull by lanStore.configFlow.collectAsStateWithLifecycle(initialValue = null)
    val prefs = prefsOrNull ?: AppPreferences()
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val updateManager = remember(context) { AppUpdateManager(context.applicationContext) }
    var showSplash by rememberSaveable { mutableStateOf(true) }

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

    LaunchedEffect(prefsOrNull != null) {
        if (prefsOrNull != null) {
            updateManager.autoCheckIfDue()
        }
    }

    FocusSyncTheme(
        themeMode = prefs.themeMode,
        language = prefs.language,
        reduceMotion = prefs.reduceMotion,
        blurEnabled = prefs.blurEnabled
    ) {
        val loadedPrefs = prefsOrNull
        val loadedFamily = familyCfgOrNull
        Box(modifier = Modifier.fillMaxSize()) {
            if (loadedPrefs == null || loadedFamily == null) {
                FocusSurfaceBackground {
                    Box(modifier = Modifier.fillMaxSize())
                }
            } else {
                val user = currentUser
                val strings = LocalAppStrings.current
                val needsFamilyOnboarding = !loadedFamily.setupCompleted && !showExplicitSignIn

                when {
                    showExplicitSignIn -> {
                        BackHandler {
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

                    needsFamilyOnboarding -> {
                        FamilyOnboardingScreen(
                            onToggleLanguage = { lang ->
                                scope.launch { prefsStore.setLanguage(lang) }
                            },
                            onComplete = { mode, familyName, deviceName, rawPin ->
                                scope.launch {
                                    var salt = ""
                                    var hash = ""
                                    if (rawPin.isNotBlank() && ParentPinManager.isValidPinFormat(rawPin)) {
                                        salt = ParentPinManager.generateSaltHex()
                                        hash = ParentPinManager.hashPin(rawPin, salt)
                                    }
                                    lanStore.completeOnboarding(mode, familyName, deviceName, hash, salt)
                                    prefsStore.setOnboardingDismissed(true)
                                    if (mode == DeviceMode.PARENT) {
                                        prefsStore.setRemoteDeviceLocked(false)
                                    }
                                }
                            },
                            onRequestGoogleSignIn = { showExplicitSignIn = true }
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
                                updateManager = updateManager,
                                userEmail = user?.email.orEmpty(),
                                userName = user?.displayName ?: strings.localOfflineAccountLabel,
                                userPhotoUrl = user?.photoUrl?.toString().orEmpty(),
                                isSignedIn = user != null,
                                onRequestSignIn = { showExplicitSignIn = true }
                            )
                        }
                    }
                }
            }

            if (showSplash) {
                LaunchSplashOverlay(
                    readyToDismiss = loadedPrefs != null && loadedFamily != null,
                    onFinished = { showSplash = false }
                )
            }
        }
    }
}

@Composable
private fun FocusSyncMainShell(
    viewModel: FocusSyncViewModel,
    updateManager: AppUpdateManager,
    userEmail: String,
    userName: String,
    userPhotoUrl: String = "",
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
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val shieldApp by viewModel.shieldApp.collectAsStateWithLifecycle()
    val isSystemPowerSave by viewModel.isSystemPowerSaveMode.collectAsStateWithLifecycle()
    val extensionQuotaState by viewModel.extensionQuotaState.collectAsStateWithLifecycle()

    val coordinator = remember(context, viewModel) {
        FamilyAndAiCoordinator(
            context = context.applicationContext,
            scope = scope,
            viewModel = viewModel,
            prefsStore = LocalPreferencesStore(context.applicationContext),
            extensionQuotaStore = ExtensionQuotaStore(context.applicationContext)
        )
    }
    DisposableEffect(coordinator) {
        onDispose { coordinator.release() }
    }

    val familyConfig by coordinator.familyConfig.collectAsStateWithLifecycle()
    val coordinatorBanner by coordinator.statusBanner.collectAsStateWithLifecycle()

    var openSettingsToAiKey by rememberSaveable { mutableStateOf(false) }
    var showPinGateForRole by remember { mutableStateOf(false) }
    var showRoleChooser by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var pinGateError by remember { mutableStateOf<String?>(null) }

    val effectiveBlurEnabled = false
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

    LaunchedEffect(bannerMessage, coordinatorBanner) {
        val msg = coordinatorBanner ?: bannerMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            if (coordinatorBanner != null) coordinator.consumeStatusBanner()
            else viewModel.clearBannerMessage()
        }
    }

    val navigateToPage: (Int) -> Unit = remember(pagerState, effectiveReduceMotion) {
        { page ->
            secondaryRoute = SecondaryRoute.NONE
            if (pagerState.currentPage != page) {
                scope.launch {
                    if (effectiveReduceMotion) {
                        pagerState.scrollToPage(page)
                    } else {
                        pagerState.animateScrollToPage(
                            page = page,
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                        )
                    }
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

    val directionSign = if (layoutDirection == LayoutDirection.Rtl) -1 else 1
    val tokens = LocalGlassTokens.current
    val systemDark = isSystemInDarkTheme()
    var scrubFractionOverride by remember { mutableFloatStateOf(-1f) }

    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useSidebar = maxWidth >= 768.dp
        val isInSettings = secondaryRoute == SecondaryRoute.SETTINGS
        val showCapsule = !useSidebar && !isImeVisible && (
            (secondaryRoute == SecondaryRoute.NONE && !(pagerState.currentPage == 1 && inLimitsSubScreen)) ||
                isInSettings
            )

        CompositionLocalProvider(
            LocalBlurEnabled provides false,
            LocalReduceMotion provides effectiveReduceMotion,
            LocalBackdropState provides null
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
                            vertical = if (showCapsule) 98.dp else 16.dp
                        )
                    ) { data ->
                        Surface(
                            shape = RoundedCornerShape(FocusRadius.pill),
                            color = if (tokens.isDark) tokens.tileSurface else Color(0xFF0F172A),
                            border = BorderStroke(1.dp, tokens.glassBorder)
                        ) {
                            Text(
                                text = data.visuals.message,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFFF2F5FA),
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
                                if (effectiveReduceMotion) {
                                    fadeIn(tween(90)) togetherWith fadeOut(tween(90))
                                } else if (targetState != SecondaryRoute.NONE) {
                                    (slideInHorizontally(tween(150, easing = FastOutSlowInEasing)) { it / 6 * directionSign } + fadeIn(tween(120))) togetherWith
                                        fadeOut(tween(100))
                                } else {
                                    fadeIn(tween(120)) togetherWith
                                        (slideOutHorizontally(tween(140, easing = FastOutSlowInEasing)) { it / 6 * directionSign } + fadeOut(tween(100)))
                                }
                            },
                            label = "secondary_route_transition"
                        ) { route ->
                            when (route) {
                                SecondaryRoute.NONE -> {
                                    HorizontalPager(
                                        state = pagerState,
                                        beyondViewportPageCount = 0,
                                        userScrollEnabled = !(pagerState.currentPage == 1 && inLimitsSubScreen),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("main_horizontal_pager")
                                    ) { page ->
                                        when (page) {
                                            0 -> {
                                                val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()
                                                val policiesState by viewModel.policiesState.collectAsStateWithLifecycle()
                                                val quotasState by viewModel.quotasState.collectAsStateWithLifecycle()
                                                val focusState by viewModel.focusSessionsState.collectAsStateWithLifecycle()
                                                val recsState by viewModel.recommendationsState.collectAsStateWithLifecycle()
                                                val usageSummary by viewModel.usageSummary.collectAsStateWithLifecycle()
                                                val hasUsagePerm by viewModel.hasUsagePermission.collectAsStateWithLifecycle()
                                                val isProtectionActive by viewModel.isProtectionActive.collectAsStateWithLifecycle()
                                                val permissionStatuses by viewModel.permissionStatuses.collectAsStateWithLifecycle()
                                                val pendingQueueCount by viewModel.pendingQueueCount.collectAsStateWithLifecycle()
                                                val syncState by viewModel.syncState.collectAsStateWithLifecycle()
                                                val reservedQuotas by viewModel.reservedQuotas.collectAsStateWithLifecycle()
                                                val breakAlertPolicy by viewModel.breakAlertPolicy.collectAsStateWithLifecycle()
                                                val isAnalyzingRecs by viewModel.isAnalyzingRecs.collectAsStateWithLifecycle()
                                                val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
                                                val focusSecondsLeft by viewModel.focusSecondsLeft.collectAsStateWithLifecycle()
                                                val updateState by updateManager.state.collectAsStateWithLifecycle()
                                                val dismissedUpdateTag by updateManager.dismissedTag.collectAsStateWithLifecycle()
                                                val availableUpdate = (updateState as? UpdateCheckState.UpdateAvailable)
                                                    ?.release
                                                    ?.takeIf { it.tagName != dismissedUpdateTag }

                                                val devices = (devicesState as? UiState.Success)?.data.orEmpty()
                                                val policies = (policiesState as? UiState.Success)?.data.orEmpty()
                                                val quotas = (quotasState as? UiState.Success)?.data.orEmpty()
                                                val focusSessions = (focusState as? UiState.Success)?.data.orEmpty()
                                                val recommendations = (recsState as? UiState.Success)?.data.orEmpty()

                                                DashboardScreen(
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
                                                    onOpenSettings = {
                                                        openSettingsToAiKey = false
                                                        secondaryRoute = SecondaryRoute.SETTINGS
                                                    },
                                                    onOpenAnalytics = { navigateToPage(3) },
                                                    onOpenGeminiAssistant = { secondaryRoute = SecondaryRoute.AI_ASSISTANT },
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
                                                    onAnalyzeHabits = {
                                                        viewModel.generateSmartRecommendations(
                                                            overrideApiKey = familyConfig.geminiApiKey,
                                                            overrideModel = familyConfig.geminiModel
                                                        )
                                                    },
                                                    onApplyRecommendation = viewModel::applyRecommendation,
                                                    onDismissRecommendation = viewModel::dismissRecommendation,
                                                    availableUpdate = availableUpdate,
                                                    onOpenUpdate = {
                                                        openSettingsToAiKey = false
                                                        secondaryRoute = SecondaryRoute.SETTINGS
                                                    },
                                                    onDismissUpdate = {
                                                        availableUpdate?.let { updateManager.dismissBannerForTag(it.tagName) }
                                                    },
                                                    userName = userName,
                                                    userPhotoUrl = userPhotoUrl,
                                                    isSignedIn = isSignedIn
                                                )
                                            }

                                            1 -> {
                                                val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
                                                val policiesState by viewModel.policiesState.collectAsStateWithLifecycle()
                                                val quotasState by viewModel.quotasState.collectAsStateWithLifecycle()
                                                val limitTimers by viewModel.limitTimers.collectAsStateWithLifecycle()
                                                val usageSummary by viewModel.usageSummary.collectAsStateWithLifecycle()

                                                LimitsScreen(
                                                    installedApps = installedApps,
                                                    policies = (policiesState as? UiState.Success)?.data.orEmpty(),
                                                    quotas = (quotasState as? UiState.Success)?.data.orEmpty(),
                                                    limitRules = limitTimers,
                                                    usageSummary = usageSummary,
                                                    dailyScreenTimeGoalMinutes = prefs.dailyScreenTimeGoalMinutes,
                                                    reduceMotion = effectiveReduceMotion,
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
                                            }

                                            2 -> {
                                                val focusState by viewModel.focusSessionsState.collectAsStateWithLifecycle()
                                                val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()
                                                val policiesState by viewModel.policiesState.collectAsStateWithLifecycle()
                                                val overrideState by viewModel.overrideLogsState.collectAsStateWithLifecycle()
                                                val focusSecondsLeft by viewModel.focusSecondsLeft.collectAsStateWithLifecycle()

                                                FocusScreen(
                                                    focusSessions = (focusState as? UiState.Success)?.data.orEmpty(),
                                                    devices = (devicesState as? UiState.Success)?.data.orEmpty(),
                                                    policies = (policiesState as? UiState.Success)?.data.orEmpty(),
                                                    overrideLogs = (overrideState as? UiState.Success)?.data.orEmpty(),
                                                    focusSecondsLeft = focusSecondsLeft,
                                                    prefs = prefs,
                                                    onStartSession = viewModel::startFocusSession,
                                                    onUpdateSessionStatus = viewModel::updateFocusStatus,
                                                    onLogOverride = viewModel::logEmergencyOverride
                                                )
                                            }

                                            else -> {
                                                val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()
                                                val policiesState by viewModel.policiesState.collectAsStateWithLifecycle()
                                                val quotasState by viewModel.quotasState.collectAsStateWithLifecycle()
                                                val goalsState by viewModel.goalsState.collectAsStateWithLifecycle()
                                                val overrideState by viewModel.overrideLogsState.collectAsStateWithLifecycle()
                                                val usageSummary by viewModel.usageSummary.collectAsStateWithLifecycle()

                                                AnalyticsScreen(
                                                    devices = (devicesState as? UiState.Success)?.data.orEmpty(),
                                                    policies = (policiesState as? UiState.Success)?.data.orEmpty(),
                                                    quotas = (quotasState as? UiState.Success)?.data.orEmpty(),
                                                    goals = (goalsState as? UiState.Success)?.data.orEmpty(),
                                                    overrideLogs = (overrideState as? UiState.Success)?.data.orEmpty(),
                                                    usageSummary = usageSummary,
                                                    prefs = prefs,
                                                    onOpenSettings = { secondaryRoute = SecondaryRoute.SETTINGS }
                                                )
                                            }
                                        }
                                    }
                                }

                                SecondaryRoute.DEVICES -> {
                                    val lanServerRunning by coordinator.lanServerRunning.collectAsStateWithLifecycle()
                                    val lanServerAddress by coordinator.lanServerAddress.collectAsStateWithLifecycle()
                                    val isLanBusy by coordinator.isLanBusy.collectAsStateWithLifecycle()
                                    val lanError by coordinator.lanError.collectAsStateWithLifecycle()
                                    val qrPayload = remember(familyConfig, lanServerAddress) {
                                        coordinator.buildCurrentLanQrPayload()
                                    }

                                    val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()
                                    val groupsState by viewModel.groupsState.collectAsStateWithLifecycle()
                                    val commandsState by viewModel.commandsState.collectAsStateWithLifecycle()
                                    val tamperEventsState by viewModel.tamperEventsState.collectAsStateWithLifecycle()
                                    val quotasState by viewModel.quotasState.collectAsStateWithLifecycle()
                                    val activeHousehold by viewModel.activeHousehold.collectAsStateWithLifecycle()
                                    val currentDeviceId by viewModel.currentDeviceId.collectAsStateWithLifecycle()
                                    val activePairingToken by viewModel.activePairingToken.collectAsStateWithLifecycle()
                                    val isPairingBusy by viewModel.isPairingBusy.collectAsStateWithLifecycle()
                                    val pairingError by viewModel.pairingError.collectAsStateWithLifecycle()
                                    val selectedDeviceApps by viewModel.selectedDeviceApps.collectAsStateWithLifecycle()

                                    DevicesHubScreen(
                                        deviceMode = familyConfig.deviceMode,
                                        isSignedIn = isSignedIn,
                                        userEmail = userEmail,
                                        onRequestSignIn = onRequestSignIn,
                                        onBack = { secondaryRoute = SecondaryRoute.NONE },
                                        cloudContent = {
                                            DevicesScreen(
                                                devices = (devicesState as? UiState.Success)?.data.orEmpty(),
                                                groups = (groupsState as? UiState.Success)?.data.orEmpty(),
                                                commands = (commandsState as? UiState.Success)?.data.orEmpty(),
                                                tamperEvents = (tamperEventsState as? UiState.Success)?.data.orEmpty(),
                                                currentDeviceId = currentDeviceId,
                                                household = activeHousehold,
                                                sharedQuotas = (quotasState as? UiState.Success)?.data.orEmpty(),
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
                                                onBack = null
                                            )
                                        },
                                        localFamilyContent = {
                                            FamilySpaceScreen(
                                                config = familyConfig,
                                                lanServerRunning = lanServerRunning,
                                                lanServerAddress = lanServerAddress,
                                                lanQrPayload = qrPayload,
                                                isLanBusy = isLanBusy,
                                                lanError = lanError,
                                                onGenerateInvite = coordinator::generateLanPairingOffer,
                                                onPairChild = coordinator::pairChildViaLan,
                                                onClearError = coordinator::clearLanError,
                                                onSendCommand = coordinator::sendParentLanCommand,
                                                onRemoveChild = coordinator::removeManagedChild,
                                                onSyncChildNow = coordinator::syncChildNow,
                                                onRequestRoleSwitch = {
                                                    if (familyConfig.deviceMode == DeviceMode.CHILD && familyConfig.hasParentPin) {
                                                        pinGateError = null
                                                        showPinGateForRole = true
                                                    } else {
                                                        showRoleChooser = true
                                                    }
                                                },
                                                onClearTamperLog = {
                                                    scope.launch { coordinator.lanStore.clearTamperEvents() }
                                                },
                                                onBack = null
                                            )
                                        }
                                    )
                                }

                                SecondaryRoute.AI_ASSISTANT -> {
                                    val aiMessages by coordinator.aiMessages.collectAsStateWithLifecycle()
                                    val aiBusy by coordinator.aiBusy.collectAsStateWithLifecycle()
                                    val canUndoAi by coordinator.canUndoAi.collectAsStateWithLifecycle()

                                    GeminiAssistantScreen(
                                        messages = aiMessages,
                                        isBusy = aiBusy,
                                        hasApiKey = familyConfig.hasGeminiKey,
                                        canUndoLastBatch = canUndoAi,
                                        onSendMessage = coordinator::sendAiPrompt,
                                        onConfirmActions = coordinator::confirmAndExecuteAiActions,
                                        onUndoLastBatch = coordinator::undoLastAiBatch,
                                        onOpenApiKeySettings = {
                                            openSettingsToAiKey = true
                                            secondaryRoute = SecondaryRoute.SETTINGS
                                        },
                                        onBack = { secondaryRoute = SecondaryRoute.NONE }
                                    )
                                }

                                SecondaryRoute.SETTINGS -> {
                                    val hasUsagePerm by viewModel.hasUsagePermission.collectAsStateWithLifecycle()
                                    val hasNotifPerm by viewModel.hasNotifPermission.collectAsStateWithLifecycle()
                                    val permissionStatuses by viewModel.permissionStatuses.collectAsStateWithLifecycle()
                                    val pendingQueueCount by viewModel.pendingQueueCount.collectAsStateWithLifecycle()
                                    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
                                    val lastSyncEpochMs by viewModel.lastSyncEpochMs.collectAsStateWithLifecycle()
                                    val lastSyncError by viewModel.lastSyncError.collectAsStateWithLifecycle()
                                    val isProtectionActive by viewModel.isProtectionActive.collectAsStateWithLifecycle()
                                    val isTestingGeminiKey by coordinator.isTestingGeminiKey.collectAsStateWithLifecycle()
                                    val geminiTestOk by coordinator.geminiKeyTestOk.collectAsStateWithLifecycle()
                                    val geminiTestMsg by coordinator.geminiKeyTestMsg.collectAsStateWithLifecycle()
                                    val availableGeminiModels by coordinator.availableGeminiModels.collectAsStateWithLifecycle()
                                    val isLoadingGeminiModels by coordinator.isLoadingGeminiModels.collectAsStateWithLifecycle()
                                    val geminiModelsError by coordinator.geminiModelsError.collectAsStateWithLifecycle()
                                    val updateState by updateManager.state.collectAsStateWithLifecycle()
                                    val updateRepoSlug by updateManager.repoSlug.collectAsStateWithLifecycle()
                                    val updateLastCheckMs by updateManager.lastCheckMs.collectAsStateWithLifecycle()

                                    SettingsScreen(
                                        userEmail = userEmail,
                                        userName = userName,
                                        userPhotoUrl = userPhotoUrl,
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
                                        deviceMode = familyConfig.deviceMode,
                                        geminiApiKey = familyConfig.geminiApiKey,
                                        geminiModel = familyConfig.geminiModel,
                                        isTestingGeminiKey = isTestingGeminiKey,
                                        geminiTestOk = geminiTestOk,
                                        geminiTestMessage = geminiTestMsg,
                                        onSaveGeminiKey = coordinator::saveGeminiApiKey,
                                        onTestGeminiKey = coordinator::testGeminiApiKey,
                                        onClearGeminiKey = coordinator::clearGeminiApiKey,
                                        onOpenGeminiAssistant = { secondaryRoute = SecondaryRoute.AI_ASSISTANT },
                                        availableGeminiModels = availableGeminiModels,
                                        isLoadingGeminiModels = isLoadingGeminiModels,
                                        geminiModelsError = geminiModelsError,
                                        onFetchGeminiModels = coordinator::fetchGeminiModels,
                                        onRequestRoleSwitch = {
                                            if (familyConfig.deviceMode == DeviceMode.CHILD && familyConfig.hasParentPin) {
                                                pinGateError = null
                                                showPinGateForRole = true
                                            } else {
                                                showRoleChooser = true
                                            }
                                        },
                                        onRequestChangePin = {
                                            showSetPinDialog = true
                                        },
                                        openAiKeyInitially = openSettingsToAiKey,
                                        appVersionName = updateManager.currentVersionName,
                                        updateRepoSlug = updateRepoSlug,
                                        updateLastCheckMs = updateLastCheckMs,
                                        updateState = updateState,
                                        onCheckUpdateNow = {
                                            scope.launch { updateManager.checkForUpdates(silentIfNoRelease = false) }
                                        },
                                        onSaveUpdateRepo = updateManager::updateRepoSlug,
                                        onOpenUpdateUrl = updateManager::openUrl,
                                        onOpenReleasesPage = updateManager::openReleasesPage,
                                        onBack = {
                                            openSettingsToAiKey = false
                                            secondaryRoute = SecondaryRoute.NONE
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (showCapsule) {
                    FloatingNavCapsule(
                        items = navItems,
                        selectedPage = if (isInSettings) -1 else pagerState.currentPage,
                        pageFractionProvider = {
                            if (scrubFractionOverride >= 0f) {
                                scrubFractionOverride
                            } else {
                                pagerState.currentPage + pagerState.currentPageOffsetFraction
                            }
                        },
                        onScrubPage = if (isInSettings) null else { f ->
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
                        blurEnabled = false,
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

    val isFa = prefs.language == AppLanguage.FA
    if (showPinGateForRole) {
        val lockSec = ParentPinManager.remainingLockoutSeconds(familyConfig.pinLockoutUntilElapsedMs)
        ParentPinDialog(
            title = if (isFa) "ورود رمز والد" else "Enter Parent PIN",
            subtitle = if (isFa) "برای تغییر نقش دستگاه کودک، رمز والد را وارد کنید." else "Enter the Parent PIN to change child device mode.",
            lockoutRemainingSeconds = lockSec,
            errorText = pinGateError,
            onSubmit = { entered ->
                scope.launch {
                    val ok = coordinator.verifyParentPinAndTrackAttempt(entered)
                    if (ok) {
                        pinGateError = null
                        showPinGateForRole = false
                        showRoleChooser = true
                    } else {
                        pinGateError = if (isFa) "رمز والد اشتباه است." else "Incorrect Parent PIN."
                    }
                }
            },
            onDismiss = { showPinGateForRole = false }
        )
    }

    if (showRoleChooser) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showRoleChooser = false },
            title = { Text(if (isFa) "تغییر نقش دستگاه" else "Switch Device Role", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    listOf(
                        DeviceMode.PARENT to (if (isFa) "گوشی والد (مدیریت)" else "Parent Phone"),
                        DeviceMode.CHILD to (if (isFa) "گوشی کودک (تحت کنترل)" else "Child Phone"),
                        DeviceMode.PERSONAL to (if (isFa) "استفاده شخصی" else "Personal Mode")
                    ).forEach { (mode, label) ->
                        androidx.compose.material3.OutlinedButton(
                            onClick = {
                                coordinator.switchDeviceMode(mode)
                                showRoleChooser = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(label) }
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { showRoleChooser = false }) {
                    Text(if (isFa) "بستن" else "Close")
                }
            }
        )
    }

    if (showSetPinDialog) {
        ParentPinDialog(
            title = if (isFa) "تنظیم یا تغییر رمز والد" else "Set or Change Parent PIN",
            subtitle = if (isFa) "یک رمز ۴ تا ۶ رقمی امن برای قفل تنظیمات وارد کنید." else "Enter a 4-6 digit PIN to lock settings.",
            isSetMode = true,
            onSubmit = { newPin ->
                coordinator.setParentPin(newPin)
                showSetPinDialog = false
            },
            onDismiss = { showSetPinDialog = false }
        )
    }
}
