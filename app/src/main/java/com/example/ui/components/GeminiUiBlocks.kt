package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiUiBlock
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalGlassTokens
import kotlin.math.roundToInt

/**
 * Renders Gemini's structured native UI blocks inside chat bubbles with full
 * RTL/Persian typography, theme tokens, and live interactive state binding.
 */
@Composable
fun AiUiBlockRenderer(
    block: AiUiBlock,
    sliderOverrides: Map<String, Float>,
    isApplied: Boolean,
    onSliderChange: (blockId: String, actionIndex: Int, paramKey: String, value: Float) -> Unit,
    onChipClick: (prompt: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current

    when (block) {
        is AiUiBlock.StatRow -> {
            Column(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (block.title.isNotBlank()) {
                    Text(
                        text = block.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    block.items.take(3).forEach { metric ->
                        val accentColor = when (metric.accent.lowercase()) {
                            "online", "success" -> tokens.online
                            "warning" -> tokens.warning
                            "danger" -> tokens.danger
                            else -> tokens.primary
                        }
                        Surface(
                            shape = RoundedCornerShape(FocusRadius.md),
                            color = tokens.tileSurface,
                            border = BorderStroke(1.dp, tokens.glassBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = metric.value,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = metric.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        is AiUiBlock.BarChart -> {
            val chartMax = block.bars.maxOfOrNull { maxOf(it.maxValue, it.value) }?.coerceAtLeast(1f) ?: 1f
            Surface(
                shape = RoundedCornerShape(FocusRadius.md),
                color = tokens.tileSurface,
                border = BorderStroke(1.dp, tokens.glassBorder),
                modifier = modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (block.title.isNotBlank()) {
                        Text(
                            text = block.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                    }
                    block.bars.take(6).forEach { bar ->
                        val ratio = (bar.value / chartMax).coerceIn(0f, 1f)
                        val animatedRatio = rememberAnimatedProgress(ratio, durationMs = 520)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = bar.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = bar.displayValue.ifBlank {
                                        "${bar.value.roundToInt()} ${block.unit}".trim()
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.primary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape)
                                    .background(tokens.glassBorder.copy(alpha = 0.45f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(animatedRatio)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(tokens.primary)
                                )
                            }
                        }
                    }
                }
            }
        }

        is AiUiBlock.SliderControl -> {
            val activeVal = sliderOverrides[block.id] ?: block.currentValue
            Surface(
                shape = RoundedCornerShape(FocusRadius.md),
                color = tokens.tileSurface,
                border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.35f)),
                modifier = modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = block.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = CircleShape,
                            color = tokens.primarySoft
                        ) {
                            Text(
                                text = "${activeVal.roundToInt()} ${block.unit}".trim(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = tokens.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (block.subtitle.isNotBlank()) {
                        Text(
                            text = block.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary
                        )
                    }
                    Slider(
                        value = activeVal.coerceIn(block.minValue, block.maxValue),
                        onValueChange = { raw ->
                            val snapped = if (block.step > 0f) {
                                ((raw / block.step).roundToInt() * block.step)
                                    .coerceIn(block.minValue, block.maxValue)
                            } else raw
                            onSliderChange(block.id, block.actionIndex, block.paramKey, snapped)
                        },
                        valueRange = block.minValue..block.maxValue,
                        enabled = !isApplied,
                        colors = SliderDefaults.colors(
                            thumbColor = tokens.primary,
                            activeTrackColor = tokens.primary
                        )
                    )
                }
            }
        }

        is AiUiBlock.RulePreview -> {
            Surface(
                shape = RoundedCornerShape(FocusRadius.md),
                color = tokens.tileSurface,
                border = BorderStroke(
                    1.dp,
                    if (block.isStrict) tokens.danger.copy(alpha = 0.4f) else tokens.glassBorder
                ),
                modifier = modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                if (block.isStrict) tokens.danger.copy(alpha = 0.14f) else tokens.primarySoft
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (block.isStrict) Icons.Rounded.Lock else Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = if (block.isStrict) tokens.danger else tokens.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = block.appName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = listOfNotNull(
                                block.limitText.takeIf { it.isNotBlank() },
                                block.scopeLabel.takeIf { it.isNotBlank() }
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary
                        )
                    }
                }
            }
        }

        is AiUiBlock.ChoiceChips -> {
            Column(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (block.title.isNotBlank()) {
                    Text(
                        text = block.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    block.options.take(6).forEach { opt ->
                        Surface(
                            shape = CircleShape,
                            color = tokens.primarySoft,
                            border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onChipClick(opt.prompt.ifBlank { opt.label }) }
                        ) {
                            Text(
                                text = opt.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.primary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        }

        is AiUiBlock.InfoBanner -> {
            val (accent: Color, icon) = when (block.tone.lowercase()) {
                "success" -> tokens.online to Icons.Rounded.CheckCircle
                "warning" -> tokens.warning to Icons.Rounded.Warning
                "danger" -> tokens.danger to Icons.Rounded.Warning
                else -> tokens.primary to Icons.Rounded.Info
            }
            Surface(
                shape = RoundedCornerShape(FocusRadius.md),
                color = accent.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                modifier = modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (block.title.isNotBlank()) {
                            Text(
                                text = block.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                        if (block.body.isNotBlank()) {
                            Text(
                                text = block.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}
