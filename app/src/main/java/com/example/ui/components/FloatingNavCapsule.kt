package com.example.ui.components

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.FocusRadius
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
 * Floating 4-tab capsule bottom navigation bar with real GPU RenderEffect backdrop blur
 * on Android 12+ and smooth swipe-linked indicator pill synced with HorizontalPager.
 */
@Composable
fun FloatingNavCapsule(
    items: List<CapsuleNavItem>,
    selectedPage: Int,
    pageFraction: Float,
    onSelectPage: (Int) -> Unit,
    backdropLayer: GraphicsLayer,
    backdropOriginInRoot: Offset,
    blurEnabled: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val density = LocalDensity.current
    val capsuleShape = RoundedCornerShape(FocusRadius.pill)
    val isDark = tokens.isDark

    var capsuleOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    val supportsRealBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurEnabled
    val blurRadiusPx = with(density) { 24.dp.toPx() }

    val tintBrush = remember(isDark, supportsRealBlur) {
        if (isDark) {
            Brush.verticalGradient(
                listOf(
                    Color(0xFF1E2633).copy(alpha = if (supportsRealBlur) 0.68f else 0.92f),
                    Color(0xFF131922).copy(alpha = if (supportsRealBlur) 0.78f else 0.96f)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color(0xFFFFFFFF).copy(alpha = if (supportsRealBlur) 0.72f else 0.94f),
                    Color(0xFFF3F6FC).copy(alpha = if (supportsRealBlur) 0.80f else 0.97f)
                )
            )
        }
    }

    val borderBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.08f)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.92f),
                    Color(0xFFCBD5E1).copy(alpha = 0.55f)
                )
            )
        }
    }

    val indicatorColor = if (isDark) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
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
                    elevation = if (isDark) 16.dp else 12.dp,
                    shape = capsuleShape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.45f else 0.14f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.45f else 0.16f)
                )
                .clip(capsuleShape)
                .onGloballyPositioned { coords ->
                    capsuleOriginInRoot = coords.positionInRoot()
                }
                .testTag("bottom_navigation_bar")
        ) {
            // Layer 1: Live blurred backdrop captured behind the capsule (Android 12+)
            if (supportsRealBlur) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            renderEffect = RenderEffect
                                .createBlurEffect(blurRadiusPx, blurRadiusPx, Shader.TileMode.CLAMP)
                                .asComposeRenderEffect()
                            clip = true
                        }
                        .drawWithContent {
                            val dx = backdropOriginInRoot.x - capsuleOriginInRoot.x
                            val dy = backdropOriginInRoot.y - capsuleOriginInRoot.y
                            translate(left = dx, top = dy) {
                                drawLayer(backdropLayer)
                            }
                        }
                )
            }

            // Layer 2: Translucent frosted surface tint + specular border
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(brush = tintBrush, shape = capsuleShape)
                    .border(width = 1.dp, brush = borderBrush, shape = capsuleShape)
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
                        val tint by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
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
                                .clip(RoundedCornerShape(FocusRadius.pill))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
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
