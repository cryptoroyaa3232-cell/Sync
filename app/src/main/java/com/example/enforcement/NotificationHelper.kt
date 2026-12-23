package com.example.enforcement

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.BlockReason
import com.example.data.model.ExtensionTier

object NotificationHelper {
    const val CHANNEL_CRITICAL = "focussync_critical"
    const val CHANNEL_QUOTA = "focussync_quota"
    const val CHANNEL_FOCUS = "focussync_focus"
    const val CHANNEL_PROTECTION = "focussync_protection"

    const val ID_PROTECTION_SERVICE = 3001
    const val ID_FOCUS_DONE = 3002
    const val ID_BEDTIME_ALERT = 3003
    const val ID_EXTENSION_EXPIRED = 3004
    const val ID_REMOTE_COMMAND = 3005

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channels = listOf(
                NotificationChannel(
                    CHANNEL_CRITICAL,
                    "Security & Lock Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Tamper alerts, lock shield fallback, remote commands, and permission warnings" },
                NotificationChannel(
                    CHANNEL_QUOTA,
                    "Quota & Early Extension Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Actionable pre-limit warnings with quick extension buttons, cooldowns, bedtime, and breaks" },
                NotificationChannel(
                    CHANNEL_FOCUS,
                    "Focus Sessions",
                    NotificationManager.IMPORTANCE_LOW
                ).apply { description = "Active focus countdown and completion alerts" },
                NotificationChannel(
                    CHANNEL_PROTECTION,
                    "Active App Protection",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows while Focus monitors app limits in the background"
                    setShowBadge(false)
                }
            )
            channels.forEach { manager.createNotificationChannel(it) }
        }
    }


    fun buildProtectionNotification(context: Context, title: String, body: String): Notification {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_PROTECTION)
            .setSmallIcon(R.drawable.ic_sync_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pi)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    fun showAlert(context: Context, channelId: String, notificationId: Int, title: String, body: String) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_sync_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(
                if (channelId == CHANNEL_CRITICAL) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission may be revoked after the explicit runtime check.
        }
    }

    /**
     * Rich actionable pre-limit warning (e.g. 10, 5, 1 minute left) featuring a visual usage bar
     * and direct early-extension buttons (+5 min, +10 min, More options) right inside the shade.
     */
    fun showPreLimitNotification(
        context: Context,
        notificationId: Int,
        packageId: String,
        appLabel: String,
        remainingMinutes: Long,
        usedMinutesToday: Long,
        limitMinutesToday: Long,
        isStrictLocked: Boolean,
        isFa: Boolean
    ) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        val title = if (isFa) {
            "$remainingMinutes دقیقه تا قفل شدن $appLabel"
        } else {
            "$remainingMinutes min left for $appLabel"
        }
        val body = when {
            isStrictLocked -> if (isFa) {
                "قفل سخت‌گیرانه فعال است • مصرف امروز: $usedMinutesToday از $limitMinutesToday دقیقه"
            } else {
                "Strict lock enabled • Used $usedMinutesToday of $limitMinutesToday min today"
            }
            limitMinutesToday > 0L -> if (isFa) {
                "مصرف: $usedMinutesToday از $limitMinutesToday دقیقه • می‌توانید همین الان زمان بیشتری بگیرید."
            } else {
                "Used $usedMinutesToday/$limitMinutesToday min • Extend early below without leaving the app."
            }
            else -> if (isFa) {
                "می‌توانید قبل از اتمام زمان از دکمه‌های زیر تمدید کنید."
            } else {
                "Tap below to add extra time early from your weekly quota."
            }
        }

        val moreIntent = Intent(context, BlockShieldActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(BlockShieldActivity.EXTRA_PACKAGE_ID, packageId)
            putExtra(BlockShieldActivity.EXTRA_APP_LABEL, appLabel)
            putExtra(BlockShieldActivity.EXTRA_BLOCK_REASON, BlockReason.DAILY_LIMIT.name)
            putExtra(BlockShieldActivity.EXTRA_USED_MINUTES, usedMinutesToday)
            putExtra(BlockShieldActivity.EXTRA_LIMIT_MINUTES, limitMinutesToday)
            putExtra(BlockShieldActivity.EXTRA_STRICT_LOCKED, isStrictLocked)
            putExtra(BlockShieldActivity.EXTRA_OPEN_EXTENSIONS, !isStrictLocked)
        }
        val morePi = PendingIntent.getActivity(
            context,
            notificationId + 17,
            moreIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_QUOTA)
            .setSmallIcon(R.drawable.ic_sync_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(morePi)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)

        if (limitMinutesToday > 0L) {
            val safeMax = limitMinutesToday.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
            val safeUsed = usedMinutesToday.coerceIn(0L, safeMax.toLong()).toInt()
            builder.setProgress(safeMax, safeUsed, false)
        }

        if (!isStrictLocked) {
            val ext5Pi = buildQuickExtendPendingIntent(
                context = context,
                requestCode = notificationId + 101,
                notificationId = notificationId,
                packageId = packageId,
                appLabel = appLabel,
                tier = ExtensionTier.MIN_5,
                remainingMinutes = remainingMinutes
            )
            val ext10Pi = buildQuickExtendPendingIntent(
                context = context,
                requestCode = notificationId + 202,
                notificationId = notificationId,
                packageId = packageId,
                appLabel = appLabel,
                tier = ExtensionTier.MIN_10,
                remainingMinutes = remainingMinutes
            )
            builder.addAction(
                0,
                if (isFa) "+۵ دقیقه" else "+5 min",
                ext5Pi
            )
            builder.addAction(
                0,
                if (isFa) "+۱۰ دقیقه" else "+10 min",
                ext10Pi
            )
            builder.addAction(
                0,
                if (isFa) "گزینه‌های بیشتر" else "More",
                morePi
            )
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission may be revoked after the explicit runtime check.
        }
    }

    private fun buildQuickExtendPendingIntent(
        context: Context,
        requestCode: Int,
        notificationId: Int,
        packageId: String,
        appLabel: String,
        tier: ExtensionTier,
        remainingMinutes: Long
    ): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_EARLY_EXTEND
            putExtra(NotificationActionReceiver.EXTRA_PACKAGE_ID, packageId)
            putExtra(NotificationActionReceiver.EXTRA_APP_LABEL, appLabel)
            putExtra(NotificationActionReceiver.EXTRA_TIER_NAME, tier.name)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(NotificationActionReceiver.EXTRA_REMAINING_MINUTES, remainingMinutes)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Replaces an actionable pre-limit notification in-place after an inline quick extension action.
     */
    fun updateNotificationResult(
        context: Context,
        notificationId: Int,
        title: String,
        body: String
    ) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_QUOTA)
            .setSmallIcon(R.drawable.ic_sync_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission may be revoked after the explicit runtime check.
        }
    }

    /**
     * High-priority fallback notification with full-screen intent to display [BlockShieldActivity]
     * reliably when background activity launches are restricted and Overlay permission is off.
     */
    fun showShieldFallbackNotification(
        context: Context,
        packageId: String,
        appLabel: String,
        reason: BlockReason,
        isStrictLocked: Boolean,
        isFa: Boolean,
        usedMinutesToday: Long,
        limitMinutesToday: Long
    ) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        val shieldIntent = Intent(context, BlockShieldActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
            putExtra(BlockShieldActivity.EXTRA_PACKAGE_ID, packageId)
            putExtra(BlockShieldActivity.EXTRA_APP_LABEL, appLabel)
            putExtra(BlockShieldActivity.EXTRA_BLOCK_REASON, reason.name)
            putExtra(BlockShieldActivity.EXTRA_USED_MINUTES, usedMinutesToday)
            putExtra(BlockShieldActivity.EXTRA_LIMIT_MINUTES, limitMinutesToday)
            putExtra(BlockShieldActivity.EXTRA_STRICT_LOCKED, isStrictLocked)
        }
        val notifId = 7000 + (packageId.hashCode() and 0x3FF)
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            shieldIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (isFa) "زمان مجاز $appLabel تمام شد" else "$appLabel limit reached"
        val body = if (isFa) {
            "برای باز کردن صفحه قفل یا انتخاب تمدید ضربه بزنید."
        } else {
            "Tap to open the lock shield or choose an extension."
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_CRITICAL)
            .setSmallIcon(R.drawable.ic_sync_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (_: SecurityException) {
            // Permission may be revoked after the explicit runtime check.
        }
    }
}
