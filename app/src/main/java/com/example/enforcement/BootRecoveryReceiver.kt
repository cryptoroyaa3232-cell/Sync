package com.example.enforcement

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.example.data.local.FocusSyncDatabase
import com.example.data.local.LocalPreferencesStore
import com.example.data.local.LocalTamperEntity
import com.example.data.model.TamperEventType
import com.example.data.model.TamperSeverity
import com.example.data.model.FocusSessionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class BootRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(8_500L) {
                    val appContext = context.applicationContext
                    val db = FocusSyncDatabase.getInstance(appContext)
                    val prefsStore = LocalPreferencesStore(appContext)
                    val prefs = prefsStore.preferencesFlow.first()
                    val deviceId = prefsStore.getOrCreateDeviceId()
                    val nowWall = System.currentTimeMillis()
                    val nowElapsed = SystemClock.elapsedRealtime()
                    when (action) {
                        Intent.ACTION_BOOT_COMPLETED -> {
                            db.tamperDao().insert(
                                LocalTamperEntity(
                                    eventType = TamperEventType.REBOOT_RECOVERY.name,
                                    deviceId = deviceId,
                                    detail = "Device restarted; offline policies restored and clock anchor refreshed.",
                                    severity = TamperSeverity.INFO.name,
                                    createdAtEpochMs = nowWall
                                )
                            )
                            prefsStore.recordClockAnchor(nowWall, nowElapsed)
                        }
                        Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                            db.tamperDao().insert(
                                LocalTamperEntity(
                                    eventType = TamperEventType.CLOCK_DRIFT.name,
                                    deviceId = deviceId,
                                    detail = "System clock or timezone changed ($action).",
                                    severity = TamperSeverity.WARNING.name,
                                    createdAtEpochMs = nowWall
                                )
                            )
                            prefsStore.recordClockAnchor(nowWall, nowElapsed)
                        }
                    }

                    // Restore bedtime DND schedules, active focus end alarm, and background monitor
                    EnforcementScheduler.scheduleBedtimeAlarms(
                        appContext,
                        prefs.bedtimeEnabled,
                        prefs.bedtimeStartMin,
                        prefs.bedtimeEndMin
                    )
                    val activeFocus = db.focusSessionDao().observeAll().first()
                        .firstOrNull { it.status == FocusSessionStatus.ACTIVE.name }
                    if (activeFocus != null && activeFocus.endsAtEpochMs > nowWall) {
                        EnforcementScheduler.scheduleFocusEnd(appContext, activeFocus.sessionId, activeFocus.endsAtEpochMs)
                    }
                    AppBlockingService.startIfPermitted(appContext)
                }
            } catch (_: Throwable) {
                // Swallow unexpected OEM/background errors to prevent boot/time broadcast crashes
            } finally {
                pendingResult.finish()
            }
        }
    }
}
