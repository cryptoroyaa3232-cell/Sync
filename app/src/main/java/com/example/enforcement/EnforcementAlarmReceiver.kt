package com.example.enforcement

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.FocusSyncDatabase
import com.example.data.local.LocalPreferencesStore
import com.example.data.model.AppLanguage
import com.example.data.model.FocusSessionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Handles scheduled enforcement alarms even when the Focus app UI is closed or swiped away.
 */
class EnforcementAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(8_000L) {
                    val appContext = context.applicationContext
                    val prefsStore = LocalPreferencesStore(appContext)
                    val prefs = prefsStore.preferencesFlow.first()
                    val isFa = prefs.language == AppLanguage.FA

                    when (action) {
                        EnforcementScheduler.ACTION_FOCUS_END -> {
                            val sessionId = intent.getStringExtra(EnforcementScheduler.EXTRA_SESSION_ID).orEmpty()
                            val db = FocusSyncDatabase.getInstance(appContext)
                            val cached = if (sessionId.isNotBlank()) db.focusSessionDao().getById(sessionId) else null
                            if (cached != null && cached.status == FocusSessionStatus.ACTIVE.name) {
                                db.focusSessionDao().upsert(
                                    cached.copy(
                                        status = FocusSessionStatus.COMPLETED.name,
                                        remainingSeconds = 0L,
                                        pendingSync = true,
                                        updatedAtEpochMs = System.currentTimeMillis()
                                    )
                                )
                                prefsStore.recordCompletedFocusMinutes(cached.durationMinutes)
                            }
                            if (prefs.notificationsEnabled) {
                                NotificationHelper.showAlert(
                                    context = appContext,
                                    channelId = NotificationHelper.CHANNEL_FOCUS,
                                    notificationId = NotificationHelper.ID_FOCUS_DONE,
                                    title = if (isFa) "جلسه تمرکز به پایان رسید" else "Focus session complete",
                                    body = if (isFa) "عالی بود! محدودیت‌های تمرکز برداشته شدند." else "Great work! Focus blocks have been lifted."
                                )
                            }
                            AppBlockingService.refreshIfRunning(appContext)
                        }

                        EnforcementScheduler.ACTION_BEDTIME_START -> {
                            DndController.syncBedtimeDnd(appContext, isInBedtime = true)
                            if (prefs.notificationsEnabled && prefs.bedtimeEnabled) {
                                NotificationHelper.showAlert(
                                    context = appContext,
                                    channelId = NotificationHelper.CHANNEL_QUOTA,
                                    notificationId = NotificationHelper.ID_BEDTIME_ALERT,
                                    title = if (isFa) "زمان خواب فعال شد" else "Bedtime mode active",
                                    body = if (isFa) "اپ‌های غیرضروری تا صبح مسدود هستند." else "Non-essential apps are paused until morning."
                                )
                            }
                            EnforcementScheduler.scheduleBedtimeAlarms(
                                appContext,
                                prefs.bedtimeEnabled,
                                prefs.bedtimeStartMin,
                                prefs.bedtimeEndMin
                            )
                            AppBlockingService.refreshIfRunning(appContext)
                        }

                        EnforcementScheduler.ACTION_BEDTIME_END -> {
                            DndController.syncBedtimeDnd(appContext, isInBedtime = false)
                            EnforcementScheduler.scheduleBedtimeAlarms(
                                appContext,
                                prefs.bedtimeEnabled,
                                prefs.bedtimeStartMin,
                                prefs.bedtimeEndMin
                            )
                            AppBlockingService.refreshIfRunning(appContext)
                        }

                        EnforcementScheduler.ACTION_EXTENSION_EXPIRED -> {
                            val pkg = intent.getStringExtra(EnforcementScheduler.EXTRA_PACKAGE_ID).orEmpty()
                            if (prefs.notificationsEnabled && pkg.isNotBlank()) {
                                NotificationHelper.showAlert(
                                    context = appContext,
                                    channelId = NotificationHelper.CHANNEL_QUOTA,
                                    notificationId = NotificationHelper.ID_EXTENSION_EXPIRED,
                                    title = if (isFa) "مهلت تمدید تمام شد" else "Extension ended",
                                    body = if (isFa) "محدودیت برنامه دوباره فعال شد." else "App limit is active again."
                                )
                            }
                            AppBlockingService.startIfPermitted(appContext)
                            AppBlockingService.refreshIfRunning(appContext)
                        }
                    }
                }
            } catch (_: Throwable) {
                // Keep alarm receiver safe across OEM background restrictions
            } finally {
                pending.finish()
            }
        }
    }
}
