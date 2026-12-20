package com.example.enforcement

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.FocusSyncDatabase
import com.example.data.local.LocalPreferencesStore
import com.example.data.local.LocalTamperEntity
import com.example.data.model.TamperEventType
import com.example.data.model.TamperSeverity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = FocusSyncDatabase.getInstance(context.applicationContext)
                val prefs = LocalPreferencesStore(context.applicationContext)
                val deviceId = prefs.getOrCreateDeviceId()
                when (action) {
                    Intent.ACTION_BOOT_COMPLETED -> {
                        db.tamperDao().insert(
                            LocalTamperEntity(
                                eventType = TamperEventType.REBOOT_RECOVERY.name,
                                deviceId = deviceId,
                                detail = "Device restarted; offline policies restored from local cache.",
                                severity = TamperSeverity.INFO.name,
                                createdAtEpochMs = System.currentTimeMillis()
                            )
                        )
                    }
                    Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                        db.tamperDao().insert(
                            LocalTamperEntity(
                                eventType = TamperEventType.CLOCK_DRIFT.name,
                                deviceId = deviceId,
                                detail = "System clock or timezone changed ($action).",
                                severity = TamperSeverity.WARNING.name,
                                createdAtEpochMs = System.currentTimeMillis()
                            )
                        )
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
