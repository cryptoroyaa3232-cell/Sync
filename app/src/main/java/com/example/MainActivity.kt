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
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.ui.components.GoalCelebrationOverlay
import com.example.ui.theme.LocalBlurEnabled
import com.example.ui.theme.LocalHapticsEnabled
import com.example.ui.theme.LocalReduceMotion
import com.example.viewmodel.FocusSyncViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

import android.os.SystemClock
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import com.example.data.local.LocalLanStore
import com.example.data.model.DeviceMode
import com.example.enforcement.FocusDeviceAdminReceiver
import com.example.security.BiometricLockHelper
import com.example.security.ParentPinManager
import com.example.ui.components.StrictDelayGuardDialog
import com.example.ui.screens.AppLockScreen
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
        handleExternalShareIntent(intent)
        setContent {
            FocusSyncAppRoot()
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleExternalShareIntent(intent)
    }

    private fun handleExternalShareIntent(incoming: android.content.Intent?) {
        if (incoming == null) return
        val action = incoming.action ?: return
        if (action != android.content.Intent.ACTION_SEND && action != android.content.Intent.ACTION_VIEW) return
        runCatching {
            val maxBytes = com.example.externaltime.ExternalTimeSyncEngine.MAX_PAYLOAD_BYTES
            val rawText = when (action) {
                android.content.Intent.ACTION_SEND -> {
                    val textExtra = incoming.getStringExtra(android.content.Intent.EXTRA_TEXT)
                    if (!textExtra.isNullOrBlank()) {
                        textExtra
                    } else {
                        val streamUri: android.net.Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            incoming.getParcelableExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            incoming.getParcelableExtra(android.content.Intent.EXTRA_STREAM)
                        }
                        streamUri?.let { readLimitedUriText(it, maxBytes) }
                    }
                }
                android.content.Intent.ACTION_VIEW -> {
                    incoming.data?.let { readLimitedUriText(it, maxBytes) }
                }
                else -> null
            } ?: return
            val label = incoming.data?.lastPathSegment?.substringAfterLast('/') ?: "shared_rules.json"
            pendingExternalIntentPayload.value = label to rawText
        }
    }

    private fun readLimitedUriText(uri: android.net.Uri, maxBytes: Int): String? {
        return contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(maxBytes + 1)
            var total = 0
            while (total < buf.size) {
                val read = stream.read(buf, total, buf.size - total)
                if (read <= 0) break
                total += read
            }
            buf.copyOf(total).toString(Charsets.UTF_8)
        }
    }

    companion object {
        val pendingExternalIntentPayload = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, String>?>(null)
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

    val rootHardwareSpecs = com.example.ui.theme.rememberLiveHardwareSpecs(context)
    val resolvedMotionTier = remember(rootHardwareSpecs, prefs.motionTierPreference, prefs.reduceMotion) {
        com.example.ui.theme.resolveMotionTier(
            specs = rootHardwareSpecs,
            preference = prefs.motionTierPreference,
            reduceMotion = prefs.reduceMotion
        )
    }
    val resolvedGlassMode = remember(resolvedMotionTier, prefs.blurEnabled, prefs.reduceMotion) {
        com.example.ui.theme.resolveGlassRenderingMode(
            tier = resolvedMotionTier,
            surfaceEffectsEnabled = prefs.blurEnabled,
            reduceMotion = prefs.reduceMotion
        )
    }

    val rootHapticSettings = remember(
        prefs.hapticsEnabled,
        prefs.hapticIntensity,
        prefs.hapticsInteractive,
        prefs.hapticsOutcome,
        prefs.hapticsSharedTime,
        prefs.hapticsSync
    ) {
        com.example.ui.haptics.HapticSettings(
            enabled = prefs.hapticsEnabled,
            intensity = prefs.hapticIntensity,
            interactiveEnabled = prefs.hapticsInteractive,
            outcomeEnabled = prefs.hapticsOutcome,
            sharedTimeEnabled = prefs.hapticsSharedTime,
            syncEnabled = prefs.hapticsSync
        )
    }

    FocusSyncTheme(
        themeMode = prefs.themeMode,
        language = prefs.language,
        reduceMotion = prefs.reduceMotion,
        hapticsEnabled = prefs.hapticsEnabled,
        blurEnabled = resolvedGlassMode == com.example.ui.theme.GlassRenderingMode.ADAPTIVE_TINT
    ) {
        com.example.ui.haptics.ProvideHapticManager(settings = rootHapticSettings) {
        androidx.compose.runtime.CompositionLocalProvider(
            com.example.ui.theme.LocalMotionTier provides resolvedMotionTier,
            com.example.ui.theme.LocalGlassRenderingMode provides resolvedGlassMode,
            com.example.ui.theme.LocalPerformanceMode provides prefs.performanceMode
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
                                hardwareSpecs = rootHardwareSpecs,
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
                    performanceMode = prefs.performanceMode,
                    onFinished = { showSplash = false }
                )
            }
        }
        }
        }
    }
}

@Composable
private fun FocusSyncMainShell(
    viewModel: FocusSyncViewModel,
    updateManager: AppUpdateManager,
    hardwareSpecs: com.example.ui.theme.DeviceHardwareSpecs,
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
    var openSettingsToPerformance by rememberSaveable { mutableStateOf(false) }
    var openSettingsToPermissions by rememberSaveable { mutableStateOf(false) }
    var showPinGateForRole by remember { mutableStateOf(false) }
    var showRoleChooser by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var pinGateError by remember { mutableStateOf<String?>(null) }

    // App-wide Lock & Anti-Bypass state
    var isAppUnlocked by rememberSaveable { mutableStateOf(false) }
    var lastBackgroundElapsedMs by remember { mutableLongStateOf(0L) }
    var isDeviceAdminActive by remember { mutableStateOf(FocusDeviceAdminReceiver.isActive(context)) }
    val biometricAvailable = remember(context) { BiometricLockHelper.canAuthenticate(context) }

    var pendingPinAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingPinTitle by remember { mutableStateOf("") }

    var pendingStrictKey by remember { mutableStateOf<String?>(null) }
    var pendingStrictLabel by remember { mutableStateOf("") }
    var pendingStrictTargetElapsedMs by remember { mutableLongStateOf(0L) }
    var pendingStrictAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val latestFamilyConfig by rememberUpdatedState(familyConfig)
    val isFaNow = prefs.language == AppLanguage.FA

    val requirePinThen: (String, () -> Unit) -> Unit = { title, action ->
        if (latestFamilyConfig.isAppLockEffective) {
            pendingPinTitle = title
            pendingPinAction = action
        } else {
            action()
        }
    }

    val requireStrictDelayThen: (String, String, () -> Unit) -> Unit = { key, label, action ->
        val cfg = latestFamilyConfig
        if (cfg.strictDelayEnabled) {
            val now = SystemClock.elapsedRealtime()
            val maxValidTarget = now + FamilyAndAiCoordinator.STRICT_UNLOCK_DELAY_MS + 10_000L
            val existing = cfg.pendingStrictUnlocks[key]
            val target = if (existing == null || existing > maxValidTarget || (now - existing) > 10L * 60_000L) {
                coordinator.startStrictUnlockCooldown(key)
                now + FamilyAndAiCoordinator.STRICT_UNLOCK_DELAY_MS
            } else {
                existing
            }
            pendingStrictKey = key
            pendingStrictLabel = label
            pendingStrictTargetElapsedMs = target
            pendingStrictAction = action
        } else {
            action()
        }
    }

    val deviceAdminLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = {
            isDeviceAdminActive = FocusDeviceAdminReceiver.isActive(context)
        }
    )

    val resolvedPerfState by viewModel.resolvedPerformanceState.collectAsStateWithLifecycle()
    val effectiveBlurEnabled = false
    val effectiveReduceMotion = prefs.reduceMotion ||
        resolvedPerfState.config.motionPolicy.forcesReducedMotion ||
        isSystemPowerSave
    val celebrationEvent by viewModel.celebrationEvent.collectAsStateWithLifecycle()

    // Dedicated coordinator for the 7 production capabilities
    val governance = remember(context) { com.example.viewmodel.GovernanceCoordinator(context) }
    val govRequests by governance.requests.collectAsStateWithLifecycle()
    val govLedger by governance.ledgerEvents.collectAsStateWithLifecycle()
    val govProfiles by governance.customProfiles.collectAsStateWithLifecycle()
    val govBusy by governance.isBusy.collectAsStateWithLifecycle()
    val govStatus by governance.statusMessage.collectAsStateWithLifecycle()
    val backupStatus by governance.backupStatus.collectAsStateWithLifecycle()
    val pendingRestoreDiff by governance.pendingRestoreDiff.collectAsStateWithLifecycle()
    var showTimeGovSheet by remember { mutableStateOf(false) }
    var showRuleProfilesSheet by remember { mutableStateOf(false) }
    var pendingExportSpec by remember {
        mutableStateOf<Triple<com.example.data.model.BackupKdfMode, CharArray?, List<com.example.data.model.BackupSection>>?>(null)
    }
    var pendingImportUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var showImportPasswordDialog by remember { mutableStateOf(false) }

    val activeHouseholdForGov by viewModel.activeHousehold.collectAsStateWithLifecycle()
    LaunchedEffect(activeHouseholdForGov?.id) {
        activeHouseholdForGov?.id?.let { governance.bindHousehold(it) }
    }

    GovernanceBackgroundObservers(
        viewModel = viewModel,
        governance = governance,
        dailyScreenTimeGoalMinutes = prefs.dailyScreenTimeGoalMinutes,
        isFa = prefs.language == AppLanguage.FA
    )

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val spec = pendingExportSpec
        pendingExportSpec = null
        if (uri != null && spec != null) {
            val currentPolicies = (viewModel.policiesState.value as? UiState.Success)?.data.orEmpty()
            governance.exportEncryptedBackupToUri(
                uri = uri,
                mode = spec.first,
                password = spec.second,
                sections = spec.third,
                policies = currentPolicies,
                appVersion = com.example.BuildConfig.VERSION_NAME,
                isFa = prefs.language == AppLanguage.FA
            )
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingImportUri = uri
            showImportPasswordDialog = true
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    com.example.ui.haptics.HapticFeedbackManager.getInstance(context).isAppForeground = true
                    viewModel.onAppForegroundChanged(true)
                    if (latestFamilyConfig.isAppLockEffective && lastBackgroundElapsedMs > 0L) {
                        val awayMs = SystemClock.elapsedRealtime() - lastBackgroundElapsedMs
                        if (awayMs > 3_000L) {
                            isAppUnlocked = false
                        }
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    isDeviceAdminActive = FocusDeviceAdminReceiver.isActive(context)
                    viewModel.refreshLocalUsageAndPermissions()
                    if (prefs.externalTimeEnabled) {
                        viewModel.externalTimeCoordinator?.maybeRunBatteryAwareAutoSync()
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    com.example.ui.haptics.HapticFeedbackManager.getInstance(context).isAppForeground = false
                    lastBackgroundElapsedMs = SystemClock.elapsedRealtime()
                    viewModel.onAppForegroundChanged(false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val pendingExternalIntent by MainActivity.pendingExternalIntentPayload.collectAsStateWithLifecycle()
    LaunchedEffect(pendingExternalIntent) {
        val item = pendingExternalIntent ?: return@LaunchedEffect
        MainActivity.pendingExternalIntentPayload.value = null
        viewModel.externalTimeCoordinator?.importFromShareIntent(item.first, item.second)
    }

    // Meaningful sync state transitions ONLY (never every Firebase snapshot)
    val observedSyncState by viewModel.syncState.collectAsStateWithLifecycle()
    val observedSyncError by viewModel.lastSyncError.collectAsStateWithLifecycle()
    var prevSyncState by remember { mutableStateOf<com.example.data.model.SyncState?>(null) }
    LaunchedEffect(observedSyncState, observedSyncError) {
        val prev = prevSyncState
        prevSyncState = observedSyncState
        if (prev == null || prev == observedSyncState) return@LaunchedEffect
        val mgr = com.example.ui.haptics.HapticFeedbackManager.getInstance(context)
        when {
            observedSyncState == com.example.data.model.SyncState.SYNC_FAILED -> {
                mgr.trigger(
                    com.example.ui.haptics.HapticEvent.SYNC_ERROR,
                    deduplicationKey = "sync_err_${observedSyncError.orEmpty().take(48)}"
                )
            }
            observedSyncState == com.example.data.model.SyncState.OFFLINE &&
                prev == com.example.data.model.SyncState.ONLINE -> {
                mgr.trigger(
                    com.example.ui.haptics.HapticEvent.SYNC_DISCONNECTED,
                    deduplicationKey = "sync_offline_transition"
                )
            }
            observedSyncState == com.example.data.model.SyncState.ONLINE &&
                (prev == com.example.data.model.SyncState.OFFLINE || prev == com.example.data.model.SyncState.SYNC_FAILED) -> {
                mgr.trigger(
                    com.example.ui.haptics.HapticEvent.SYNC_CONNECTED,
                    deduplicationKey = "sync_reconnected_transition"
                )
            }
        }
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

    var pagerNavJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var activeScrubJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var scrubFractionOverride by remember { mutableFloatStateOf(-1f) }
    var dashboardScrollTop by remember { mutableIntStateOf(0) }
    var limitsScrollTop by remember { mutableIntStateOf(0) }
    var focusScrollTop by remember { mutableIntStateOf(0) }
    var analyticsScrollTop by remember { mutableIntStateOf(0) }

    val navigateToPage: (Int) -> Unit = remember(pagerState, effectiveReduceMotion) {
        { rawPage ->
            val page = rawPage.coerceIn(0, 3)
            secondaryRoute = SecondaryRoute.NONE
            scrubFractionOverride = -1f
            activeScrubJob?.cancel()
            activeScrubJob = null
            pagerNavJob?.cancel()
            val alreadySettled = pagerState.currentPage == page &&
                kotlin.math.abs(pagerState.currentPageOffsetFraction) < 0.001f
            if (!alreadySettled) {
                pagerNavJob = scope.launch {
                    try {
                        if (effectiveReduceMotion) {
                            pagerState.scrollToPage(page, 0f)
                        } else {
                            pagerState.animateScrollToPage(
                                page = page,
                                pageOffsetFraction = 0f,
                                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                            )
                        }
                    } catch (_: kotlinx.coroutines.CancellationException) {
                        // Cancelled by newer tab selection or scrub gesture
                    }
                }
            }
        }
    }

    val handleReselectPage: (Int) -> Unit = remember {
        { page ->
            when (page) {
                0 -> dashboardScrollTop += 1
                1 -> limitsScrollTop += 1
                2 -> focusScrollTop += 1
                3 -> analyticsScrollTop += 1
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

    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useSidebar = maxWidth >= 768.dp
        val isInSettings = secondaryRoute == SecondaryRoute.SETTINGS
        val showCapsule = !useSidebar && !isImeVisible && (
            (secondaryRoute == SecondaryRoute.NONE && !(pagerState.currentPage == 1 && inLimitsSubScreen)) ||
                isInSettings
            )

        val shellMotionTier = remember(hardwareSpecs, isSystemPowerSave, prefs.motionTierPreference, effectiveReduceMotion) {
            com.example.ui.theme.resolveMotionTier(
                specs = hardwareSpecs.copy(isPowerSaveMode = hardwareSpecs.isPowerSaveMode || isSystemPowerSave),
                preference = prefs.motionTierPreference,
                reduceMotion = effectiveReduceMotion
            )
        }
        val allowSurfaceEffects = prefs.blurEnabled &&
            (shellMotionTier == com.example.ui.theme.MotionTier.FULL || Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
        val shellGlassMode = remember(shellMotionTier, allowSurfaceEffects, effectiveReduceMotion) {
            com.example.ui.theme.resolveGlassRenderingMode(
                tier = shellMotionTier,
                surfaceEffectsEnabled = allowSurfaceEffects,
                reduceMotion = effectiveReduceMotion
            )
        }

        CompositionLocalProvider(
            LocalBlurEnabled provides (shellGlassMode == com.example.ui.theme.GlassRenderingMode.ADAPTIVE_TINT),
            com.example.ui.theme.LocalMotionTier provides shellMotionTier,
            com.example.ui.theme.LocalGlassRenderingMode provides shellGlassMode,
            com.example.ui.theme.LocalPerformanceMode provides resolvedPerfState.activeMode,
            LocalReduceMotion provides effectiveReduceMotion,
            LocalHapticsEnabled provides prefs.hapticsEnabled,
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
                            onOpenSettings = {
                                requirePinThen(if (isFaNow) "ورود به تنظیمات" else "Open Settings") {
                                    secondaryRoute = SecondaryRoute.SETTINGS
                                }
                            },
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
                                if (effectiveReduceMotion || shellMotionTier == com.example.ui.theme.MotionTier.LITE) {
                                    androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                                } else if (targetState != SecondaryRoute.NONE) {
                                    (slideInHorizontally(tween(140, easing = FastOutSlowInEasing)) { it / 6 * directionSign } + fadeIn(tween(100))) togetherWith
                                        fadeOut(tween(80))
                                } else {
                                    fadeIn(tween(100)) togetherWith
                                        (slideOutHorizontally(tween(120, easing = FastOutSlowInEasing)) { it / 6 * directionSign } + fadeOut(tween(80)))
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
                                                    focusSecondsFlow = viewModel.focusSecondsLeft,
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
                                                        requirePinThen(if (isFaNow) "ورود به تنظیمات" else "Open Settings") {
                                                            openSettingsToAiKey = false
                                                            openSettingsToPerformance = false
                                                            openSettingsToPermissions = false
                                                            secondaryRoute = SecondaryRoute.SETTINGS
                                                        }
                                                    },
                                                    onOpenPermissions = {
                                                        requirePinThen(if (isFaNow) "مجوزها و حفاظت" else "Permissions & Protection") {
                                                            openSettingsToAiKey = false
                                                            openSettingsToPerformance = false
                                                            openSettingsToPermissions = true
                                                            secondaryRoute = SecondaryRoute.SETTINGS
                                                        }
                                                    },
                                                    onDismissPermissionBanner = viewModel::dismissPermissionBanner,
                                                    pendingTimeRequestsCount = govRequests.count {
                                                        it.status == com.example.data.model.TimeRequestStatus.PENDING.name
                                                    },
                                                    resolvedPerformanceState = resolvedPerfState,
                                                    onOpenPerformanceModes = {
                                                        requirePinThen(if (isFaNow) "تنظیمات عملکرد و باتری" else "Performance & battery modes") {
                                                            openSettingsToAiKey = false
                                                            openSettingsToPerformance = true
                                                            openSettingsToPermissions = false
                                                            secondaryRoute = SecondaryRoute.SETTINGS
                                                        }
                                                    },
                                                    onOpenAnalytics = { navigateToPage(3) },
                                                    onOpenGeminiAssistant = { secondaryRoute = SecondaryRoute.AI_ASSISTANT },
                                                    onOpenTimeGovernance = { showTimeGovSheet = true },
                                                    onOpenRuleProfiles = { showRuleProfilesSheet = true },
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
                                                            overrideModel = familyConfig.geminiModel,
                                                            fallbackApiKeys = familyConfig.allGeminiKeys()
                                                        )
                                                    },
                                                    onApplyRecommendation = viewModel::applyRecommendation,
                                                    onDismissRecommendation = viewModel::dismissRecommendation,
                                                    availableUpdate = availableUpdate,
                                                    onOpenUpdate = {
                                                        requirePinThen(if (isFaNow) "ورود به تنظیمات" else "Open Settings") {
                                                            openSettingsToAiKey = false
                                                            openSettingsToPerformance = false
                                                            secondaryRoute = SecondaryRoute.SETTINGS
                                                        }
                                                    },
                                                    onDismissUpdate = {
                                                        availableUpdate?.let { updateManager.dismissBannerForTag(it.tagName) }
                                                    },
                                                    userName = userName,
                                                    userPhotoUrl = userPhotoUrl,
                                                    isSignedIn = isSignedIn,
                                                    scrollToTopTrigger = dashboardScrollTop
                                                )
                                            }

                                            1 -> {
                                                val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
                                                val policiesState by viewModel.policiesState.collectAsStateWithLifecycle()
                                                val quotasState by viewModel.quotasState.collectAsStateWithLifecycle()
                                                val limitTimers by viewModel.limitTimers.collectAsStateWithLifecycle()
                                                val usageSummary by viewModel.usageSummary.collectAsStateWithLifecycle()
                                                val devicesStateForLimits by viewModel.devicesState.collectAsStateWithLifecycle()
                                                val currentDeviceIdForLimits by viewModel.currentDeviceId.collectAsStateWithLifecycle()
                                                val combinedTargetDevices = remember(devicesStateForLimits, familyConfig.managedDevices) {
                                                    val cloud = (devicesStateForLimits as? UiState.Success)?.data.orEmpty()
                                                    (cloud + familyConfig.managedDevices).distinctBy { it.id }
                                                }

                                                LimitsScreen(
                                                    installedApps = installedApps,
                                                    policies = (policiesState as? UiState.Success)?.data.orEmpty(),
                                                    quotas = (quotasState as? UiState.Success)?.data.orEmpty(),
                                                    limitRules = limitTimers,
                                                    usageSummary = usageSummary,
                                                    dailyScreenTimeGoalMinutes = prefs.dailyScreenTimeGoalMinutes,
                                                    reduceMotion = effectiveReduceMotion,
                                                    availableDevices = combinedTargetDevices,
                                                    currentDeviceId = currentDeviceIdForLimits,
                                                    onSetDailyScreenTimeGoal = viewModel::setDailyScreenTimeGoalMinutes,
                                                    onSaveRule = { rule, previousRule ->
                                                        val existing = previousRule ?: limitTimers.firstOrNull { it.id == rule.id }
                                                        val weakeningStrict = existing != null && existing.strictLocked &&
                                                            (!rule.strictLocked || !rule.enabled || rule.dailyLimitMinutes > existing.dailyLimitMinutes)
                                                        if (weakeningStrict) {
                                                            requirePinThen(if (isFaNow) "تغییر قانون سخت‌گیرانه" else "Edit strict rule") {
                                                                requireStrictDelayThen("rule_${rule.id}", rule.name) {
                                                                    viewModel.saveLimitTimerRule(rule, previousRule)
                                                                }
                                                            }
                                                        } else {
                                                            requirePinThen(if (isFaNow) "ذخیره محدودیت" else "Save limit rule") {
                                                                viewModel.saveLimitTimerRule(rule, previousRule)
                                                            }
                                                        }
                                                    },
                                                    onToggleRule = { rule, enabled ->
                                                        if (rule.strictLocked && !enabled) {
                                                            requirePinThen(if (isFaNow) "غیرفعال کردن قانون سخت‌گیرانه" else "Disable strict rule") {
                                                                requireStrictDelayThen("rule_${rule.id}", rule.name) {
                                                                    viewModel.toggleLimitTimerRule(rule, false)
                                                                }
                                                            }
                                                        } else {
                                                            viewModel.toggleLimitTimerRule(rule, enabled)
                                                        }
                                                    },
                                                    onDuplicateRule = viewModel::duplicateLimitTimerRule,
                                                    onDeleteRule = { rule ->
                                                        requirePinThen(if (isFaNow) "حذف قانون محدودیت" else "Delete limit rule") {
                                                            if (rule.strictLocked) {
                                                                requireStrictDelayThen("rule_${rule.id}", rule.name) {
                                                                    viewModel.deleteLimitTimerRule(rule)
                                                                }
                                                            } else {
                                                                viewModel.deleteLimitTimerRule(rule)
                                                            }
                                                        }
                                                    },
                                                    onRequestOverride = viewModel::logEmergencyOverride,
                                                    onSavePolicy = { policy ->
                                                        val existing = ((policiesState as? UiState.Success)?.data.orEmpty()).firstOrNull { it.id == policy.id }
                                                        val weakeningStrict = existing != null && existing.strictLocked &&
                                                            (!policy.strictLocked || !policy.enabled || policy.dailyLimitMinutes > existing.dailyLimitMinutes)
                                                        if (weakeningStrict) {
                                                            requirePinThen(if (isFaNow) "تغییر محدودیت سخت‌گیرانه" else "Edit strict policy") {
                                                                requireStrictDelayThen("policy_${policy.id}", policy.appLabel) {
                                                                    viewModel.savePolicy(policy)
                                                                }
                                                            }
                                                        } else {
                                                            requirePinThen(if (isFaNow) "ویرایش محدودیت برنامه" else "Edit app policy") {
                                                                viewModel.savePolicy(policy)
                                                            }
                                                        }
                                                    },
                                                    onDeletePolicy = { policyId ->
                                                        val existing = ((policiesState as? UiState.Success)?.data.orEmpty()).firstOrNull { it.id == policyId }
                                                        requirePinThen(if (isFaNow) "حذف محدودیت برنامه" else "Delete app policy") {
                                                            if (existing != null && existing.strictLocked) {
                                                                requireStrictDelayThen("policy_$policyId", existing.appLabel) {
                                                                    viewModel.deletePolicy(policyId)
                                                                }
                                                            } else {
                                                                viewModel.deletePolicy(policyId)
                                                            }
                                                        }
                                                    },
                                                    onApplyGroupLimit = viewModel::applyGroupLimit,
                                                    extensionQuotaState = extensionQuotaState,
                                                    onSaveExtensionQuotas = { quotas ->
                                                        requirePinThen(if (isFaNow) "تغییر سهمیه تمدید" else "Update extension quotas") {
                                                            viewModel.updateExtensionWeeklyQuotas(quotas)
                                                        }
                                                    },
                                                    onSubScreenChanged = { inSub -> inLimitsSubScreen = inSub },
                                                    scrollToTopTrigger = limitsScrollTop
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
                                                    onLogOverride = viewModel::logEmergencyOverride,
                                                    scrollToTopTrigger = focusScrollTop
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
                                                    onOpenSettings = {
                                                        requirePinThen(if (isFaNow) "ورود به تنظیمات" else "Open Settings") {
                                                            secondaryRoute = SecondaryRoute.SETTINGS
                                                        }
                                                    },
                                                    scrollToTopTrigger = analyticsScrollTop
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
                                    val qrPayload by coordinator.lanQrPayload.collectAsStateWithLifecycle()
                                    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
                                    val pendingQueueCount by viewModel.pendingQueueCount.collectAsStateWithLifecycle()
                                    val lastSyncEpochMs by viewModel.lastSyncEpochMs.collectAsStateWithLifecycle()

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
                                    val policyAcks by viewModel.policyAcksState.collectAsStateWithLifecycle()
                                    val pingLatencyMs by viewModel.pingLatencyMs.collectAsStateWithLifecycle()
                                    val isPinging by viewModel.isPinging.collectAsStateWithLifecycle()
                                    val discoveredPeers by coordinator.discoveredLanPeers.collectAsStateWithLifecycle()
                                    val permissionStatuses by viewModel.permissionStatuses.collectAsStateWithLifecycle()

                                    DevicesHubScreen(
                                        deviceMode = familyConfig.deviceMode,
                                        isSignedIn = isSignedIn,
                                        userEmail = userEmail,
                                        onRequestSignIn = onRequestSignIn,
                                        onBack = { secondaryRoute = SecondaryRoute.NONE },
                                        performanceBannerSlot = {
                                            com.example.ui.components.DeviceLocalPerformanceBanner(
                                                resolvedState = resolvedPerfState,
                                                onOpenSettings = {
                                                    requirePinThen(if (isFaNow) "تنظیمات عملکرد و باتری" else "Performance & battery modes") {
                                                        openSettingsToAiKey = false
                                                        openSettingsToPerformance = true
                                                        secondaryRoute = SecondaryRoute.SETTINGS
                                                    }
                                                }
                                            )
                                        },
                                        diagnosticsSlot = {
                                            Column {
                                                val batteryInfo = remember(context) { com.example.enforcement.DeviceTelemetryHelper.readBattery(context) }
                                                val diagDevicesState by viewModel.devicesState.collectAsStateWithLifecycle()
                                                val diagDevices = (diagDevicesState as? UiState.Success)?.data.orEmpty()
                                                val a11yLiveConnected by com.example.enforcement.FocusAccessibilityService.isConnected.collectAsStateWithLifecycle()
                                                val diagIsSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
                                                val lastSyncError by viewModel.lastSyncError.collectAsStateWithLifecycle()
                                                val lastActionSyncError by viewModel.lastActionSyncError.collectAsStateWithLifecycle()
                                                val combinedSyncError = lastActionSyncError?.takeIf { it.isNotBlank() }
                                                    ?: lastSyncError?.takeIf { it.isNotBlank() }
                                                val lastPingTransport by viewModel.lastPingTransport.collectAsStateWithLifecycle()
                                                val lastPingError by viewModel.lastPingError.collectAsStateWithLifecycle()
                                                val uniqueLanPeers = remember(discoveredPeers, familyConfig.managedDevices) {
                                                    com.example.ui.components.countUniqueLanPeers(
                                                        discoveredHosts = discoveredPeers.map { it.host },
                                                        managedAddresses = familyConfig.managedDevices.map { it.lanAddress }
                                                    )
                                                }
                                                com.example.ui.components.DeviceHealthCenterCard(
                                                    deviceName = android.os.Build.MODEL ?: "Android",
                                                    permissions = permissionStatuses,
                                                    batteryPct = batteryInfo.percentage,
                                                    isCharging = batteryInfo.isCharging,
                                                    pendingQueueCount = pendingQueueCount,
                                                    lastSyncEpochMs = lastSyncEpochMs,
                                                    lastSyncError = combinedSyncError ?: lanError,
                                                    accessibilityRunning = a11yLiveConnected,
                                                    isFa = isFaNow,
                                                    remoteDevices = diagDevices.filter { it.id != prefs.deviceId },
                                                    onAction = { action ->
                                                        when (action) {
                                                            com.example.data.model.HealthActionType.OPEN_USAGE_ACCESS -> viewModel.openUsageAccessSettings()
                                                            com.example.data.model.HealthActionType.OPEN_ACCESSIBILITY -> viewModel.openAccessibilitySettings()
                                                            com.example.data.model.HealthActionType.OPEN_OVERLAY -> viewModel.openOverlayPermissionSettings()
                                                            com.example.data.model.HealthActionType.OPEN_BATTERY_OPTIMIZATION -> viewModel.openBatteryOptimizationSettings()
                                                            com.example.data.model.HealthActionType.OPEN_EXACT_ALARM -> viewModel.openExactAlarmSettings()
                                                            com.example.data.model.HealthActionType.OPEN_DND_ACCESS -> viewModel.openDndAccessSettings()
                                                            com.example.data.model.HealthActionType.RETRY_SYNC -> viewModel.forceSyncNow(silent = false)
                                                            else -> Unit
                                                        }
                                                    }
                                                )
                                                com.example.ui.components.SyncDiagnosticsCard(
                                                    cloudOnline = isSignedIn && (syncState == com.example.data.model.SyncState.ONLINE || syncState == com.example.data.model.SyncState.SYNCING),
                                                    lanServerRunning = lanServerRunning,
                                                    discoveredLanPeerCount = uniqueLanPeers,
                                                    pendingQueueCount = pendingQueueCount,
                                                    pingLatencyMs = pingLatencyMs,
                                                    isPinging = isPinging,
                                                    policyAcks = policyAcks,
                                                    deviceMode = familyConfig.deviceMode,
                                                    enforceSharedLocksOnSelf = familyConfig.enforceSharedLocksOnSelf,
                                                    accessibilityEnabled = a11yLiveConnected && permissionStatuses.accessibilityService,
                                                    overlayEnabled = permissionStatuses.overlay,
                                                    usageAccessEnabled = permissionStatuses.usageAccess,
                                                    onToggleEnforceSelf = coordinator::setEnforceSharedLocksOnSelf,
                                                    onPingTest = viewModel::sendDiagnosticPing,
                                                    onForcePushAll = viewModel::forcePushAllPolicies,
                                                    onFixAccessibility = viewModel::openAccessibilitySettings,
                                                    onFixOverlay = viewModel::openOverlayPermissionSettings,
                                                    isSignedIn = isSignedIn,
                                                    isSyncing = diagIsSyncing,
                                                    lastSyncEpochMs = lastSyncEpochMs,
                                                    lastSyncError = combinedSyncError,
                                                    lanError = lanError,
                                                    lastPingTransport = lastPingTransport,
                                                    lastPingError = lastPingError,
                                                    onFixUsageAccess = viewModel::openUsageAccessSettings,
                                                    onSignInClick = onRequestSignIn
                                                )
                                            }
                                        },
                                        cloudContent = {
                                            DevicesScreen(
                                                devices = (devicesState as? UiState.Success)?.data.orEmpty(),
                                                groups = (groupsState as? UiState.Success)?.data.orEmpty(),
                                                commands = (commandsState as? UiState.Success)?.data.orEmpty(),
                                                tamperEvents = (tamperEventsState as? UiState.Success)?.data.orEmpty(),
                                                currentDeviceId = currentDeviceId,
                                                household = activeHousehold,
                                                currentDeviceRole = prefs.deviceRole,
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
                                                onRemoveDevice = { devId ->
                                                    requirePinThen(if (isFaNow) "حذف دستگاه" else "Remove device") {
                                                        viewModel.removeDevice(devId)
                                                    }
                                                },
                                                isOnline = syncState == com.example.data.model.SyncState.ONLINE || syncState == com.example.data.model.SyncState.SYNCING,
                                                pendingQueueCount = pendingQueueCount,
                                                lastSyncEpochMs = lastSyncEpochMs,
                                                onSyncNow = { viewModel.forceSyncNow(silent = false) },
                                                onConfigureThisDevice = viewModel::updateCurrentDeviceRoleAndName,
                                                onBack = null
                                            )
                                        },
                                        localFamilyContent = {
                                            val discoveredPeers by coordinator.discoveredLanPeers.collectAsStateWithLifecycle()
                                            val lanRttMs by coordinator.lastLanRttMs.collectAsStateWithLifecycle()
                                            val sharedLanUsage by coordinator.sharedLanUsage.collectAsStateWithLifecycle()
                                            FamilySpaceScreen(
                                                config = familyConfig,
                                                lanServerRunning = lanServerRunning,
                                                lanServerAddress = lanServerAddress,
                                                lanQrPayload = qrPayload,
                                                isLanBusy = isLanBusy,
                                                lanError = lanError,
                                                discoveredPeers = discoveredPeers,
                                                lanRttMs = lanRttMs,
                                                sharedLanUsageCount = sharedLanUsage.size,
                                                onToggleServer = coordinator::toggleLanServer,
                                                onScanPeers = coordinator::scanLanPeers,
                                                onPingNow = coordinator::pingLanNow,
                                                onGenerateInvite = coordinator::generateLanPairingOffer,
                                                onPairChild = coordinator::pairChildViaLan,
                                                onClearError = coordinator::clearLanError,
                                                onSendCommand = coordinator::sendParentLanCommand,
                                                onRemoveChild = { childId ->
                                                    requirePinThen(if (isFaNow) "حذف گوشی کودک" else "Remove child device") {
                                                        coordinator.removeManagedChild(childId)
                                                    }
                                                },
                                                onSyncChildNow = coordinator::syncChildNow,
                                                onRequestRoleSwitch = {
                                                    if (familyConfig.deviceMode == DeviceMode.CHILD && familyConfig.hasParentPin) {
                                                        pinGateError = null
                                                        showPinGateForRole = true
                                                    } else {
                                                        requirePinThen(if (isFaNow) "تغییر نقش دستگاه" else "Switch device role") {
                                                            showRoleChooser = true
                                                        }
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
                                    val availableGeminiModels by coordinator.availableGeminiModels.collectAsStateWithLifecycle()
                                    val isLoadingGeminiModels by coordinator.isLoadingGeminiModels.collectAsStateWithLifecycle()
                                    val geminiModelsError by coordinator.geminiModelsError.collectAsStateWithLifecycle()
                                    val isSearchingOnline by coordinator.isSearchingOnlineModels.collectAsStateWithLifecycle()
                                    val chatSessions by coordinator.chatSessions.collectAsStateWithLifecycle()
                                    val activeSessionId by coordinator.activeSessionId.collectAsStateWithLifecycle()

                                    GeminiAssistantScreen(
                                        messages = aiMessages,
                                        isBusy = aiBusy,
                                        hasApiKey = familyConfig.hasGeminiKey,
                                        canUndoLastBatch = canUndoAi,
                                        onSendMessage = { coordinator.sendAiPrompt(it) },
                                        onConfirmActions = { id, ids -> coordinator.confirmAndExecuteAiActions(id, ids) },
                                        onUndoLastBatch = coordinator::undoLastAiBatch,
                                        onOpenApiKeySettings = {
                                            requirePinThen(if (isFaNow) "تنظیمات کلید API جمینای" else "Gemini API key settings") {
                                                openSettingsToAiKey = true
                                                openSettingsToPerformance = false
                                                secondaryRoute = SecondaryRoute.SETTINGS
                                            }
                                        },
                                        onBack = { secondaryRoute = SecondaryRoute.NONE },
                                        activeModel = familyConfig.geminiModel,
                                        availableModels = availableGeminiModels,
                                        isLoadingModels = isLoadingGeminiModels,
                                        modelsError = geminiModelsError,
                                        isSearchingOnline = isSearchingOnline,
                                        chatSessions = chatSessions,
                                        activeSessionId = activeSessionId,
                                        onSelectModel = { picked ->
                                            coordinator.saveGeminiApiKey(familyConfig.geminiApiKey, picked)
                                        },
                                        onRefreshModels = { coordinator.fetchGeminiModels(familyConfig.geminiApiKey) },
                                        onSearchOnlineModels = { coordinator.searchRecommendedModelsOnline(familyConfig.geminiApiKey) },
                                        onSendMultimodal = { text, uri, b64 ->
                                            coordinator.sendAiPrompt(text, attachmentUri = uri, imageBase64 = b64)
                                        },
                                        onConfirmActionsWithOverrides = { id, ids, overrides ->
                                            coordinator.confirmAndExecuteAiActions(id, ids, overrides)
                                        },
                                        onRegenerateMessage = coordinator::regenerateAiResponse,
                                        onNewChat = coordinator::startNewChat,
                                        onSelectSession = coordinator::selectChatSession,
                                        onDeleteSession = coordinator::deleteChatSession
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
                                    val isSearchingOnlineModels by coordinator.isSearchingOnlineModels.collectAsStateWithLifecycle()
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
                                        resolvedPerformanceState = resolvedPerfState,
                                        onSelectPerformanceMode = { viewModel.setPerformanceMode(it, manualOverride = true) },
                                        onClearPerfManualOverride = viewModel::clearPerfManualOverride,
                                        onSetPerfAutoConsent = viewModel::setPerfAutoConsent,
                                        onSetPerfBatteryRules = viewModel::setPerfBatteryRules,
                                        onSetPerfSchedule = viewModel::setPerfSchedule,
                                        onResetPerformanceModes = viewModel::resetPerformanceModesToDefault,
                                        onSetReduceMotion = viewModel::setReduceMotion,
                                        onSetHapticsEnabled = viewModel::setHapticsEnabled,
                                        onSetHapticIntensity = viewModel::setHapticIntensity,
                                        onSetHapticsInteractive = viewModel::setHapticsInteractive,
                                        onSetHapticsOutcome = viewModel::setHapticsOutcome,
                                        onSetHapticsSharedTime = viewModel::setHapticsSharedTime,
                                        onSetHapticsSync = viewModel::setHapticsSync,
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
                                        onSetTamperGuardEnabled = { enabled ->
                                            if (!enabled) {
                                                requirePinThen(if (isFaNow) "خاموش کردن محافظ تنظیمات" else "Disable Tamper Guard") {
                                                    requireStrictDelayThen("tamper_guard", if (isFaNow) "محافظ تنظیمات و ساعت" else "Tamper Guard") {
                                                        viewModel.setTamperGuardEnabled(false)
                                                    }
                                                }
                                            } else {
                                                viewModel.setTamperGuardEnabled(true)
                                            }
                                        },
                                        onOpenAppSettings = viewModel::openAppDetailsSettings,
                                        onForceSync = { viewModel.forceSyncNow(silent = false) },
                                        onRefreshReservations = viewModel::refreshOfflineReservations,
                                        onDeleteReports = {
                                            requirePinThen(if (isFaNow) "حذف گزارش‌ها" else "Delete reports") {
                                                viewModel.deleteReports()
                                            }
                                        },
                                        onDeleteAccountData = {
                                            requirePinThen(if (isFaNow) "حذف اطلاعات حساب" else "Delete account data") {
                                                viewModel.deleteAllAccountData {
                                                    if (isSignedIn) signOutUser(credentialManager, scope)
                                                    else onRequestSignIn()
                                                }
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
                                        onSaveGeminiKey = { key, model ->
                                            requirePinThen(if (isFaNow) "ویرایش کلید جمینای" else "Edit Gemini API key") {
                                                coordinator.saveGeminiApiKey(key, model)
                                            }
                                        },
                                        onTestGeminiKey = coordinator::testGeminiApiKey,
                                        onClearGeminiKey = {
                                            requirePinThen(if (isFaNow) "پاک کردن کلیدهای جمینای" else "Clear Gemini API keys") {
                                                coordinator.clearGeminiApiKey()
                                            }
                                        },
                                        onOpenGeminiAssistant = { secondaryRoute = SecondaryRoute.AI_ASSISTANT },
                                        availableGeminiModels = availableGeminiModels,
                                        isLoadingGeminiModels = isLoadingGeminiModels,
                                        geminiModelsError = geminiModelsError,
                                        onFetchGeminiModels = coordinator::fetchGeminiModels,
                                        isSearchingOnlineModels = isSearchingOnlineModels,
                                        onSearchOnlineGeminiModels = coordinator::searchRecommendedModelsOnline,
                                        geminiApiKeys = familyConfig.geminiApiKeys,
                                        activeGeminiKeyIndex = familyConfig.activeGeminiKeyIndex,
                                        onAddGeminiKey = { key, label ->
                                            requirePinThen(if (isFaNow) "افزودن کلید جمینای" else "Add Gemini API key") {
                                                coordinator.addGeminiApiKey(key, label)
                                            }
                                        },
                                        onRemoveGeminiKey = { keyId ->
                                            requirePinThen(if (isFaNow) "حذف کلید جمینای" else "Remove Gemini API key") {
                                                coordinator.removeGeminiApiKey(keyId)
                                            }
                                        },
                                        onActivateGeminiKey = coordinator::activateGeminiKey,
                                        hardwareSpecs = hardwareSpecs,
                                        onSetMotionTierPreference = viewModel::setMotionTierPreference,
                                        dataManagementSlot = {
                                            com.example.ui.components.EncryptedBackupCard(
                                                isFa = isFaNow,
                                                statusMessage = backupStatus,
                                                onExportBackup = { mode, password, sections ->
                                                    pendingExportSpec = Triple(mode, password, sections)
                                                    val fname = "sync_backup_${java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.US).format(java.util.Date())}.syncbak"
                                                    exportBackupLauncher.launch(fname)
                                                },
                                                onImportBackup = {
                                                    importBackupLauncher.launch(arrayOf("*/*"))
                                                },
                                                pendingRestoreDiff = pendingRestoreDiff,
                                                onConfirmRestore = { mode ->
                                                    governance.confirmRestore(
                                                        mode = mode,
                                                        actorDeviceId = prefs.deviceId.ifBlank { "local" },
                                                        actorDeviceName = android.os.Build.MODEL ?: "Android",
                                                        actorRole = prefs.deviceRole,
                                                        isFa = isFaNow,
                                                        onRestored = { viewModel.forceSyncNow(silent = true) }
                                                    )
                                                },
                                                onDismissRestore = governance::dismissRestorePreview
                                            )
                                        },
                                        externalTimeSlot = {
                                            val extCurrentDeviceId by viewModel.currentDeviceId.collectAsStateWithLifecycle()
                                            val extDevicesState by viewModel.devicesState.collectAsStateWithLifecycle()
                                            com.example.ui.components.ExternalTimeSettingsSection(
                                                coordinator = viewModel.externalTimeCoordinator,
                                                prefs = prefs,
                                                connectedDevices = (extDevicesState as? UiState.Success)?.data.orEmpty(),
                                                currentDeviceId = extCurrentDeviceId
                                            )
                                        },
                                        onRequestRoleSwitch = {
                                            if (familyConfig.deviceMode == DeviceMode.CHILD && familyConfig.hasParentPin) {
                                                pinGateError = null
                                                showPinGateForRole = true
                                            } else {
                                                requirePinThen(if (isFaNow) "تغییر نقش دستگاه" else "Switch device role") {
                                                    showRoleChooser = true
                                                }
                                            }
                                        },
                                        onRequestChangePin = {
                                            if (familyConfig.hasParentPin) {
                                                requirePinThen(if (isFaNow) "تغییر رمز پین" else "Change PIN") {
                                                    showSetPinDialog = true
                                                }
                                            } else {
                                                showSetPinDialog = true
                                            }
                                        },
                                        hasParentPin = familyConfig.hasParentPin,
                                        appLockEnabled = familyConfig.appLockEnabled,
                                        biometricEnabled = familyConfig.biometricEnabled,
                                        biometricAvailable = biometricAvailable,
                                        strictDelayEnabled = familyConfig.strictDelayEnabled,
                                        isDeviceAdminActive = isDeviceAdminActive,
                                        onSetAppLockEnabled = { enable ->
                                            if (!enable) {
                                                requirePinThen(if (isFaNow) "خاموش کردن قفل پین" else "Disable PIN lock") {
                                                    coordinator.setAppLockEnabled(false)
                                                }
                                            } else {
                                                coordinator.setAppLockEnabled(true)
                                            }
                                        },
                                        onSetBiometricEnabled = { enable ->
                                            if (!enable) {
                                                requirePinThen(if (isFaNow) "خاموش کردن اثر انگشت" else "Disable biometrics") {
                                                    coordinator.setBiometricEnabled(false)
                                                }
                                            } else {
                                                coordinator.setBiometricEnabled(true)
                                            }
                                        },
                                        onSetStrictDelayEnabled = { enable ->
                                            if (!enable) {
                                                requirePinThen(if (isFaNow) "خاموش کردن تأخیر امنیتی" else "Disable cooldown") {
                                                    requireStrictDelayThen("strict_delay_toggle", if (isFaNow) "تأخیر امنیتی ۵ دقیقه‌ای" else "5-minute cooldown") {
                                                        coordinator.setStrictDelayEnabled(false)
                                                    }
                                                }
                                            } else {
                                                coordinator.setStrictDelayEnabled(true)
                                            }
                                        },
                                        onToggleDeviceAdmin = { enable ->
                                            if (enable) {
                                                runCatching {
                                                    deviceAdminLauncher.launch(
                                                        FocusDeviceAdminReceiver.createActivationIntent(context, isFaNow)
                                                    )
                                                }
                                            } else {
                                                requirePinThen(if (isFaNow) "غیرفعال کردن محافظ حذف" else "Disable uninstall guard") {
                                                    requireStrictDelayThen("device_admin", if (isFaNow) "محافظ حذف برنامه" else "Device Admin") {
                                                        FocusDeviceAdminReceiver.deactivate(context)
                                                        isDeviceAdminActive = FocusDeviceAdminReceiver.isActive(context)
                                                    }
                                                }
                                            }
                                        },
                                        openAiKeyInitially = openSettingsToAiKey,
                                        openPerformanceInitially = openSettingsToPerformance,
                                        openPermissionsInitially = openSettingsToPermissions,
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
                                            openSettingsToPerformance = false
                                            openSettingsToPermissions = false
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
                            pagerNavJob?.cancel()
                            activeScrubJob?.cancel()
                            val pageIdx = kotlin.math.round(f).toInt().coerceIn(0, 3)
                            val offsetFrac = (f - pageIdx).coerceIn(-0.5f, 0.5f)
                            activeScrubJob = scope.launch {
                                try {
                                    pagerState.scrollToPage(pageIdx, offsetFrac)
                                } catch (_: Throwable) { }
                            }
                        },
                        onScrubEnd = { target ->
                            navigateToPage(target)
                        },
                        onScrubCancel = {
                            // Always settle cleanly back to the current page with offset 0f
                            navigateToPage(pagerState.currentPage)
                        },
                        onSelectPage = { page ->
                            navigateToPage(page)
                        },
                        onReselectPage = handleReselectPage,
                        reduceMotion = effectiveReduceMotion,
                        blurEnabled = shellGlassMode == com.example.ui.theme.GlassRenderingMode.ADAPTIVE_TINT,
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

    GoalCelebrationOverlay(
        event = celebrationEvent,
        isFa = prefs.language == AppLanguage.FA,
        onDismiss = viewModel::dismissCelebration
    )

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
                isAppUnlocked = true
                showSetPinDialog = false
            },
            onDismiss = { showSetPinDialog = false }
        )
    }

    // 5-Minute Strict Rule Cooldown Dialog
    val activeStrictAction = pendingStrictAction
    val activeStrictKey = pendingStrictKey
    if (activeStrictAction != null && activeStrictKey != null) {
        StrictDelayGuardDialog(
            isFa = isFa,
            actionLabel = pendingStrictLabel,
            unlockAtElapsedMs = pendingStrictTargetElapsedMs,
            totalDurationMs = FamilyAndAiCoordinator.STRICT_UNLOCK_DELAY_MS,
            onCancel = {
                coordinator.cancelStrictUnlock(activeStrictKey)
                pendingStrictAction = null
                pendingStrictKey = null
            },
            onConfirm = {
                coordinator.cancelStrictUnlock(activeStrictKey)
                val run = activeStrictAction
                pendingStrictAction = null
                pendingStrictKey = null
                run()
            }
        )
    }

    // Full-screen App-wide PIN & Biometric Lock (cold start, resume after exit, or sensitive action gate)
    val shouldLockWholeApp = familyConfig.isAppLockEffective && !isAppUnlocked
    val activePendingPin = pendingPinAction
    if (shouldLockWholeApp) {
        AppLockScreen(
            isFa = isFa,
            title = if (isFa) "Focus قفل است" else "Focus is Locked",
            subtitle = if (isFa) "برای ورود پین ۴ تا ۶ رقمی یا اثر انگشت را وارد کنید" else "Enter your 4–6 digit PIN or use biometrics",
            lockoutUntilElapsedMs = familyConfig.pinLockoutUntilElapsedMs,
            biometricEnabled = familyConfig.biometricEnabled,
            autoPromptBiometric = true,
            allowCancel = false,
            onVerifyPin = { entered -> coordinator.verifyParentPinAndTrackAttempt(entered) },
            onUnlocked = {
                isAppUnlocked = true
                lastBackgroundElapsedMs = 0L
            }
        )
    } else if (activePendingPin != null) {
        AppLockScreen(
            isFa = isFa,
            title = pendingPinTitle.ifBlank { if (isFa) "تأیید امنیتی" else "Security Verification" },
            subtitle = if (isFa) "برای انجام این عملیات حساس پین را وارد کنید" else "Verify your PIN to continue",
            lockoutUntilElapsedMs = familyConfig.pinLockoutUntilElapsedMs,
            biometricEnabled = familyConfig.biometricEnabled,
            autoPromptBiometric = true,
            allowCancel = true,
            onVerifyPin = { entered -> coordinator.verifyParentPinAndTrackAttempt(entered) },
            onUnlocked = {
                val run = activePendingPin
                pendingPinAction = null
                pendingPinTitle = ""
                run()
            },
            onCancel = {
                pendingPinAction = null
                pendingPinTitle = ""
            }
        )
    }

    // Extra Time Requests & Shared-Time Ledger Sheet
    if (showTimeGovSheet) {
        val sheetPoliciesState by viewModel.policiesState.collectAsStateWithLifecycle()
        val sheetQuotasState by viewModel.quotasState.collectAsStateWithLifecycle()
        val sheetPolicies = (sheetPoliciesState as? UiState.Success)?.data.orEmpty()
        val sheetQuotas = (sheetQuotasState as? UiState.Success)?.data.orEmpty()
        val currentBalance = (sheetPolicies.filter { it.enabled && it.dailyLimitMinutes > 0L }.sumOf { it.dailyLimitMinutes }
            .takeIf { it > 0L } ?: prefs.dailyScreenTimeGoalMinutes.coerceAtLeast(60L)) - sheetQuotas.sumOf { it.consumedMinutes }
        com.example.ui.components.TimeRequestsAndLedgerSheet(
            requests = govRequests,
            ledgerEvents = govLedger,
            isManager = com.example.data.model.CrossDeviceEngine.isManagerRole(prefs.deviceRole),
            currentUserUid = viewModel.currentUserId,
            isFa = isFa,
            isBusy = govBusy,
            statusMessage = govStatus,
            onSubmitRequest = { mins, reason ->
                governance.submitTimeRequest(
                    householdId = activeHouseholdForGov?.id.orEmpty(),
                    deviceId = prefs.deviceId.ifBlank { "local" },
                    deviceName = android.os.Build.MODEL ?: "Android",
                    minutes = mins,
                    reason = reason,
                    isFa = isFa
                )
            },
            onApproveRequest = { req, note ->
                governance.decideTimeRequest(
                    householdId = activeHouseholdForGov?.id.orEmpty(),
                    request = req,
                    approve = true,
                    actorRole = prefs.deviceRole,
                    actorDeviceId = prefs.deviceId.ifBlank { "local" },
                    actorDeviceName = android.os.Build.MODEL ?: "Android",
                    currentBalanceMinutes = currentBalance.coerceAtLeast(0L),
                    note = note,
                    isFa = isFa
                )
            },
            onRejectRequest = { req, note ->
                governance.decideTimeRequest(
                    householdId = activeHouseholdForGov?.id.orEmpty(),
                    request = req,
                    approve = false,
                    actorRole = prefs.deviceRole,
                    actorDeviceId = prefs.deviceId.ifBlank { "local" },
                    actorDeviceName = android.os.Build.MODEL ?: "Android",
                    currentBalanceMinutes = currentBalance.coerceAtLeast(0L),
                    note = note,
                    isFa = isFa
                )
            },
            onCancelRequest = { req ->
                governance.cancelTimeRequest(
                    householdId = activeHouseholdForGov?.id.orEmpty(),
                    request = req,
                    actorRole = prefs.deviceRole,
                    isFa = isFa
                )
            },
            onLoadMoreLedger = governance::loadMoreLedger,
            onDismiss = { showTimeGovSheet = false },
            onPostCorrection = { original, delta, reason ->
                governance.postLedgerCorrection(
                    originalEvent = original,
                    actorUid = viewModel.currentUserId,
                    actorRole = prefs.deviceRole,
                    actorDeviceId = prefs.deviceId.ifBlank { "local" },
                    actorDeviceName = android.os.Build.MODEL ?: "Android",
                    currentBalanceMinutes = currentBalance.coerceAtLeast(0L),
                    deltaMinutes = delta,
                    reason = reason,
                    isFa = isFa
                )
            }
        )
    }

    // Reusable Rule Profiles Sheet (presets + custom CRUD + Merge/Replace Diff Preview)
    if (showRuleProfilesSheet) {
        val sheetPoliciesState by viewModel.policiesState.collectAsStateWithLifecycle()
        val sheetQuotasState by viewModel.quotasState.collectAsStateWithLifecycle()
        val sheetPolicies = (sheetPoliciesState as? UiState.Success)?.data.orEmpty()
        val sheetQuotas = (sheetQuotasState as? UiState.Success)?.data.orEmpty()
        val currentBalance = (sheetPolicies.filter { it.enabled && it.dailyLimitMinutes > 0L }.sumOf { it.dailyLimitMinutes }
            .takeIf { it > 0L } ?: prefs.dailyScreenTimeGoalMinutes.coerceAtLeast(60L)) - sheetQuotas.sumOf { it.consumedMinutes }
        com.example.ui.components.RuleProfilesSheet(
            currentPolicies = sheetPolicies,
            customProfiles = govProfiles,
            householdId = activeHouseholdForGov?.id.orEmpty(),
            isFa = isFa,
            onSaveCustomProfile = { profile -> governance.saveCustomProfile(profile, isFa) },
            onDeleteCustomProfile = { profile -> governance.deleteCustomProfile(profile, isFa) },
            onApplyProfile = { profile, mode ->
                governance.applyProfile(
                    currentPolicies = sheetPolicies,
                    profile = profile,
                    mode = mode,
                    actorDeviceId = prefs.deviceId.ifBlank { "local" },
                    actorDeviceName = android.os.Build.MODEL ?: "Android",
                    actorRole = prefs.deviceRole,
                    currentBalanceMinutes = currentBalance.coerceAtLeast(0L),
                    isFa = isFa,
                    onApplied = { viewModel.forceSyncNow(silent = true) }
                )
            },
            onDismiss = { showRuleProfilesSheet = false },
            onRenameCustomProfile = { profile, newName, newDesc ->
                governance.renameCustomProfile(profile, newName, newDesc, isFa)
            }
        )
    }

    // Encrypted backup password prompt on SAF import
    if (showImportPasswordDialog && pendingImportUri != null) {
        var importPw by remember { mutableStateOf("") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                showImportPasswordDialog = false
                pendingImportUri = null
            },
            title = { Text(if (isFa) "رمزگشایی نسخه پشتیبان" else "Unlock Backup File") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = importPw,
                    onValueChange = { importPw = it },
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    label = { Text(if (isFa) "رمز عبور فایل (برای فایل محلی خالی بگذارید)" else "Password (blank for local Keystore)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        val uri = pendingImportUri
                        val pw = importPw.takeIf { it.isNotEmpty() }?.toCharArray()
                        showImportPasswordDialog = false
                        pendingImportUri = null
                        if (uri != null) {
                            val currentPolicies = (viewModel.policiesState.value as? UiState.Success)?.data.orEmpty()
                            governance.previewEncryptedBackupFromUri(uri, pw, currentPolicies, isFa)
                        }
                    }
                ) { Text(if (isFa) "بررسی فایل" else "Verify File") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        showImportPasswordDialog = false
                        pendingImportUri = null
                    }
                ) { Text(if (isFa) "انصراف" else "Cancel") }
            }
        )
    }
}

/**
 * Leaf side-effect observer isolating high-frequency Firestore/quota/sync StateFlows
 * so updates never trigger recomposition of the root Scaffold, pager, or nav capsule.
 */
@Composable
private fun GovernanceBackgroundObservers(
    viewModel: FocusSyncViewModel,
    governance: com.example.viewmodel.GovernanceCoordinator,
    dailyScreenTimeGoalMinutes: Long,
    isFa: Boolean
) {
    val context = LocalContext.current
    val policiesState by viewModel.policiesState.collectAsStateWithLifecycle()
    val quotasState by viewModel.quotasState.collectAsStateWithLifecycle()
    val focusState by viewModel.focusSessionsState.collectAsStateWithLifecycle()
    val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()
    val lastSyncMs by viewModel.lastSyncEpochMs.collectAsStateWithLifecycle()

    val policies = (policiesState as? UiState.Success)?.data.orEmpty()
    val quotas = (quotasState as? UiState.Success)?.data.orEmpty()
    val focusSessions = (focusState as? UiState.Success)?.data.orEmpty()
    val devices = (devicesState as? UiState.Success)?.data.orEmpty()

    val remainingSharedMinutes = remember(policies, quotas, dailyScreenTimeGoalMinutes) {
        val totalCap = policies.filter { it.enabled && it.dailyLimitMinutes > 0L }
            .sumOf { it.dailyLimitMinutes }
            .takeIf { it > 0L } ?: dailyScreenTimeGoalMinutes.coerceAtLeast(60L)
        val used = quotas.sumOf { it.consumedMinutes }
        (totalCap - used).coerceAtLeast(0L)
    }

    var prevRemainingShared by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(remainingSharedMinutes) {
        val prev = prevRemainingShared
        prevRemainingShared = remainingSharedMinutes
        val crossed = com.example.domain.TimeGovernanceEngine.resolveCrossedThreshold(prev, remainingSharedMinutes)
        if (crossed != null) {
            val todayKey = com.example.data.model.ExtensionQuotaManager.currentDateKey(System.currentTimeMillis())
            com.example.ui.haptics.HapticFeedbackManager.getInstance(context).trigger(
                com.example.ui.haptics.HapticEvent.THRESHOLD_WARNING,
                deduplicationKey = com.example.domain.TimeGovernanceEngine.buildThresholdAlertKey(crossed, todayKey)
            )
        }
    }

    var prevLinkedDeviceCount by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(devices.size) {
        val prev = prevLinkedDeviceCount
        prevLinkedDeviceCount = devices.size
        if (prev != null && prev != devices.size) {
            com.example.ui.haptics.HapticFeedbackManager.getInstance(context).trigger(
                com.example.ui.haptics.HapticEvent.SYNC_EVENT,
                deduplicationKey = "linked_devices_${devices.size}"
            )
        }
    }

    LaunchedEffect(quotas, policies, focusSessions, devices.size, lastSyncMs, isFa, dailyScreenTimeGoalMinutes) {
        val totalCap = policies.filter { it.enabled && it.dailyLimitMinutes > 0L }
            .sumOf { it.dailyLimitMinutes }
            .takeIf { it > 0L } ?: dailyScreenTimeGoalMinutes.coerceAtLeast(60L)
        val used = quotas.sumOf { it.consumedMinutes }
        val activeF = focusSessions.firstOrNull {
            it.status == com.example.data.model.FocusSessionStatus.ACTIVE.name ||
                it.status == com.example.data.model.FocusSessionStatus.PAUSED.name
        }
        governance.updateWidgetSnapshot(
            remainingSharedMinutes = (totalCap - used).coerceAtLeast(0L),
            dailyGoalMinutes = totalCap,
            isFocusActive = activeF?.status == com.example.data.model.FocusSessionStatus.ACTIVE.name,
            isPaused = activeF?.status == com.example.data.model.FocusSessionStatus.PAUSED.name,
            activeDeviceCount = devices.size.coerceAtLeast(1),
            lastSyncEpochMs = lastSyncMs,
            isFa = isFa
        )
    }
}
