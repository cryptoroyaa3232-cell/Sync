package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppLanguage
import com.example.ui.theme.FocusBlur
import com.example.ui.theme.FocusElevation
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.GlassTier
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalBlurEnabled
import com.example.ui.theme.LocalGlassTokens
import kotlin.math.roundToInt

data class CapsuleNavItem(
    val pageIndex: Int,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

/**
 * Floating Telegram-style Liquid Glass capsule bottom navigation bar (mobile < 768.dp):
 * - maxWidth 396.dp, padding 5.dp, floating 12.dp above safe navigation inset
 * - Live GPU RenderEffect backdrop blur (28.dp) on API 31+ with translucent fallback
 * - Specular glass border + inset top sheen
 * - Sliding active glass pill synced to HorizontalPager AND supporting direct drag/scrub
 *   under the finger (RTL/LTR aware, safe try/catch pointer handling).
 */
@Composable
fun FloatingNavCapsule(
    items: List<CapsuleNavItem>,
    selectedPage: Int,
    pageFraction: Float,
    onSelectPage: (Int) -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    onScrubPage: ((Float) -> Unit)? = null,
    onScrubCancel: (() -> Unit)? = null,
    blurEnabled: Boolean = LocalBlurEnabled.current
) {
    val tokens = LocalGlassTokens.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val capsuleShape = CircleShape
    val innerPillShape = CircleShape
    val isDark = tokens.isDark
    val count = items.size.coerceAtLeast(1)

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(pageFraction) }

    val targetFraction = if (isDragging) dragFraction else pageFraction
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction.coerceIn(0f, (count - 1).toFloat()),
        animationSpec = if (isDragging || reduceMotion) FocusMotion.fastTween(true) else FocusMotion.capsuleSlide(false),
        label = "capsule_slide_pill"
    )

    val pillFill = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(
                listOf(
                    Color(0xFF34312B).copy(alpha = 0.94f),
                    Color(0xFF2B2823).copy(alpha = 0.90f)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color(0xFFEBEEF2).copy(alpha = 0.96f),
                    Color(0xFFE3E7EC).copy(alpha = 0.94f)
                )
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 396.dp)
                .fillMaxWidth()
                .height(64.dp)
                .shadow(
                    elevation = FocusElevation.chrome,
                    shape = capsuleShape,
                    ambientColor = Color(0xFF111827).copy(alpha = if (isDark) 0.44f else 0.10f),
                    spotColor = Color(0xFF111827).copy(alpha = if (isDark) 0.44f else 0.12f)
                )
                .clip(capsuleShape)
                .testTag("bottom_navigation_bar")
        ) {
            // Layer 1: Adaptive GPU backdrop blur behind capsule (Android 12+, 28.dp)
            DynamicBlurBackdrop(
                blurRadius = FocusBlur.strong,
                enabled = blurEnabled,
                modifier = Modifier.fillMaxSize()
            )

            // Layer 2: Translucent Liquid Glass tint + specular rim + inset top sheen
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = glassFillBrush(
                            tokens = tokens,
                            tier = if (blurEnabled) GlassTier.STRONG else GlassTier.SUBTLE
                        ),
                        shape = capsuleShape
                    )
                    .border(
                        width = 1.dp,
                        brush = specularBorderBrush(tokens),
                        shape = capsuleShape
                    )
            )

            // Inset top glossy reflection line for authentic Liquid Glass depth
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 24.dp, vertical = 1.dp)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Color.White.copy(alpha = if (isDark) 0.22f else 0.92f)
                    )
            )

            // Layer 3: Sliding glass pill + direct horizontal drag/scrubbing
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(5.dp)
                    .pointerInput(count, layoutDirection) {
                        val widthPx = size.width.toFloat().coerceAtLeast(1f)
                        val slotPx = widthPx / count
                        try {
                            detectHorizontalDragGestures(
                                onDragStart = { startOffset ->
                                    isDragging = true
                                    val visualX = if (layoutDirection == LayoutDirection.Rtl) {
                                        widthPx - startOffset.x
                                    } else startOffset.x
                                    val f = ((visualX / slotPx) - 0.5f).coerceIn(0f, (count - 1).toFloat())
                                    dragFraction = f
                                    onScrubPage?.invoke(f)
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    val visualX = if (layoutDirection == LayoutDirection.Rtl) {
                                        widthPx - change.position.x
                                    } else change.position.x
                                    val f = ((visualX / slotPx) - 0.5f).coerceIn(0f, (count - 1).toFloat())
                                    dragFraction = f
                                    onScrubPage?.invoke(f)
                                },
                                onDragEnd = {
                                    val target = dragFraction.roundToInt().coerceIn(0, count - 1)
                                    isDragging = false
                                    onSelectPage(target)
                                },
                                onDragCancel = {
                                    isDragging = false
                                    onScrubCancel?.invoke()
                                }
                            )
                        } catch (_: Throwable) {
                            isDragging = false
                            onScrubCancel?.invoke()
                        }
                    }
            ) {
                val slotWidth = maxWidth / count
                val slotWidthPx = with(density) { slotWidth.toPx() }
                val rtlSign = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
                val activeDisplayIndex = if (isDragging) {
                    dragFraction.roundToInt().coerceIn(0, count - 1)
                } else selectedPage

                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = slotWidthPx * animatedFraction * rtlSign
                        }
                        .width(slotWidth)
                        .fillMaxHeight()
                        .clip(innerPillShape)
                        .background(brush = pillFill)
                        .border(
                            width = 1.dp,
                            color = if (isDark) Color(0xFFF5F2EC).copy(alpha = 0.10f) else Color.White.copy(alpha = 0.85f),
                            shape = innerPillShape
                        )
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { item ->
                        val selected = activeDisplayIndex == item.pageIndex
                        val interactionSource = remember { MutableInteractionSource() }
                        val tint by animateColorAsState(
                            targetValue = if (selected) tokens.primary else tokens.textSecondary,
                            animationSpec = FocusMotion.fastTween(reduceMotion),
                            label = "capsule_item_tint"
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .pressableScale(interactionSource, reduceMotion, targetScale = 0.94f)
                                .clip(innerPillShape)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = ripple(bounded = true, color = tokens.primary.copy(alpha = 0.12f)),
                                    role = Role.Tab,
                                    onClick = { onSelectPage(item.pageIndex) }
                                )
                                .testTag(item.tag),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = tint,
                                modifier = Modifier.size(21.dp)
                            )
                            Text(
                                text = item.label,
                                color = tint,
                                fontSize = 10.5.sp,
                                lineHeight = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Wide-screen (>= 768.dp) 240.dp Liquid Glass sidebar with:
 * - Clickable brand logo returning to Dashboard
 * - Solid cobalt pill active navigation tabs
 * - Secondary routes below hairline divider (Devices, Settings)
 * - Circular Theme (Light/Dark) and Language (FA/EN) toggle buttons at the bottom.
 */
@Composable
fun GlassSidebar(
    items: List<CapsuleNavItem>,
    selectedPage: Int,
    onSelectPage: (Int) -> Unit,
    onOpenDevices: () -> Unit,
    onOpenSettings: () -> Unit,
    isDevicesSelected: Boolean,
    isSettingsSelected: Boolean,
    onToggleTheme: () -> Unit,
    onToggleLanguage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val isDark = tokens.isDark

    Column(
        modifier = modifier
            .width(240.dp)
            .fillMaxHeight()
            .background(brush = glassFillBrush(tokens, GlassTier.MEDIUM))
            .border(width = 1.dp, color = tokens.glassBorder)
            .padding(horizontal = 14.dp, vertical = 18.dp)
            .testTag("desktop_glass_sidebar")
    ) {
        // Clickable brand logo
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(FocusRadius.lg))
                .clickable(onClick = { onSelectPage(0) })
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FocusGradientIconBox(
                icon = Icons.Rounded.Shield,
                startColor = if (isDark) Color(0xFF3E3A33) else Color(0xFF111827),
                endColor = if (isDark) Color(0xFF2B2823) else Color(0xFF374151),
                size = 38.dp,
                iconSize = 20.dp,
                cornerRadius = FocusRadius.sm
            )
            Column {
                Text(
                    text = strings.appName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = tokens.textPrimary,
                    maxLines = 1
                )
                Text(
                    text = strings.tagline,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        // Primary pill tabs
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEach { item ->
                val selected = !isDevicesSelected && !isSettingsSelected && selectedPage == item.pageIndex
                SidebarNavPill(
                    label = item.label,
                    icon = if (selected) item.selectedIcon else item.unselectedIcon,
                    selected = selected,
                    onClick = { onSelectPage(item.pageIndex) },
                    modifier = Modifier.testTag("sidebar_${item.tag}")
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(horizontal = 6.dp))
        Spacer(Modifier.height(14.dp))

        // Secondary routes
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SidebarNavPill(
                label = strings.navDevices,
                icon = Icons.Outlined.Devices,
                selected = isDevicesSelected,
                onClick = onOpenDevices,
                modifier = Modifier.testTag("nav_devices")
            )
            SidebarNavPill(
                label = strings.navSettings,
                icon = Icons.Outlined.Settings,
                selected = isSettingsSelected,
                onClick = onOpenSettings,
                modifier = Modifier.testTag("nav_settings")
            )
        }

        Spacer(Modifier.weight(1f))

        // Bottom circular theme + language toggles
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = tokens.tileSurface,
                border = BorderStroke(1.dp, tokens.glassBorder),
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleTheme)
                    .testTag("sidebar_theme_toggle")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = if (isDark) "Switch to light theme" else "Switch to dark theme",
                        tint = tokens.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = tokens.tileSurface,
                border = BorderStroke(1.dp, tokens.glassBorder),
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleLanguage)
                    .testTag("sidebar_language_toggle")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (language == AppLanguage.FA) "EN" else "FA",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.primary
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.Language,
                contentDescription = null,
                tint = tokens.textMuted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SidebarNavPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val shape = CircleShape
    val bgColor = if (selected) tokens.primary else Color.Transparent
    val contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textSecondary
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(bgColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = tokens.primary.copy(alpha = 0.16f)),
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Frosted docked bottom navigation bar shown on Settings screens using Liquid Glass tokens.
 */
@Composable
fun DockedNavBar(
    items: List<CapsuleNavItem>,
    selectedPage: Int,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(brush = glassFillBrush(tokens, GlassTier.STRONG))
            .navigationBarsPadding()
            .testTag("settings_docked_nav_bar")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(tokens.divider)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = selectedPage == item.pageIndex
                val tint = if (selected) tokens.primary else tokens.textSecondary

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = true),
                            role = Role.Tab,
                            onClick = { onSelectPage(item.pageIndex) }
                        )
                        .testTag("docked_${item.tag}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.label,
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = item.label,
                        color = tint,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp)
                    )
                }
            }
        }
    }
}
