package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.DeviceMode
import com.example.ui.components.FocusSecondaryTopBar
import com.example.ui.haptics.HapticEvent
import com.example.ui.haptics.rememberHapticDispatcher
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalGlassTokens

private enum class DevicesHubTab {
    GOOGLE_CLOUD,
    LOCAL_FAMILY
}

/**
 * Mode-aware multi-device hub:
 * - Defaults to Google Account Cloud management (Firestore) when deviceMode == PERSONAL.
 * - Defaults to Local Family Wi-Fi/QR Space when deviceMode == PARENT or CHILD.
 * - Lets users switch between both workspaces anytime via a clean top segmented switcher.
 */
@Composable
fun DevicesHubScreen(
    deviceMode: DeviceMode,
    isSignedIn: Boolean,
    userEmail: String,
    onRequestSignIn: () -> Unit,
    onBack: () -> Unit,
    cloudContent: @Composable () -> Unit,
    localFamilyContent: @Composable () -> Unit,
    diagnosticsSlot: (@Composable () -> Unit)? = null,
    performanceBannerSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val dispatchHaptic = rememberHapticDispatcher()
    val initialTab = remember(deviceMode) {
        if (deviceMode == DeviceMode.PERSONAL) DevicesHubTab.GOOGLE_CLOUD else DevicesHubTab.LOCAL_FAMILY
    }
    var activeTab by remember(deviceMode) { mutableStateOf(initialTab) }

    Column(modifier = modifier.fillMaxSize()) {
        FocusSecondaryTopBar(
            title = if (isFa) "مدیریت چند دستگاه" else "Multi-device Hub",
            onBack = onBack
        )

        // Clean mode-aware segmented switcher
        Surface(
            shape = CircleShape,
            color = tokens.tileSurface,
            border = BorderStroke(1.dp, tokens.glassBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .widthIn(max = 520.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HubTabPill(
                    label = if (isFa) "حساب گوگل (جیمیل)" else "Google Account",
                    icon = Icons.Rounded.CloudDone,
                    selected = activeTab == DevicesHubTab.GOOGLE_CLOUD,
                    onClick = {
                        if (activeTab != DevicesHubTab.GOOGLE_CLOUD) dispatchHaptic(HapticEvent.SELECTION, null)
                        activeTab = DevicesHubTab.GOOGLE_CLOUD
                    },
                    tag = "devices_tab_cloud",
                    modifier = Modifier.weight(1f)
                )
                HubTabPill(
                    label = if (deviceMode == DeviceMode.PERSONAL) {
                        if (isFa) "وای‌فای مستقیم" else "Direct Wi-Fi"
                    } else {
                        if (isFa) "خانواده محلی" else "Local Family"
                    },
                    icon = Icons.Rounded.FamilyRestroom,
                    selected = activeTab == DevicesHubTab.LOCAL_FAMILY,
                    onClick = {
                        if (activeTab != DevicesHubTab.LOCAL_FAMILY) dispatchHaptic(HapticEvent.SELECTION, null)
                        activeTab = DevicesHubTab.LOCAL_FAMILY
                    },
                    tag = "devices_tab_local_family",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        performanceBannerSlot?.invoke()
        diagnosticsSlot?.invoke()

        AnimatedContent(
            targetState = activeTab,
            transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(100)) },
            modifier = Modifier.weight(1f),
            label = "devices_hub_tab_transition"
        ) { tab ->
            when (tab) {
                DevicesHubTab.GOOGLE_CLOUD -> {
                    if (!isSignedIn) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp, vertical = 24.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Surface(
                                shape = RoundedCornerShape(FocusRadius.xl),
                                color = tokens.glassSurface,
                                border = BorderStroke(1.dp, tokens.glassBorder),
                                modifier = Modifier
                                    .widthIn(max = 460.dp)
                                    .fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .background(tokens.primarySoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Sync,
                                            contentDescription = null,
                                            tint = tokens.primary,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                    Text(
                                        text = if (isFa) "مدیریت همزمان با جیمیل" else "Sync all devices via Google",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.textPrimary,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = if (isFa) {
                                            "با ورود به یک حساب گوگل روی گوشی‌های خودتان، تمام محدودیت‌ها (مثلاً روزی ۲ ساعت یوتیوب)، سهمیه‌های مشترک، جلسات تمرکز و قفل از راه دور به‌صورت همزمان روی همه دستگاه‌ها اعمال می‌شوند."
                                        } else {
                                            "Sign into the same Google account across your phones to sync app limits (e.g., 2h/day YouTube shared), quotas, focus sessions, and remote lock simultaneously."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.textSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Button(
                                        onClick = {
                                            dispatchHaptic(HapticEvent.MEDIUM_IMPACT, null)
                                            onRequestSignIn()
                                        },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primary),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("devices_cloud_sign_in_button")
                                    ) {
                                        Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = if (isFa) "ورود با حساب گوگل (جیمیل)" else "Sign in with Google",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Surface(
                                shape = RoundedCornerShape(FocusRadius.md),
                                color = tokens.online.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, tokens.online.copy(alpha = 0.30f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudDone,
                                        contentDescription = null,
                                        tint = tokens.online,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (isFa) {
                                            "همگام با $userEmail • قوانین روی همه دستگاه‌ها همزمان اعمال می‌شوند"
                                        } else {
                                            "Synced to $userEmail • Limits apply across all linked devices"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.online,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                cloudContent()
                            }
                        }
                    }
                }

                DevicesHubTab.LOCAL_FAMILY -> {
                    localFamilyContent()
                }
            }
        }
    }
}

@Composable
private fun HubTabPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    Surface(
        shape = CircleShape,
        color = if (selected) tokens.primary else androidx.compose.ui.graphics.Color.Transparent,
        modifier = modifier
            .height(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textSecondary,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
