package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.FocusBlur
import com.example.ui.theme.FocusElevation
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.GlassTier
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
 * Floating 4-tab capsule bottom navigation bar powered by Focus GlassPrimitives:
 * live GPU RenderEffect backdrop blur on Android 12+, specular rim highlight,
 * automatic translucent frosted fallback on older APIs or Power Saver, and
 * smooth swipe-linked active indicator synced with HorizontalPager.
 */
@Composable
fun FloatingNavCapsule(
    items: List<CapsuleNavItem>,
    selectedPage: Int,
    pageFraction: Float,
    onSelectPage: (Int) -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    blurEnabled: Boolean = LocalBlurEnabled.current
) {
    val tokens = LocalGlassTokens.current
    val density = LocalDensity.current
    val capsuleShape = RoundedCornerShape(FocusRadius.pill)
    val isDark = tokens.isDark

    val indicatorColor = if (isDark) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    } else {
        Color(0xFFDBE8FF).copy(alpha = 0.90f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .height(66.dp)
                .shadow(
                    elevation = FocusElevation.chrome,
                    shape = capsuleShape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.44f else 0.12f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.44f else 0.14f)
                )
                .clip(capsuleShape)
                .testTag("bottom_navigation_bar")
        ) {
            // Layer 1: Adaptive GPU backdrop blur behind capsule (Android 12+)
            DynamicBlurBackdrop(
                blurRadius = FocusBlur.strong,
                enabled = blurEnabled,
                modifier = Modifier.fillMaxSize()
            )

            // Layer 2: Frosted glass gradient tint + specular edge highlight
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

            // Layer 3: Sliding active indicator synced to HorizontalPager position
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                val count = items.size.coerceAtLeast(1)
                val slotWidth = maxWidth / count
                val clampedFraction = pageFraction.coerceIn(0f, (count - 1).toFloat())
                val indicatorOffsetPx = with(density) { (slotWidth * clampedFraction).toPx() }

                Box(
                    modifier = Modifier
                        .offset { IntOffset(x = indicatorOffsetPx.roundToInt(), y = 0) }
                        .width(slotWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(FocusRadius.pill))
                        .background(indicatorColor)
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { item ->
                        val selected = selectedPage == item.pageIndex
                        val interactionSource = remember { MutableInteractionSource() }
                        val tint by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = FocusMotion.fastTween(reduceMotion),
                            label = "capsule_item_tint"
                        )
                        val labelColor by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = FocusMotion.fastTween(reduceMotion),
                            label = "capsule_label_tint"
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .pressableScale(interactionSource, reduceMotion, targetScale = 0.94f)
                                .clip(RoundedCornerShape(FocusRadius.pill))
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = ripple(bounded = true),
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
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = item.label,
                                color = labelColor,
                                fontSize = 11.sp,
                                lineHeight = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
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
 * Flat docked bottom navigation bar shown on Settings screens using centralized tokens.
 */
@Composable
fun DockedNavBar(
    items: List<CapsuleNavItem>,
    selectedPage: Int,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val bgColor = if (tokens.isDark) tokens.glassSurface else Color.White

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bgColor)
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
                val tint = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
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
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp)
                    )
                }
            }
        }
    }
}
