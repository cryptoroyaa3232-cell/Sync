package com.example.enforcement

import android.app.NotificationManager
import android.content.Context
import com.example.data.local.LocalPreferencesStore
import kotlinx.coroutines.flow.first

/**
 * Safely toggles Android Do Not Disturb (DND) during scheduled Bedtime windows
 * and restores the user's exact previous interruption filter when Bedtime ends.
 */
object DndController {

    suspend fun syncBedtimeDnd(context: Context, isInBedtime: Boolean) {
        val appContext = context.applicationContext
        val prefsStore = LocalPreferencesStore(appContext)
        val prefs = prefsStore.preferencesFlow.first()
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (!nm.isNotificationPolicyAccessGranted) {
            if (prefs.bedtimeDndApplied) {
                prefsStore.setBedtimeDndState(applied = false, previousFilter = -1)
            }
            return
        }

        val shouldApply = prefs.bedtimeEnabled && prefs.bedtimeDndEnabled && isInBedtime
        if (shouldApply && !prefs.bedtimeDndApplied) {
            val prev = nm.currentInterruptionFilter
            runCatching {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                prefsStore.setBedtimeDndState(applied = true, previousFilter = prev)
            }
        } else if (!shouldApply && prefs.bedtimeDndApplied) {
            val restore = if (prefs.previousDndFilter >= 0) {
                prefs.previousDndFilter
            } else {
                NotificationManager.INTERRUPTION_FILTER_ALL
            }
            runCatching {
                nm.setInterruptionFilter(restore)
                prefsStore.setBedtimeDndState(applied = false, previousFilter = -1)
            }
        }
    }
}
