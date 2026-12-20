package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppLanguage
import com.example.ui.i18n.formatDuration
import com.example.ui.theme.FocusMotion
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.LocalReduceMotion
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Preset definition for [OneUiTimeRangeSheet].
 */
data class TimeRangePreset(
    val label: String,
    val startMin: Int,
    val endMin: Int
)

/**
 * Computes the positive minute span between [startMin] and [endMin], wrapping overnight.
 */
fun calculateRangeDurationMinutes(startMin: Int, endMin: Int): Int {
    val s = startMin.coerceIn(0, 1439)
    val e = endMin.coerceIn(0, 1439)
    if (s == 0 && e == 1439) return 1440
    return if (e > s) e - s else (1440 - s) + e
}

/**
 * One UI 9-style vertical snapping wheel drum rendered with GPU-only transforms (scale, alpha,
 * subtle cylindrical tilt) so scrolling stays locked at 120fps with haptic ticks per item.
 */
@Composable
fun OneUiWheelPicker(
    values: List<Int>,
    selectedValue: Int,
    onValueSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    unitLabel: String? = null,
    itemHeight: Dp = 50.dp,
    visibleCount: Int = 5,
    fadeColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    formatter: (Int) -> String = { "%02d".format(it) },
    testTagPrefix: String = "wheel"
) {
    val tokens = LocalGlassTokens.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val safeValues = remember(values) { if (values.isEmpty()) listOf(0) else values }
    val paddingItems = (visibleCount / 2).coerceAtLeast(1)
    val itemHeightPx = with(density) { itemHeight.toPx() }.coerceAtLeast(1f)
    val initialIndex = remember(safeValues) {
        safeValues.indexOf(selectedValue).coerceAtLeast(0)
    }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    // Sync wheel position when external value changes (e.g., preset tap or switching Start/End tab)
    LaunchedEffect(selectedValue, safeValues) {
        val targetIdx = safeValues.indexOf(selectedValue).coerceAtLeast(0)
        val currentIdx = listState.firstVisibleItemIndex
        val currentOffset = listState.firstVisibleItemScrollOffset
        if (targetIdx != currentIdx || currentOffset > 2) {
            listState.scrollToItem(targetIdx)
        }
    }

    // Emit selected item + haptic tick as the user scrolls past items
    LaunchedEffect(listState, safeValues) {
        snapshotFlow {
            val idx = listState.firstVisibleItemIndex +
                if (listState.firstVisibleItemScrollOffset >= itemHeightPx * 0.5f) 1 else 0
            idx.coerceIn(0, safeValues.lastIndex)
        }
            .distinctUntilChanged()
            .drop(1)
            .collect { centeredIdx ->
                val newVal = safeValues[centeredIdx]
                if (newVal != selectedValue) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onValueSelected(newVal)
                }
            }
    }

    val totalHeight = itemHeight * visibleCount

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!unitLabel.isNullOrBlank()) {
            Text(
                text = unitLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textSecondary,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeight)
                .testTag("${testTagPrefix}_drum"),
            contentAlignment = Alignment.Center
        ) {
            LazyColumn(
                state = listState,
                flingBehavior = flingBehavior,
                contentPadding = PaddingValues(vertical = itemHeight * paddingItems),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    count = safeValues.size,
                    key = { idx -> "${testTagPrefix}_$idx" }
                ) { idx ->
                    val value = safeValues[idx]
                    val isCenter by remember {
                        derivedStateOf {
                            val center = listState.firstVisibleItemIndex +
                                if (listState.firstVisibleItemScrollOffset >= itemHeightPx * 0.5f) 1 else 0
                            center == idx
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(itemHeight)
                            .graphicsLayer {
                                val firstIdx = listState.firstVisibleItemIndex
                                val offsetFraction = listState.firstVisibleItemScrollOffset / itemHeightPx
                                val dist = (idx - (firstIdx + offsetFraction))
                                val absDist = abs(dist).coerceIn(0f, 3f)
                                val scale = (1f - absDist * 0.14f).coerceIn(0.68f, 1f)
                                scaleX = scale
                                scaleY = scale
                                alpha = (1f - absDist * 0.34f).coerceIn(0.18f, 1f)
                                rotationX = (-dist * 16f).coerceIn(-40f, 40f)
                                cameraDistance = 12f * density.density
                            }
                            .clickable {
                                scope.launch { listState.animateScrollToItem(idx) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = formatter(value),
                            fontSize = if (isCenter) 30.sp else 24.sp,
                            fontWeight = if (isCenter) FontWeight.Bold else FontWeight.Medium,
                            color = if (isCenter) tokens.textPrimary else tokens.textSecondary,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }
            }

            // Soft One UI 9 top & bottom fade masks
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(itemHeight * 1.4f)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(fadeColor, fadeColor.copy(alpha = 0f))
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(itemHeight * 1.4f)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(fadeColor.copy(alpha = 0f), fadeColor)
                        )
                    )
            )
        }
    }
}

/**
 * One UI 9 Bottom Sheet for selecting a daily timer duration (`HH : MM`) with snapping wheel drums,
 * precision toggle (5m vs 1m), quick capsule presets, and floating `Cancel | Apply` pill bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OneUiDurationPickerSheet(
    currentMinutes: Long,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit,
    title: String? = null
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetBg = MaterialTheme.colorScheme.surfaceContainerLow

    var fineStep by remember { mutableStateOf(currentMinutes % 5L != 0L) }
    var hours by remember { mutableIntStateOf((currentMinutes / 60L).toInt().coerceIn(0, 12)) }
    var minutes by remember { mutableIntStateOf((currentMinutes % 60L).toInt().coerceIn(0, 59)) }

    val hourValues = remember { (0..12).toList() }
    val minuteValues = remember(fineStep) {
        if (fineStep) (0..59).toList() else (0..55 step 5).toList()
    }
    val snappedMinutes = remember(minutes, fineStep) {
        if (fineStep) minutes.coerceIn(0, 59)
        else ((minutes / 5) * 5).coerceIn(0, 55)
    }
    val totalMin = (hours * 60 + snappedMinutes).toLong().coerceAtLeast(0L)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = title ?: if (isFa) "تعیین سقف مصرف روزانه" else "Daily limit",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary
            )

            // Live duration badge
            Surface(
                shape = CircleShape,
                color = tokens.primary.copy(alpha = 0.12f)
            ) {
                Text(
                    text = if (totalMin == 0L) {
                        if (isFa) "مسدودسازی فوری (۰ دقیقه)" else "Instant block (0 min)"
                    } else {
                        if (isFa) "${formatDuration(totalMin, strings)} در روز"
                        else "${formatDuration(totalMin, strings)} per day"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = tokens.primary,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                )
            }

            // Dual wheel drum container with One UI 9 center capsule highlight
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                // Center selection pill band
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                        .height(52.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                )

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        OneUiWheelPicker(
                            values = hourValues,
                            selectedValue = hours,
                            onValueSelected = { hours = it },
                            unitLabel = if (isFa) "ساعت" else "Hours",
                            fadeColor = sheetBg,
                            testTagPrefix = "duration_hour",
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = ":",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary,
                            modifier = Modifier.padding(top = 22.dp, start = 4.dp, end = 4.dp)
                        )
                        OneUiWheelPicker(
                            values = minuteValues,
                            selectedValue = snappedMinutes,
                            onValueSelected = { minutes = it },
                            unitLabel = if (isFa) "دقیقه" else "Min",
                            fadeColor = sheetBg,
                            testTagPrefix = "duration_minute",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Quick presets + 1m/5m step toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0L, 15L, 30L, 60L, 120L, 180L).forEach { preset ->
                    val active = totalMin == preset
                    val label = when {
                        preset == 0L -> if (isFa) "۰" else "0m"
                        preset < 60L -> if (isFa) "${preset}د" else "${preset}m"
                        else -> if (isFa) "${preset / 60}س" else "${preset / 60}h"
                    }
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            hours = (preset / 60L).toInt().coerceIn(0, 12)
                            minutes = (preset % 60L).toInt().coerceIn(0, 59)
                        },
                        shape = CircleShape,
                        color = if (active) tokens.primary else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("duration_preset_$preset")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else tokens.textPrimary
                            )
                        }
                    }
                }

                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        fineStep = !fineStep
                        if (!fineStep) minutes = (minutes / 5) * 5
                    },
                    shape = CircleShape,
                    color = if (fineStep) tokens.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
                    border = if (fineStep) BorderStroke(1.dp, tokens.primary.copy(alpha = 0.35f)) else null,
                    modifier = Modifier.height(48.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    ) {
                        Text(
                            text = if (fineStep) (if (isFa) "گام ۱ دقیقه" else "1m step") else (if (isFa) "گام ۵ دقیقه" else "5m step"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (fineStep) tokens.primary else tokens.textSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            OneUiActionPillBar(
                cancelLabel = if (isFa) "انصراف" else "Cancel",
                confirmLabel = if (isFa) "اعمال" else "Apply",
                onCancel = onDismiss,
                onConfirm = { onSave(totalMin) },
                confirmTag = "duration_picker_apply"
            )
        }
    }
}

/**
 * One UI 9 Bottom Sheet for selecting a Start/End time window (`HH : MM`), optional circular
 * days-of-week selector, quick presets, live total duration summary, and floating pill actions.
 * Used for both app timer schedules and Bedtime start/end configuration.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OneUiTimeRangeSheet(
    title: String,
    initialStartMin: Int,
    initialEndMin: Int,
    presets: List<TimeRangePreset> = emptyList(),
    showDaysSelector: Boolean = false,
    initialDaysMask: Int = 127,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (startMin: Int, endMin: Int, daysMask: Int) -> Unit
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val reduceMotion = LocalReduceMotion.current
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetBg = MaterialTheme.colorScheme.surfaceContainerLow

    var editingStart by remember { mutableStateOf(true) }
    var startMin by remember(initialStartMin) { mutableIntStateOf(initialStartMin.coerceIn(0, 1439)) }
    var endMin by remember(initialEndMin) { mutableIntStateOf(initialEndMin.coerceIn(0, 1439)) }
    var daysMask by remember(initialDaysMask) { mutableIntStateOf(if (initialDaysMask == 0) 127 else initialDaysMask) }

    val activeMin = if (editingStart) startMin else endMin
    val activeHour = (activeMin / 60).coerceIn(0, 23)
    val activeMinute = (activeMin % 60).coerceIn(0, 59)

    val hoursList = remember { (0..23).toList() }
    val minutesList = remember { (0..59).toList() }
    val durationMin = remember(startMin, endMin) { calculateRangeDurationMinutes(startMin, endMin) }

    val dayLabels = remember(isFa) {
        if (isFa) listOf("ی", "د", "س", "چ", "پ", "ج", "ش")
        else listOf("S", "M", "T", "W", "T", "F", "S")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
                if (onDelete != null) {
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_schedule_button")) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = if (isFa) "حذف" else "Delete",
                            tint = tokens.danger
                        )
                    }
                }
            }

            // Dual Start / End selectable pill cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RangeEndpointCard(
                    label = if (isFa) "شروع" else "Start",
                    minutesOfDay = startMin,
                    selected = editingStart,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        editingStart = true
                    },
                    tag = "range_select_start",
                    modifier = Modifier.weight(1f)
                )
                RangeEndpointCard(
                    label = if (isFa) "پایان" else "End",
                    minutesOfDay = endMin,
                    selected = !editingStart,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        editingStart = false
                    },
                    tag = "range_select_end",
                    modifier = Modifier.weight(1f)
                )
            }

            // Live duration badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = tokens.primary.copy(alpha = 0.10f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = tokens.primary, modifier = Modifier.size(15.dp))
                        Text(
                            text = if (isFa) "مدت: ${formatDuration(durationMin.toLong(), strings)}"
                            else "Duration: ${formatDuration(durationMin.toLong(), strings)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.primary
                        )
                    }
                }
            }

            // 24h HH : MM snapping wheel drum
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                )

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        OneUiWheelPicker(
                            values = hoursList,
                            selectedValue = activeHour,
                            onValueSelected = { h ->
                                val updated = (h * 60 + activeMinute).coerceIn(0, 1439)
                                if (editingStart) startMin = updated else endMin = updated
                            },
                            fadeColor = sheetBg,
                            testTagPrefix = "range_hour",
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = ":",
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                        OneUiWheelPicker(
                            values = minutesList,
                            selectedValue = activeMinute,
                            onValueSelected = { m ->
                                val updated = (activeHour * 60 + m).coerceIn(0, 1439)
                                if (editingStart) startMin = updated else endMin = updated
                            },
                            fadeColor = sheetBg,
                            testTagPrefix = "range_minute",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Optional presets row
            if (presets.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { preset ->
                        val active = startMin == preset.startMin && endMin == preset.endMin
                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                startMin = preset.startMin
                                endMin = preset.endMin
                            },
                            shape = CircleShape,
                            color = if (active) tokens.primary else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else tokens.textPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Optional animated circular day-of-week selector
            if (showDaysSelector) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    dayLabels.forEachIndexed { idx, label ->
                        val bit = 1 shl idx
                        val selected = (daysMask and bit) != 0
                        val bg by animateColorAsState(
                            targetValue = if (selected) tokens.primary else MaterialTheme.colorScheme.surfaceContainer,
                            animationSpec = FocusMotion.fastTween(reduceMotion),
                            label = "day_chip_bg"
                        )
                        val fg by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textPrimary,
                            animationSpec = FocusMotion.fastTween(reduceMotion),
                            label = "day_chip_fg"
                        )
                        val scale by animateFloatAsState(
                            targetValue = if (selected) 1.04f else 0.96f,
                            animationSpec = FocusMotion.expressiveSpring(reduceMotion),
                            label = "day_chip_scale"
                        )
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val next = daysMask xor bit
                                    if (next != 0) daysMask = next
                                }
                                .testTag("schedule_day_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                    }
                                    .clip(CircleShape)
                                    .background(bg),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = fg,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }

            OneUiActionPillBar(
                cancelLabel = if (isFa) "انصراف" else "Cancel",
                confirmLabel = if (isFa) "ذخیره" else "Save",
                onCancel = onDismiss,
                onConfirm = { onSave(startMin, endMin, daysMask) },
                confirmTag = "save_schedule_button"
            )
        }
    }
}

@Composable
private fun RangeEndpointCard(
    label: String,
    minutesOfDay: Int,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val reduceMotion = LocalReduceMotion.current
    val bg by animateColorAsState(
        targetValue = if (selected) tokens.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = FocusMotion.fastTween(reduceMotion),
        label = "endpoint_bg"
    )
    val h = (minutesOfDay / 60).coerceIn(0, 23)
    val m = (minutesOfDay % 60).coerceIn(0, 59)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(FocusRadius.xl),
        color = bg,
        border = if (selected) BorderStroke(1.5.dp, tokens.primary) else BorderStroke(1.dp, Color.Transparent),
        modifier = modifier.testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) tokens.primary else tokens.textSecondary
            )
            Text(
                text = "%02d:%02d".format(h, m),
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary
            )
        }
    }
}

@Composable
private fun OneUiActionPillBar(
    cancelLabel: String,
    confirmLabel: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    confirmTag: String
) {
    val tokens = LocalGlassTokens.current
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .widthIn(min = 240.dp, max = 340.dp)
                .fillMaxWidth()
                .height(54.dp)
                .shadow(
                    elevation = 6.dp,
                    shape = CircleShape,
                    ambientColor = Color(0xFF111827).copy(alpha = 0.08f),
                    spotColor = Color(0xFF111827).copy(alpha = 0.12f)
                )
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("oneui_picker_cancel")
                ) {
                    Text(
                        text = cancelLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                }
                VerticalDivider(
                    modifier = Modifier.height(22.dp),
                    color = tokens.divider
                )
                TextButton(
                    onClick = onConfirm,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag(confirmTag)
                ) {
                    Text(
                        text = confirmLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primary
                    )
                }
            }
        }
    }
}
