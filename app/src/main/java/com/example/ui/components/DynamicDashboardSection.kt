package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.DashboardScenarioId
import com.example.domain.DashboardScenarioSpec
import com.example.domain.DashboardStateCategory
import com.example.domain.DynamicChartModel
import com.example.domain.DynamicDashboardEngine
import com.example.domain.DynamicStatItem
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.FocusSpacing
import com.example.ui.theme.GlassTier
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.LocalPerformanceMode
import com.example.ui.theme.LocalReduceMotion

/**
 * Slim single-line dismissible permission notice bar for the Home screen.
 * Replaces both the bulky 0/7 protection card and duplicate Usage Access banner.
 * Full 7-permission matrix & OEM guides live in Settings -> Permissions.
 */
@Composable
fun SlimPermissionNoticeBar(
    grantedCount: Int,
    totalCount: Int,
    isFa: Boolean,
    onSetup: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val missing = (totalCount - grantedCount).coerceAtLeast(0)
    Surface(
        shape = RoundedCornerShape(FocusRadius.lg),
        color = tokens.glassSurface,
        border = BorderStroke(1.dp, tokens.warning.copy(alpha = 0.34f)),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .testTag("home_slim_permission_bar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(tokens.warning.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = tokens.warning,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = if (isFa) {
                    "$missing مجوز باقی‌مانده ($grantedCount/$totalCount)"
                } else {
                    "$missing permissions left ($grantedCount/$totalCount)"
                },
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Medium,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onSetup,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("home_slim_permission_setup"),
            ) {
                Text(
                    text = if (isFa) "تنظیم" else "Setup",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.primary,
                    maxLines = 1,
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("home_slim_permission_dismiss"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = if (isFa) "بستن" else "Dismiss",
                    tint = tokens.textMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Context-aware dynamic Home hero card rendering one of 40 predefined states
 * with 1–2 calm minimalist native Canvas charts and equal-height stat tiles.
 */
@Composable
fun DynamicDashboardHeroCard(
    spec: DashboardScenarioSpec,
    modelForScenario: (DashboardScenarioSpec) -> DynamicChartModel,
    activeAutoScenarioId: DashboardScenarioId,
    isPreview: Boolean,
    isFa: Boolean,
    onOpenScenarioBrowser: () -> Unit,
    onResetToAuto: () -> Unit,
    onPrimaryAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val mode = LocalPerformanceMode.current
    val reduceMotion = LocalReduceMotion.current
    val accent = resolveDashboardAccent(spec.accentKind)
    val currentModel = remember(spec, modelForScenario) { modelForScenario(spec) }

    FocusCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dynamic_dashboard_hero_card"),
        cornerRadius = FocusRadius.hero,
        contentPadding = FocusSpacing.lg,
        glassTier = GlassTier.MEDIUM,
        accentBorderColor = if (isPreview) accent.copy(alpha = 0.45f) else null,
    ) {
        // Top row: State badge + preview indicator + 40-state browser trigger
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(FocusRadius.pill),
                color = accent.copy(alpha = 0.14f),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(FocusRadius.pill))
                    .clickable(onClick = onOpenScenarioBrowser),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(accent),
                    )
                    Text(
                        text = if (isFa) {
                            "${spec.category.labelFa} • ${spec.index}/40"
                        } else {
                            "${spec.category.labelEn} • ${spec.index}/40"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (isPreview) {
                Surface(
                    shape = RoundedCornerShape(FocusRadius.pill),
                    color = tokens.warning.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = if (currentModel.isSampleData) {
                            if (isFa) "پیش‌نمایش نمونه" else "Sample preview"
                        } else {
                            if (isFa) "پیش‌نمایش" else "Preview"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.warning,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(
                onClick = onOpenScenarioBrowser,
                modifier = Modifier.testTag("dashboard_scenarios_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = if (isFa) "انتخاب یا پیش‌نمایش ۴۰ حالت" else "Browse 40 dashboard states",
                    tint = tokens.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        AnimatedContent(
            targetState = spec.id,
            transitionSpec = {
                fadeIn(FocusMotion.dataTween(mode, reduceMotion)) togetherWith
                    fadeOut(FocusMotion.microTween(mode, reduceMotion))
            },
            label = "dynamic_dashboard_state",
        ) { targetScenarioId ->
            val targetSpec = remember(targetScenarioId) {
                DynamicDashboardEngine.specFor(targetScenarioId)
            }
            val targetModel = remember(targetSpec, modelForScenario) {
                modelForScenario(targetSpec)
            }
            val targetIsPreview = targetScenarioId != activeAutoScenarioId
            val targetAccent = resolveDashboardAccent(targetSpec.accentKind)

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = if (isFa) targetSpec.titleFa else targetSpec.titleEn,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isFa) targetSpec.insightFa else targetSpec.insightEn,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Primary minimalist chart
                DynamicDashboardChart(
                    chartType = targetSpec.primaryChart,
                    model = targetModel,
                    accent = targetAccent,
                    isFa = isFa,
                    compact = targetSpec.secondaryChart != null && targetSpec.primaryChart != com.example.domain.DashboardChartType.BALANCE_RING,
                )

                // Optional calm secondary chart separated by subtle hairline
                if (targetSpec.secondaryChart != null) {
                    FocusRowDivider(startIndent = 0.dp, endIndent = 0.dp)
                    DynamicDashboardChart(
                        chartType = targetSpec.secondaryChart,
                        model = targetModel,
                        accent = targetAccent,
                        isFa = isFa,
                        compact = true,
                    )
                }

                // Equal-height 3-stat summary row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    targetModel.stats.take(3).forEach { stat ->
                        EqualStatTile(
                            item = stat,
                            isFa = isFa,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .heightIn(min = 62.dp),
                        )
                    }
                }

                // Contextual action row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = onPrimaryAction,
                        shape = RoundedCornerShape(FocusRadius.pill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = targetAccent,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("dynamic_dashboard_primary_action"),
                    ) {
                        Text(
                            text = if (isFa) targetSpec.actionLabelFa else targetSpec.actionLabelEn,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (targetIsPreview) {
                        OutlinedButton(
                            onClick = onResetToAuto,
                            shape = RoundedCornerShape(FocusRadius.pill),
                            border = BorderStroke(1.dp, tokens.glassBorder),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dynamic_dashboard_reset_auto"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = tokens.textPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isFa) "خودکار" else "Auto",
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.textPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EqualStatTile(
    item: DynamicStatItem,
    isFa: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(FocusRadius.md))
            .background(tokens.tileSurface)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = if (isFa) item.labelFa else item.labelEn,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = item.value,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Interactive 40-state browser sheet grouped into 8 thematic families.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScenariosSheet(
    activeAutoId: DashboardScenarioId,
    selectedPreviewId: DashboardScenarioId?,
    isFa: Boolean,
    onSelectPreview: (DashboardScenarioId?) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalGlassTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedCategory by remember { mutableStateOf<DashboardStateCategory?>(null) }
    var query by remember { mutableStateOf("") }

    val filteredSpecs = remember(selectedCategory, query) {
        val base = DynamicDashboardEngine.specsForCategory(selectedCategory)
        val q = query.trim().lowercase()
        if (q.isEmpty()) base
        else base.filter {
            it.titleFa.lowercase().contains(q) ||
                it.titleEn.lowercase().contains(q) ||
                it.subtitleFa.lowercase().contains(q) ||
                it.subtitleEn.lowercase().contains(q) ||
                it.index.toString() == q
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.glassSurface,
        contentColor = tokens.textPrimary,
        shape = RoundedCornerShape(topStart = FocusRadius.hero, topEnd = FocusRadius.hero),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isFa) "حالت‌های داینامیک خانه (۴۰ حالت)" else "Dynamic Home States (40)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                    )
                    Text(
                        text = if (isFa) "حالت پیش‌فرض به‌صورت هوشمند از وضعیت واقعی انتخاب می‌شود"
                        else "Auto mode picks the best view from live signals",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                    )
                }
                TextButton(
                    onClick = {
                        onSelectPreview(null)
                        onDismiss()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isFa) "خودکار" else "Auto", fontWeight = FontWeight.SemiBold)
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = {
                    Text(if (isFa) "جستجو بین ۴۰ حالت یا شماره (۱ تا ۴۰)..." else "Search 40 states or number (1–40)...")
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                shape = RoundedCornerShape(FocusRadius.lg),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scenarios_search_input"),
            )

            // Category filter strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CategoryFilterChip(
                    label = if (isFa) "همه (۴۰)" else "All (40)",
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                )
                DashboardStateCategory.entries.forEach { cat ->
                    CategoryFilterChip(
                        label = if (isFa) cat.labelFa else cat.labelEn,
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filteredSpecs, key = { it.id.name }) { item ->
                    val isAuto = item.id == activeAutoId
                    val isSelected = (selectedPreviewId ?: activeAutoId) == item.id
                    val accent = resolveDashboardAccent(item.accentKind)
                    Surface(
                        shape = RoundedCornerShape(FocusRadius.lg),
                        color = if (isSelected) accent.copy(alpha = 0.12f) else tokens.tileSurface,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) accent.copy(alpha = 0.45f) else tokens.divider,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(FocusRadius.lg))
                            .clickable {
                                onSelectPreview(if (item.id == activeAutoId) null else item.id)
                                onDismiss()
                            }
                            .testTag("scenario_item_${item.index}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${item.index}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = if (isFa) item.titleFa else item.titleEn,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (isAuto) {
                                        Surface(
                                            shape = RoundedCornerShape(FocusRadius.pill),
                                            color = tokens.online.copy(alpha = 0.14f),
                                        ) {
                                            Text(
                                                text = if (isFa) "فعال" else "Live",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.online,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = if (isFa) item.subtitleFa else item.subtitleEn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = LocalGlassTokens.current
    Surface(
        shape = RoundedCornerShape(FocusRadius.pill),
        color = if (selected) tokens.primary else tokens.tileSurface,
        border = BorderStroke(1.dp, if (selected) tokens.primary else tokens.divider),
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(FocusRadius.pill))
            .clickable(onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textPrimary,
                maxLines = 1,
            )
        }
    }
}
