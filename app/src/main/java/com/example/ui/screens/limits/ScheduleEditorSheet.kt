package com.example.ui.screens.limits

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.example.data.model.AppLanguage
import com.example.data.model.TimerSchedule
import com.example.ui.components.OneUiTimeRangeSheet
import com.example.ui.components.TimeRangePreset
import com.example.ui.theme.LocalAppLanguage

/**
 * One UI 9-style Schedule Editor delegating to [OneUiTimeRangeSheet] for smooth 120fps
 * wheel selection, dual Start/End cards, live duration summary, presets, and animated day chips.
 */
@Composable
fun ScheduleEditorSheet(
    initialSchedule: TimerSchedule?,
    onDismiss: () -> Unit,
    onSave: (TimerSchedule) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val presets = remember(isFa) {
        listOf(
            TimeRangePreset(if (isFa) "کاری" else "Work", 9 * 60, 17 * 60),
            TimeRangePreset(if (isFa) "مطالعه" else "Study", 16 * 60, 21 * 60),
            TimeRangePreset(if (isFa) "شبانه" else "Night", 22 * 60, 7 * 60),
            TimeRangePreset(if (isFa) "تمام روز" else "All day", 0, 1439)
        )
    }

    OneUiTimeRangeSheet(
        title = if (isFa) {
            if (initialSchedule == null) "افزودن برنامه زمانی" else "ویرایش برنامه زمانی"
        } else {
            if (initialSchedule == null) "Add schedule" else "Edit schedule"
        },
        initialStartMin = initialSchedule?.startMin ?: (9 * 60),
        initialEndMin = initialSchedule?.endMin ?: (22 * 60),
        presets = presets,
        showDaysSelector = true,
        initialDaysMask = initialSchedule?.daysMask ?: 127,
        onDelete = onDelete,
        onDismiss = onDismiss,
        onSave = { startMin, endMin, daysMask ->
            onSave(
                TimerSchedule(
                    id = initialSchedule?.id ?: "sch_${System.currentTimeMillis()}",
                    startMin = startMin.coerceIn(0, 1439),
                    endMin = endMin.coerceIn(0, 1439),
                    daysMask = if (daysMask == 0) 127 else daysMask,
                    enabled = true
                )
            )
        }
    )
}
