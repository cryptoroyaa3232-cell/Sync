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
                    "Security & Sync Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Tamper alerts, remote commands, and permission warnings" },
                NotificationChannel(
                    CHANNEL_QUOTA,
                    "Quota & Break Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Near-limit warnings, cooldowns, bedtime, and break reminders" },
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
            .setSmallIcon(R.mipmap.ic_launcher_round)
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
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
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(
                if (channelId == CHANNEL_CRITICAL) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(notificationId, notification) }
    }
}
