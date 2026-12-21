package com.example.enforcement

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.ExtensionQuotaStore
import com.example.data.local.FocusSyncDatabase
import com.example.data.local.LocalPreferencesStore
import com.example.data.local.PendingOverrideEntity
import com.example.data.model.AppLanguage
import com.example.data.model.ExtensionQuotaManager
import com.example.data.model.ExtensionTier
import com.example.data.model.GrantExtensionResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Handles inline quick early-extension actions directly from pre-limit notifications
 * (+5 min / +10 min) without forcing the user out of their current app.
 */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_EARLY_EXTEND) return
        val pending = goAsync()
        val appContext = context.applicationContext
        val packageId = intent.getStringExtra(EXTRA_PACKAGE_ID).orEmpty()
        val appLabel = intent.getStringExtra(EXTRA_APP_LABEL).orEmpty().ifBlank { packageId.substringAfterLast('.') }
        val tier = ExtensionTier.fromRaw(intent.getStringExtra(EXTRA_TIER_NAME)) ?: ExtensionTier.MIN_5
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 5001)
        val remainingMinutes = intent.getLongExtra(EXTRA_REMAINING_MINUTES, 0L).coerceAtLeast(0L)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(8_000L) {
                    if (packageId.isBlank()) return@withTimeoutOrNull
                    val prefsStore = LocalPreferencesStore(appContext)
                    val quotaStore = ExtensionQuotaStore(appContext)
                    val db = FocusSyncDatabase.getInstance(appContext)
                    val prefs = prefsStore.preferencesFlow.first()
                    val isFa = prefs.language == AppLanguage.FA
                    val now = System.currentTimeMillis()

                    val result = quotaStore.tryGrantExtension(
                        packageId = packageId,
                        tier = tier,
                        reason = if (isFa) "تمدید زودهنگام از اعلان" else "Early notification extension",
                        nowWallMs = now,
                        baseOffsetMinutes = remainingMinutes
                    )

                    when (result) {
                        is GrantExtensionResult.Success -> {
                            db.overrideDao().insert(
                                PendingOverrideEntity(
                                    packageId = packageId,
                                    durationMinutes = tier.durationMinutes,
                                    reason = if (isFa) "تمدید زودهنگام (${tier.labelFa})" else "Early extension (${tier.labelEn})",
                                    deviceId = prefs.deviceId.ifBlank { "local" },
                                    createdAtEpochMs = now
                                )
                            )
                            EnforcementScheduler.scheduleExtensionExpiry(
                                appContext,
                                packageId,
                                result.extension.expiresAtEpochMs
                            )
                            OverlayShieldController.dismiss()
                            AppBlockingService.refreshIfRunning(appContext)

                            val totalLeftMin = ((result.extension.expiresAtEpochMs - now) / 60_000L).coerceAtLeast(1L)
                            val weekKey = ExtensionQuotaManager.currentWeekKey(now)
                            val weeklyLeft = result.updatedState.remainingFor(tier, weekKey)

                            NotificationHelper.updateNotificationResult(
                                context = appContext,
                                notificationId = notificationId,
                                title = if (isFa) {
                                    "${tier.labelFa} به زمان $appLabel اضافه شد"
                                } else {
                                    "Added ${tier.labelEn} to $appLabel"
                                },
                                body = if (isFa) {
                                    "مجموع زمان باقی‌مانده: $totalLeftMin دقیقه • سهمیه هفتگی ${tier.labelFa}: $weeklyLeft مورد باقی‌مانده"
                                } else {
                                    "Total time left: $totalLeftMin min • Weekly ${tier.labelEn} quota left: $weeklyLeft"
                                }
                            )
                        }
                        GrantExtensionResult.AlreadyUsedToday -> {
                            NotificationHelper.updateNotificationResult(
                                context = appContext,
                                notificationId = notificationId,
                                title = if (isFa) "امکان تمدید مجدد امروز نیست" else "Already extended today",
                                body = if (isFa) {
                                    "سهمیه تمدید یک‌باره امروز برای $appLabel قبلاً استفاده شده است."
                                } else {
                                    "Today's one-time extension was already used for $appLabel."
                                }
                            )
                        }
                        GrantExtensionResult.WeeklyQuotaExhausted -> {
                            NotificationHelper.updateNotificationResult(
                                context = appContext,
                                notificationId = notificationId,
                                title = if (isFa) "سهمیه هفتگی تمام شده" else "Weekly quota exhausted",
                                body = if (isFa) {
                                    "سهمیه هفتگی ${tier.labelFa} به پایان رسیده؛ می‌توانید گزینه دیگری انتخاب کنید."
                                } else {
                                    "No weekly ${tier.labelEn} extensions left. Choose another tier inside Focus."
                                }
                            )
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_EARLY_EXTEND = "com.example.focussync.ACTION_EARLY_EXTEND"
        const val EXTRA_PACKAGE_ID = "extra_package_id"
        const val EXTRA_APP_LABEL = "extra_app_label"
        const val EXTRA_TIER_NAME = "extra_tier_name"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_REMAINING_MINUTES = "extra_remaining_minutes"
    }
}
