package com.example.enforcement

import android.content.Intent
import android.os.Bundle
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreTime
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppPreferences
import com.example.data.local.ExtensionQuotaStore
import com.example.data.local.FocusSyncDatabase
import com.example.data.local.LocalPreferencesStore
import com.example.data.local.PendingOverrideEntity
import com.example.data.model.AppLanguage
import com.example.data.model.BlockReason
import com.example.data.model.ExtensionQuotaManager
import com.example.data.model.ExtensionQuotaState
import com.example.data.model.ExtensionTier
import com.example.data.model.GrantExtensionResult
import com.example.ui.components.FocusSurfaceBackground
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.FocusSyncTheme
import com.example.ui.theme.LocalGlassTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Real full-screen system block shield launched by [AppBlockingService] over any blocked app.
 * Provides a prominent "Go Home" button and a one-time extension selector (5m, 10m, 30m, 1h,
 * Unlimited for today) enforced by weekly quotas.
 */
class BlockShieldActivity : ComponentActivity() {

    private val pkgState = mutableStateOf("")
    private val labelState = mutableStateOf("")
    private val reasonState = mutableStateOf(BlockReason.DAILY_LIMIT)
    private val cooldownSecState = mutableLongStateOf(0L)
    private val focusEndMsState = mutableLongStateOf(0L)
    private val usedMinState = mutableLongStateOf(0L)
    private val limitMinState = mutableLongStateOf(0L)
    private val strictLockedState = mutableStateOf(false)
    private val openExtensionsState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.BLACK),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.BLACK)
        )
        readExtras(intent)

        val prefsStore = LocalPreferencesStore(applicationContext)
        val quotaStore = ExtensionQuotaStore(applicationContext)
        val db = FocusSyncDatabase.getInstance(applicationContext)

        setContent {
            val prefs by prefsStore.preferencesFlow.collectAsStateWithLifecycle(initialValue = AppPreferences())
            val quotaState by quotaStore.stateFlow.collectAsStateWithLifecycle(initialValue = ExtensionQuotaState())
            val scope = rememberCoroutineScope()
            var errorMsg by remember { mutableStateOf<String?>(null) }

            BackHandler { goHome() }

            FocusSyncTheme(
                themeMode = prefs.themeMode,
                language = prefs.language,
                reduceMotion = prefs.reduceMotion,
                blurEnabled = prefs.blurEnabled
            ) {
                BlockShieldScreenContent(
                    packageId = pkgState.value,
                    appLabel = labelState.value,
                    reason = reasonState.value,
                    cooldownRemainingSeconds = cooldownSecState.longValue,
                    focusEndEpochMs = focusEndMsState.longValue,
                    usedMinutesToday = usedMinState.longValue,
                    limitMinutesToday = limitMinState.longValue,
                    isStrictLocked = strictLockedState.value,
                    initialOpenExtensions = openExtensionsState.value,
                    quotaState = quotaState,
                    isFa = prefs.language == AppLanguage.FA,
                    errorMessage = errorMsg,
                    onGoHome = { goHome() },
                    onGrantExtension = { tier, reasonText ->
                        scope.launch {
                            val result = quotaStore.tryGrantExtension(
                                packageId = pkgState.value,
                                tier = tier,
                                reason = reasonText
                            )
                            when (result) {
                                is GrantExtensionResult.Success -> {
                                    db.overrideDao().insert(
                                        PendingOverrideEntity(
                                            packageId = pkgState.value,
                                            durationMinutes = if (tier.isUnlimitedForDay) 1440L else tier.durationMinutes,
                                            reason = reasonText.ifBlank { tier.labelEn },
                                            deviceId = prefs.deviceId.ifBlank { "local" },
                                            createdAtEpochMs = System.currentTimeMillis()
                                        )
                                    )
                                    EnforcementScheduler.scheduleExtensionExpiry(
                                        applicationContext,
                                        pkgState.value,
                                        result.extension.expiresAtEpochMs
                                    )
                                    OverlayShieldController.dismiss()
                                    AppBlockingService.refreshIfRunning(applicationContext)
                                    finish()
                                }
                                GrantExtensionResult.AlreadyUsedToday -> {
                                    errorMsg = if (prefs.language == AppLanguage.FA) {
                                        "سهمیه تمدید یک‌باره امروز برای این برنامه استفاده شده است."
                                    } else {
                                        "Today's one-time extension was already used for this app."
                                    }
                                }
                                GrantExtensionResult.WeeklyQuotaExhausted -> {
                                    errorMsg = if (prefs.language == AppLanguage.FA) {
                                        "سهمیه هفتگی این سطح تمدید به پایان رسیده است."
                                    } else {
                                        "Weekly quota for this extension tier is exhausted."
                                    }
                                }
                            }
                        }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExtras(intent)
    }

    private fun readExtras(intent: Intent?) {
        if (intent == null) return
        pkgState.value = intent.getStringExtra(EXTRA_PACKAGE_ID).orEmpty()
        labelState.value = intent.getStringExtra(EXTRA_APP_LABEL).orEmpty()
            .ifBlank { pkgState.value.substringAfterLast('.') }
        val rawReason = intent.getStringExtra(EXTRA_BLOCK_REASON)
        reasonState.value = BlockReason.entries.firstOrNull { it.name == rawReason } ?: BlockReason.DAILY_LIMIT
        cooldownSecState.longValue = intent.getLongExtra(EXTRA_COOLDOWN_SECONDS, 0L)
        focusEndMsState.longValue = intent.getLongExtra(EXTRA_FOCUS_END_MS, 0L)
        usedMinState.longValue = intent.getLongExtra(EXTRA_USED_MINUTES, 0L)
        limitMinState.longValue = intent.getLongExtra(EXTRA_LIMIT_MINUTES, 0L)
        strictLockedState.value = intent.getBooleanExtra(EXTRA_STRICT_LOCKED, false)
        openExtensionsState.value = intent.getBooleanExtra(EXTRA_OPEN_EXTENSIONS, false)
    }

    private fun goHome() {
        OverlayShieldController.dismiss()
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { startActivity(home) }
        finish()
    }

    companion object {
        const val EXTRA_PACKAGE_ID = "extra_package_id"
        const val EXTRA_APP_LABEL = "extra_app_label"
        const val EXTRA_BLOCK_REASON = "extra_block_reason"
        const val EXTRA_COOLDOWN_SECONDS = "extra_cooldown_seconds"
        const val EXTRA_FOCUS_END_MS = "extra_focus_end_ms"
        const val EXTRA_USED_MINUTES = "extra_used_minutes"
        const val EXTRA_LIMIT_MINUTES = "extra_limit_minutes"
        const val EXTRA_STRICT_LOCKED = "extra_strict_locked"
        const val EXTRA_OPEN_EXTENSIONS = "extra_open_extensions"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlockShieldScreenContent(
    packageId: String,
    appLabel: String,
    reason: BlockReason,
    cooldownRemainingSeconds: Long,
    focusEndEpochMs: Long,
    usedMinutesToday: Long,
    limitMinutesToday: Long,
    quotaState: ExtensionQuotaState,
    isFa: Boolean,
    errorMessage: String?,
    onGoHome: () -> Unit,
    onGrantExtension: (ExtensionTier, String) -> Unit,
    isStrictLocked: Boolean = false,
    initialOpenExtensions: Boolean = false
) {
    val tokens = LocalGlassTokens.current
    val nowMs = System.currentTimeMillis()
    val weekKey = ExtensionQuotaManager.currentWeekKey(nowMs)
    val dateKey = ExtensionQuotaManager.currentDateKey(nowMs)
    val alreadyExtendedToday = quotaState.hasUsedToday(packageId, dateKey)

    var showExtensionPanel by remember(initialOpenExtensions) { mutableStateOf(initialOpenExtensions) }
    var selectedTier by remember { mutableStateOf(ExtensionTier.MIN_5) }
    var reasonInput by remember { mutableStateOf("") }
    var liveCooldown by remember(cooldownRemainingSeconds) { mutableLongStateOf(cooldownRemainingSeconds) }

    LaunchedEffect(cooldownRemainingSeconds, reason) {
        if (reason == BlockReason.COOLDOWN && liveCooldown > 0L) {
            while (liveCooldown > 0L) {
                delay(1000L)
                liveCooldown = (liveCooldown - 1L).coerceAtLeast(0L)
            }
        }
    }

    val icon = when (reason) {
        BlockReason.DEVICE_LOCKED -> Icons.Rounded.Lock
        BlockReason.BEDTIME -> Icons.Rounded.Bedtime
        BlockReason.FOCUS_MODE -> Icons.Rounded.SelfImprovement
        BlockReason.COOLDOWN -> Icons.Rounded.Timer
        BlockReason.SCHEDULE -> Icons.Rounded.Schedule
        else -> Icons.Rounded.Shield
    }

    val accent = when (reason) {
        BlockReason.BEDTIME -> tokens.primary
        BlockReason.FOCUS_MODE -> tokens.online
        BlockReason.COOLDOWN -> tokens.warning
        else -> tokens.danger
    }

    val titleText = when (reason) {
        BlockReason.DEVICE_LOCKED -> if (isFa) "دستگاه قفل شده است" else "Device locked"
        BlockReason.BEDTIME -> if (isFa) "زمان خواب فعال است" else "Bedtime mode active"
        BlockReason.FOCUS_MODE -> if (isFa) "در حال تمرکز عمیق" else "Focus mode active"
        BlockReason.COOLDOWN -> if (isFa) "زمان استراحت اجباری" else "Cooldown active"
        BlockReason.LAUNCH_LIMIT -> if (isFa) "سقف دفعات باز کردن" else "Launch limit reached"
        BlockReason.WEEKLY_LIMIT -> if (isFa) "سقف هفتگی تمام شد" else "Weekly limit reached"
        BlockReason.SCHEDULE -> if (isFa) "خارج از بازه مجاز" else "Outside allowed schedule"
        BlockReason.BLACKLIST -> if (isFa) "برنامه همیشه مسدود" else "Always blocked"
        BlockReason.OFFLINE_QUOTA_EXHAUSTED -> if (isFa) "سهمیه آفلاین تمام شد" else "Offline quota exhausted"
        else -> if (isFa) "زمان مجاز امروز تمام شد" else "Daily limit reached"
    }

    val detailText = when (reason) {
        BlockReason.DEVICE_LOCKED -> if (isFa) "این دستگاه با فرمان از راه دور قفل شده و قابل تمدید نیست." else "Locked via remote command. Cannot be extended locally."
        BlockReason.COOLDOWN -> {
            val m = liveCooldown / 60L
            val s = liveCooldown % 60L
            if (isFa) "برای باز کردن مجدد $appLabel، %02d:%02d صبر کنید.".format(m, s)
            else "Wait %02d:%02d before reopening $appLabel.".format(m, s)
        }
        BlockReason.FOCUS_MODE -> {
            val leftMin = if (focusEndEpochMs > nowMs) ((focusEndEpochMs - nowMs) / 60_000L).coerceAtLeast(1L) else 0L
            if (isFa) {
                if (leftMin > 0L) "$appLabel تا پایان جلسه تمرکز ($leftMin دقیقه باقی‌مانده) مسدود است."
                else "$appLabel در زمان جلسه تمرکز مسدود است."
            } else {
                if (leftMin > 0L) "$appLabel is blocked for $leftMin more min until Focus ends."
                else "$appLabel is blocked during your Focus session."
            }
        }
        BlockReason.BEDTIME -> if (isFa) "برای خواب آرام‌تر، $appLabel در بازه خواب مسدود شده است." else "$appLabel is paused during your Bedtime window."
        BlockReason.LAUNCH_LIMIT -> if (isFa) "تعداد مجاز باز کردن $appLabel در امروز به پایان رسیده است." else "You reached today's launch limit for $appLabel."
        BlockReason.DAILY_LIMIT -> {
            if (limitMinutesToday > 0L) {
                if (isFa) "$usedMinutesToday از $limitMinutesToday دقیقه مجاز امروز مصرف شده است."
                else "Used $usedMinutesToday of $limitMinutesToday min today."
            } else {
                if (isFa) "این برنامه امروز مسدود شده است." else "This app is blocked today."
            }
        }
        else -> if (isFa) "دسترسی به $appLabel طبق قانون فعال شما متوقف شده است." else "Access to $appLabel is paused by your active rule."
    }

    val canOfferExtension = !isStrictLocked && reason != BlockReason.DEVICE_LOCKED
    val amoledBg = Color.Black
    val amoledCard = Color(0xFF0A0A0C)
    val amoledSubtle = Color(0xFF141418)
    val amoledHairline = Color.White.copy(alpha = 0.14f)
    val amoledTextPrimary = Color.White
    val amoledTextSecondary = Color(0xFFA1A1AA)
    val amoledTextMuted = Color(0xFF71717A)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(amoledBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(FocusRadius.hero),
            color = amoledCard,
            border = BorderStroke(1.dp, amoledHairline),
            shadowElevation = 0.dp,
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(amoledSubtle)
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = amoledSubtle,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                        modifier = Modifier.size(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = amoledTextPrimary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                Text(
                    text = titleText,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = amoledTextPrimary,
                    textAlign = TextAlign.Center
                )
                Surface(
                    shape = CircleShape,
                    color = amoledSubtle,
                    border = BorderStroke(1.dp, amoledHairline)
                ) {
                    Text(
                        text = appLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = amoledTextSecondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
                Text(
                    text = detailText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = amoledTextSecondary,
                    textAlign = TextAlign.Center
                )

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(FocusRadius.md),
                        color = Color(0xFF1F1215),
                        border = BorderStroke(1.dp, tokens.danger.copy(alpha = 0.38f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFB4B8),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Button(
                    onClick = onGoHome,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("shield_go_home_button")
                ) {
                    Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isFa) "بازگشت به خانه" else "Go home",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (canOfferExtension) {
                    if (alreadyExtendedToday) {
                        Surface(
                            shape = CircleShape,
                            color = amoledSubtle,
                            border = BorderStroke(1.dp, amoledHairline)
                        ) {
                            Text(
                                text = if (isFa) "تمدید یک‌باره امروز برای این برنامه استفاده شده" else "One-time extension already used today",
                                style = MaterialTheme.typography.labelMedium,
                                color = amoledTextSecondary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    } else if (!showExtensionPanel) {
                        OutlinedButton(
                            onClick = { showExtensionPanel = true },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = amoledTextPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("shield_show_extension_button")
                        ) {
                            Icon(Icons.Rounded.MoreTime, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isFa) "تمدید یک‌باره (سهمیه هفتگی)" else "One-time extension",
                                fontWeight = FontWeight.Medium
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(FocusRadius.lg),
                            color = amoledSubtle,
                            border = BorderStroke(1.dp, amoledHairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = if (isFa) "مدت تمدید را انتخاب کنید (یک بار در روز)" else "Choose extension (once per day)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = amoledTextPrimary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ExtensionTier.entries.forEach { tier ->
                                        val remaining = quotaState.remainingFor(tier, weekKey)
                                        val limit = quotaState.config.limitFor(tier)
                                        val enabled = remaining > 0
                                        val selected = selectedTier == tier
                                        Surface(
                                            shape = CircleShape,
                                            color = when {
                                                selected && enabled -> Color.White
                                                enabled -> amoledCard
                                                else -> Color(0xFF0A0A0C)
                                            },
                                            border = BorderStroke(
                                                1.dp,
                                                if (selected && enabled) Color.White else amoledHairline
                                            ),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable(enabled = enabled) { selectedTier = tier }
                                                .testTag("ext_tier_${tier.name.lowercase()}")
                                        ) {
                                            Text(
                                                text = "${tier.label(isFa)} ($remaining/$limit)",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = when {
                                                    selected && enabled -> Color.Black
                                                    enabled -> amoledTextPrimary
                                                    else -> amoledTextMuted
                                                },
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                            )
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = reasonInput,
                                    onValueChange = { reasonInput = it },
                                    singleLine = true,
                                    label = { Text(if (isFa) "دلیل (اختیاری)" else "Reason (optional)", color = amoledTextSecondary) },
                                    shape = CircleShape,
                                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = amoledTextPrimary,
                                        unfocusedTextColor = amoledTextPrimary,
                                        focusedBorderColor = Color.White,
                                        unfocusedBorderColor = amoledHairline,
                                        cursorColor = Color.White
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                val selectedRemaining = quotaState.remainingFor(selectedTier, weekKey)
                                Button(
                                    onClick = { onGrantExtension(selectedTier, reasonInput) },
                                    enabled = selectedRemaining > 0,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = Color.Black,
                                        disabledContainerColor = Color(0xFF27272A),
                                        disabledContentColor = amoledTextMuted
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("shield_confirm_extension_button")
                                ) {
                                    Text(
                                        text = if (isFa) "تأیید تمدید ${selectedTier.labelFa}" else "Grant ${selectedTier.labelEn}",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
