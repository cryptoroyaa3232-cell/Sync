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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
                    val prefs = LocalPreferencesStore(appContext)
                    val deviceId = prefs.getOrCreateDeviceId()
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
                            prefs.recordClockAnchor(nowWall, nowElapsed)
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
                            prefs.recordClockAnchor(nowWall, nowElapsed)
                        }
                    }
                }
            } catch (_: Throwable) {
                // Swallow unexpected OEM/background errors to prevent boot/time broadcast crashes
            } finally {
                pendingResult.finish()
            }
        }
    }
}
