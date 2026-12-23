package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppLanguage
import com.example.domain.PerformanceMode
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalBlurEnabled
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.LocalPerformanceMode
import kotlin.math.abs
import kotlin.math.roundToInt

data class CapsuleNavItem(
    val pageIndex: Int,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

/**
 * Pure-JVM navigation capsule math helper for RTL/LTR drag mapping and clean settlement.
 */
object NavCapsuleMath {
    fun dragFractionFromPointer(
        pointerX: Float,
        widthPx: Float,
        count: Int,
        isRtl: Boolean
    ): Float {
        if (count <= 1 || widthPx <= 0f) return 0f
        val slotPx = widthPx / count.toFloat()
        val visualX = if (isRtl) widthPx - pointerX else pointerX
        return ((visualX / slotPx) - 0.5f).coerceIn(0f, (count - 1).toFloat())
    }

    fun nearestTab(fraction: Float, count: Int): Int {
        if (count <= 1) return 0
        return fraction.roundToInt().coerceIn(0, count - 1)
    }

    fun indicatorTranslationPx(
        fraction: Float,
        slotWidthPx: Float,
        count: Int,
        isRtl: Boolean
    ): Float {
        if (count <= 1) return 0f
        val clamped = fraction.coerceIn(0f, (count - 1).toFloat())
        val rtlSign = if (isRtl) -1f else 1f
        return slotWidthPx * clamped * rtlSign
    }

    fun liquidStretchScaleX(velocityFrac: Float, isDragging: Boolean): Float {
        val base = if (isDragging) 1.045f else 1.0f
        val extra = (abs(velocityFrac) * 0.08f).coerceIn(0f, 0.04f)
        return (base + extra).coerceIn(1f, 1.08f)
    }
}

/**
 * Calm, lightweight floating capsule navigation bar with subtle liquid-glass specular finish,
 * smooth sliding active pill, drag-to-scrub tab switching with boundary haptics, and
 * tap-active-tab scroll-to-top — keeping the exact compact 58dp height and CircleShape identity.
 */
@Composable
fun FloatingNavCapsule(
    items: List<CapsuleNavItem>,
    selectedPage: Int,
    pageFractionProvider: () -> Float,
    onSelectPage: (Int) -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    onScrubPage: ((Float) -> Unit)? = null,
    onScrubEnd: ((Int) -> Unit)? = null,
    onScrubCancel: (() -> Unit)? = null,
    onReselectPage: ((Int) -> Unit)? = null,
    blurEnabled: Boolean = LocalBlurEnabled.current
) {
    val tokens = LocalGlassTokens.current
    val perfMode = LocalPerformanceMode.current
    val haptics = rememberFocusHaptics()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val capsuleShape = CircleShape
    val innerPillShape = CircleShape
    val isDark = tokens.isDark
    val count = items.size.coerceAtLeast(1)
    val calmStaticMode = reduceMotion || perfMode == PerformanceMode.ULTRA_BATTERY_SAVER
    val useLiquidGlass = !calmStaticMode && blurEnabled

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(selectedPage.toFloat()) }
    var lastHoverTab by remember { mutableIntStateOf(selectedPage) }

    val capsuleBg = when {
        !useLiquidGlass -> if (isDark) tokens.glassSurface else Color.White
        isDark -> tokens.glassSurface.copy(alpha = 0.84f)
        else -> Color.White.copy(alpha = 0.86f)
    }
    val rimBorderBrush = remember(isDark, tokens.glassBorder, useLiquidGlass) {
        if (useLiquidGlass) {
            Brush.verticalGradient(
                colors = if (isDark) {
                    listOf(
                        Color.White.copy(alpha = 0.22f),
                        tokens.glassBorder.copy(alpha = 0.45f),
                        Color.White.copy(alpha = 0.05f)
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.92f),
                        tokens.glassBorder.copy(alpha = 0.65f),
                        Color.Black.copy(alpha = 0.08f)
                    )
                }
            )
        } else {
            Brush.verticalGradient(listOf(tokens.glassBorder, tokens.glassBorder))
        }
    }
    val activePillBg = if (useLiquidGlass) {
        tokens.primarySoft.copy(alpha = if (isDark) 0.82f else 0.90f)
    } else {
        tokens.primarySoft
    }
    val activePillBorder = remember(isDark, tokens.primary, useLiquidGlass) {
        Brush.verticalGradient(
            colors = listOf(
                if (isDark) Color.White.copy(alpha = if (useLiquidGlass) 0.24f else 0.08f)
                else Color.White.copy(alpha = if (useLiquidGlass) 0.85f else 0.40f),
                tokens.primary.copy(alpha = if (isDark) 0.34f else 0.22f)
            )
        )
    }
    val liquidStretchX by if (useLiquidGlass) {
        animateFloatAsState(
            targetValue = if (isDragging) 1.055f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "capsule_pill_stretch_x"
        )
    } else {
        remember { mutableFloatStateOf(1f) }
    }
    val liquidSquashY by if (useLiquidGlass) {
        animateFloatAsState(
            targetValue = if (isDragging) 0.955f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "capsule_pill_squash_y"
        )
    } else {
        remember { mutableFloatStateOf(1f) }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 32.dp, end = 32.dp, top = 8.dp, bottom = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 248.dp, max = 304.dp)
                .fillMaxWidth()
                .height(58.dp)
                .clip(capsuleShape)
                .background(color = capsuleBg, shape = capsuleShape)
                .drawWithCache {
                    val topSheen = if (useLiquidGlass) {
                        Brush.verticalGradient(
                            colors = if (isDark) {
                                listOf(Color.White.copy(alpha = 0.09f), Color.Transparent)
                            } else {
                                listOf(Color.White.copy(alpha = 0.65f), Color.Transparent)
                            },
                            startY = 0f,
                            endY = size.height * 0.46f
                        )
                    } else null
                    val bottomDepth = if (useLiquidGlass && isDark) {
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.16f)),
                            startY = size.height * 0.62f,
                            endY = size.height
                        )
                    } else null
                    onDrawBehind {
                        topSheen?.let { drawRect(brush = it) }
                        bottomDepth?.let { drawRect(brush = it) }
                        if (useLiquidGlass) {
                            drawLine(
                                color = Color.White.copy(alpha = if (isDark) 0.16f else 0.72f),
                                start = Offset(size.height * 0.55f, 1.dp.toPx()),
                                end = Offset(size.width - size.height * 0.55f, 1.dp.toPx()),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                    }
                }
                .border(width = 1.dp, brush = rimBorderBrush, shape = capsuleShape)
                .testTag("bottom_navigation_bar")
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
                    .pointerInput(count, isRtl, onScrubPage != null) {
                        if (onScrubPage == null) return@pointerInput
                        val widthPx = size.width.toFloat().coerceAtLeast(1f)
                        try {
                            detectHorizontalDragGestures(
                                onDragStart = { startOffset ->
                                    isDragging = true
                                    val f = NavCapsuleMath.dragFractionFromPointer(startOffset.x, widthPx, count, isRtl)
                                    val hover = NavCapsuleMath.nearestTab(f, count)
                                    dragFraction = f
                                    lastHoverTab = hover
                                    onScrubPage.invoke(f)
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    val f = NavCapsuleMath.dragFractionFromPointer(change.position.x, widthPx, count, isRtl)
                                    val hover = NavCapsuleMath.nearestTab(f, count)
                                    if (hover != lastHoverTab) {
                                        lastHoverTab = hover
                                        haptics.tick()
                                    }
                                    dragFraction = f
                                    onScrubPage.invoke(f)
                                },
                                onDragEnd = {
                                    val target = NavCapsuleMath.nearestTab(dragFraction, count)
                                    isDragging = false
                                    if (onScrubEnd != null) onScrubEnd(target)
                                    else onSelectPage(target)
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
                val activeDisplayIndex = if (isDragging) {
                    NavCapsuleMath.nearestTab(dragFraction, count)
                } else selectedPage

                val hasActiveTab = isDragging || selectedPage in 0 until count
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            alpha = if (hasActiveTab) 1f else 0f
                            val raw = if (isDragging) dragFraction else pageFractionProvider()
                            translationX = NavCapsuleMath.indicatorTranslationPx(raw, slotWidthPx, count, isRtl)
                            if (useLiquidGlass) {
                                scaleX = liquidStretchX
                                scaleY = liquidSquashY
                            }
                        }
                        .width(slotWidth)
                        .fillMaxHeight()
                        .clip(innerPillShape)
                        .background(color = activePillBg)
                        .drawWithCache {
                            val pillSheen = if (useLiquidGlass) {
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (isDark) 0.14f else 0.55f),
                                        Color.Transparent
                                    ),
                                    startY = 0f,
                                    endY = size.height * 0.55f
                                )
                            } else null
                            onDrawBehind {
                                pillSheen?.let { drawRect(brush = it) }
                            }
                        }
                        .border(width = 1.dp, brush = activePillBorder, shape = innerPillShape)
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { item ->
                        val selected = activeDisplayIndex == item.pageIndex
                        val tint by animateColorAsState(
                            targetValue = if (selected) tokens.primary else tokens.textSecondary,
                            animationSpec = FocusMotion.fastTween(reduceMotion),
                            label = "nav_tint_${item.pageIndex}"
                        )
                        val iconPop = if (useLiquidGlass) remember(item.pageIndex) { Animatable(1f) } else null
                        if (iconPop != null) {
                            LaunchedEffect(selected, useLiquidGlass) {
                                if (selected && useLiquidGlass) {
                                    iconPop.snapTo(0.86f)
                                    iconPop.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                } else {
                                    iconPop.snapTo(1f)
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(innerPillShape)
                                .clickable(
                                    interactionSource = remember(item.pageIndex) { MutableInteractionSource() },
                                    indication = ripple(bounded = true, color = tokens.primary.copy(alpha = 0.14f)),
                                    role = Role.Tab,
                                    onClick = {
                                        if (selectedPage == item.pageIndex && !isDragging) {
                                            haptics.tick()
                                            onReselectPage?.invoke(item.pageIndex)
                                        } else {
                                            haptics.tick()
                                            onSelectPage(item.pageIndex)
                                        }
                                    }
                                )
                                .testTag(item.tag),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = tint,
                                modifier = Modifier
                                    .size(20.dp)
                                    .then(
                                        if (iconPop != null) {
                                            Modifier.graphicsLayer {
                                                val s = iconPop.value
                                                scaleX = s
                                                scaleY = s
                                            }
                                        } else Modifier
                                    )
                            )
                            Text(
                                text = item.label,
                                color = tint,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 1.dp, start = 2.dp, end = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Wide-screen (>= 768.dp) Obsidian-Slate sidebar navigation rail.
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
            .background(color = tokens.glassSurface)
            .border(width = 1.dp, color = tokens.glassBorder)
            .padding(horizontal = 14.dp, vertical = 18.dp)
            .testTag("desktop_glass_sidebar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(FocusRadius.lg))
                .clickable(onClick = { onSelectPage(0) })
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SyncBrandMark(
                size = 36.dp,
                contentDescription = strings.appName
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
                        contentDescription = if (isDark) strings.themeLight else strings.themeDark,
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
                        text = if (language == AppLanguage.FA) "EN" else "فا",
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
 * Clean docked bottom navigation bar using solid Obsidian-Slate surface.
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
            .background(color = tokens.glassSurface)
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
