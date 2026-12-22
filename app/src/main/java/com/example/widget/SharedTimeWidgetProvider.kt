package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.WidgetSnapshotStore
import com.example.data.model.CrossDeviceEngine

/**
 * Native zero-dependency RemoteViews AppWidget supporting Small and Medium layouts.
 * Reads the shared cached snapshot written on meaningful balance/session/sync transitions.
 * Never performs 1-second background polling or wakes the CPU unnecessarily.
 */
class SharedTimeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { widgetId ->
            updateWidget(context, appWidgetManager, widgetId)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        updateWidget(context, appWidgetManager, appWidgetId)
    }

    companion object {
        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val snap = WidgetSnapshotStore.read(context)
            val now = System.currentTimeMillis()
            val isStale = snap.isStale(now)
            val isFa = snap.isFa
            val opts = manager.getAppWidgetOptions(widgetId)
            val minWidthDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180) ?: 180
            val isMedium = minWidthDp >= 200

            val views = RemoteViews(
                context.packageName,
                if (isMedium) R.layout.widget_shared_time_medium else R.layout.widget_shared_time_small
            )

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                widgetId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            val hrs = snap.remainingSharedMinutes / 60L
            val mins = snap.remainingSharedMinutes % 60L
            val balanceText = if (hrs > 0L) {
                if (isFa) "${hrs}س ${mins}د" else "${hrs}h ${mins}m"
            } else {
                if (isFa) "$mins دقیقه" else "${mins}m"
            }
            views.setTextViewText(R.id.widget_balance, balanceText)
            views.setTextViewText(
                R.id.widget_title,
                if (isFa) "زمان مشترک" else "Shared Time"
            )

            val statusText = when {
                isStale -> if (isFa) "قدیمی • همگام نشده" else "Stale • Offline"
                snap.isFocusActive -> if (isFa) "تمرکز فعال" else "Focus active"
                snap.isPaused -> if (isFa) "متوقف" else "Paused"
                else -> if (isFa) "همگام" else "Synced"
            }
            views.setTextViewText(R.id.widget_status, statusText)

            if (isMedium) {
                val age = CrossDeviceEngine.formatRelativeLastSeen(snap.lastSyncEpochMs, now, isFa)
                val devicesLabel = if (isFa) "${snap.activeDeviceCount} دستگاه" else "${snap.activeDeviceCount} devices"
                views.setTextViewText(R.id.widget_meta, "$devicesLabel • $age")
                views.setViewVisibility(R.id.widget_stale_badge, if (isStale) View.VISIBLE else View.GONE)
                views.setTextViewText(R.id.widget_stale_badge, if (isFa) "قدیمی" else "STALE")
                val progress = ((snap.remainingSharedMinutes * 100L) / snap.dailyGoalMinutes.coerceAtLeast(1L)).toInt().coerceIn(0, 100)
                views.setProgressBar(R.id.widget_progress, 100, progress, false)
            }

            manager.updateAppWidget(widgetId, views)
        }
    }
}
