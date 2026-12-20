package com.example.enforcement

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R

object NotificationHelper {
    const val CHANNEL_CRITICAL = "focussync_critical"
    const val CHANNEL_QUOTA = "focussync_quota"
    const val CHANNEL_FOCUS = "focussync_focus"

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
                ).apply { description = "Near-limit warnings and break reminders" },
                NotificationChannel(
                    CHANNEL_FOCUS,
                    "Focus Sessions",
                    NotificationManager.IMPORTANCE_LOW
                ).apply { description = "Active focus countdown and completion alerts" }
            )
            channels.forEach { manager.createNotificationChannel(it) }
        }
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
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setPriority(
                if (channelId == CHANNEL_CRITICAL) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(notificationId, notification) }
    }
}
