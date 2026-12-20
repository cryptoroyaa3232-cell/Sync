package com.example.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.SyncState

/**
 * Legacy compatibility shims delegating directly to the Material 3 Expressive FocusComponents.
 * Zero blur, zero transparency, zero Liquid Glass effects remain.
 */
@Composable
fun GlassAmbientBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) = FocusSurfaceBackground(modifier = modifier, content = content)

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    contentPadding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    accentBorderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) = FocusCard(
    modifier = modifier,
    cornerRadius = cornerRadius,
    contentPadding = contentPadding,
    onClick = onClick,
    accentBorderColor = accentBorderColor,
    content = content
)

@Composable
fun GlassPill(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    dotColor: Color? = null,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null
) = FocusStatusBadge(
    text = text,
    modifier = modifier,
    color = color,
    dotColor = dotColor,
    icon = icon,
    onClick = onClick
)

@Composable
fun SyncStatusGlassPill(
    syncState: SyncState,
    pendingCount: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) = FocusSyncPill(
    syncState = syncState,
    pendingCount = pendingCount,
    modifier = modifier,
    onClick = onClick
)

@Composable
fun QuotaRingGauge(
    progress: Float,
    centerValue: String,
    centerLabel: String,
    modifier: Modifier = Modifier,
    ringSize: Dp = 148.dp,
    strokeWidth: Dp = 12.dp,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    @Suppress("UNUSED_PARAMETER") secondaryColor: Color = MaterialTheme.colorScheme.secondary
) = FocusProgressRing(
    progress = progress,
    centerValue = centerValue,
    centerLabel = centerLabel,
    modifier = modifier,
    ringSize = ringSize,
    strokeWidth = strokeWidth,
    activeColor = activeColor
)

@Composable
fun GlassBarChart(
    values: List<Long>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    barColor: Color = MaterialTheme.colorScheme.primary,
    highlightIndex: Int = -1
) = FocusBarChart(
    values = values,
    labels = labels,
    modifier = modifier,
    barColor = barColor,
    highlightIndex = highlightIndex
)

@Composable
fun SectionTitleRow(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) = FocusSectionHeader(
    title = title,
    icon = icon,
    modifier = modifier,
    trailing = trailing
)

@Composable
fun EmptyStateGlassCard(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) = FocusEmptyState(
    icon = icon,
    title = title,
    subtitle = subtitle,
    actionLabel = actionLabel,
    onAction = onAction
)
