package com.example.ui.screens.limits

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppLanguage
import com.example.data.model.TimerSchedule
import com.example.ui.theme.LocalAppLanguage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleEditorSheet(
    initialSchedule: TimerSchedule?,
    onDismiss: () -> Unit,
    onSave: (TimerSchedule) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val isFa = LocalAppLanguage.current == AppLanguage.FA
    val haptics = LocalHapticFeedback.current

    var startMin by remember(initialSchedule) { mutableIntStateOf(initialSchedule?.startMin ?: (9 * 60)) }
    var endMin by remember(initialSchedule) { mutableIntStateOf(initialSchedule?.endMin ?: (22 * 60)) }
    var daysMask by remember(initialSchedule) { mutableIntStateOf(initialSchedule?.daysMask ?: 127) }

    val dayLabels = remember(isFa) {
        if (isFa) listOf("ی", "د", "س", "چ", "پ", "ج", "ش")
        else listOf("S", "M", "T", "W", "T", "F", "S")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = WellbeingPalette.cardSurface()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isFa) {
                        if (initialSchedule == null) "افزودن برنامه زمانی" else "ویرایش برنامه زمانی"
                    } else {
                        if (initialSchedule == null) "Add schedule" else "Edit schedule"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = WellbeingPalette.primaryText()
                )
                if (onDelete != null) {
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_schedule_button")) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = if (isFa) "حذف برنامه زمانی" else "Delete schedule",
                            tint = com.example.ui.theme.LocalGlassTokens.current.danger
                        )
                    }
                }
            }

            // Presets row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple(if (isFa) "ساعات کاری" else "Work", 9 * 60, 17 * 60),
                    Triple(if (isFa) "مطالعه" else "Study", 16 * 60, 21 * 60),
                    Triple(if (isFa) "شبانه" else "Night", 22 * 60, 7 * 60),
                    Triple(if (isFa) "تمام روز" else "All day", 0, 1439)
                ).forEach { (label, s, e) ->
                    FilterChip(
                        selected = startMin == s && endMin == e,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            startMin = s
                            endMin = e
                        },
                        label = { Text(label) }
                    )
                }
            }

            // Days of week selector
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isFa) "روزهای هفته" else "Days",
                    style = MaterialTheme.typography.labelLarge,
                    color = WellbeingPalette.secondaryText()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    dayLabels.forEachIndexed { idx, label ->
                        val bit = 1 shl idx
                        val selected = (daysMask and bit) != 0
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
                                    .clip(RoundedCornerShape(com.example.ui.theme.FocusRadius.sm))
                                    .background(
                                        if (selected) WellbeingPalette.accent()
                                        else WellbeingPalette.subtleSurface()
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) WellbeingPalette.onAccent() else WellbeingPalette.primaryText(),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = WellbeingPalette.hairlineDivider())

            // Start & End Time Steppers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TimeStepperCard(
                    label = if (isFa) "ساعت شروع" else "Start",
                    minutesOfDay = startMin,
                    onAdjust = { delta ->
                        startMin = (startMin + delta + 1440) % 1440
                    },
                    modifier = Modifier.weight(1f)
                )
                TimeStepperCard(
                    label = if (isFa) "ساعت پایان" else "End",
                    minutesOfDay = endMin,
                    onAdjust = { delta ->
                        endMin = (endMin + delta + 1440) % 1440
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.md),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(if (isFa) "انصراف" else "Cancel", color = WellbeingPalette.primaryText())
                }
                Button(
                    onClick = {
                        onSave(
                            TimerSchedule(
                                id = initialSchedule?.id ?: "sch_${System.currentTimeMillis()}",
                                startMin = startMin.coerceIn(0, 1439),
                                endMin = endMin.coerceIn(0, 1439),
                                daysMask = if (daysMask == 0) 127 else daysMask,
                                enabled = true
                            )
                        )
                    },
                    shape = RoundedCornerShape(com.example.ui.theme.FocusRadius.md),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WellbeingPalette.accent(),
                        contentColor = WellbeingPalette.onAccent()
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_schedule_button")
                ) {
                    Text(if (isFa) "ذخیره" else "Save", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun TimeStepperCard(
    label: String,
    minutesOfDay: Int,
    onAdjust: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val h = (minutesOfDay / 60).coerceIn(0, 23)
    val m = (minutesOfDay % 60).coerceIn(0, 59)
    val formatted = "%02d:%02d".format(h, m)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(com.example.ui.theme.FocusRadius.lg))
            .background(WellbeingPalette.subtleSurface())
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = WellbeingPalette.secondaryText()
        )
        Text(
            text = formatted,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = WellbeingPalette.primaryText()
        )
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onAdjust(-30) },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "-30m", tint = WellbeingPalette.primaryText())
            }
            Spacer(modifier = Modifier.width(2.dp))
            IconButton(
                onClick = { onAdjust(30) },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "+30m", tint = WellbeingPalette.primaryText())
            }
        }
    }
}
