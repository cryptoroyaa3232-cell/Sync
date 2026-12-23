package com.example.data.local

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.example.widget.SharedTimeWidgetProvider

/**
 * Lightweight SharedPreferences snapshot read by the native RemoteViews AppWidget
 * and Quick Settings TileService. Updated strictly on meaningful state transitions
 * (never polled every second) to protect battery life.
 */
data class WidgetCachedSnapshot(
    val remainingSharedMinutes: Long = 0L,
    val dailyGoalMinutes: Long = 180L,
    val isFocusActive: Boolean = false,
    val isPaused: Boolean = false,
    val activeDeviceCount: Int = 1,
    val lastSyncEpochMs: Long = 0L,
    val isFa: Boolean = true
) {
    fun isStale(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        if (lastSyncEpochMs <= 0L) return true
        return (nowEpochMs - lastSyncEpochMs) > STALE_THRESHOLD_MS
    }

    companion object {
        const val STALE_THRESHOLD_MS: Long = 20L * 60_000L
    }
}

object WidgetSnapshotStore {
    private const val PREFS_NAME = "sync_widget_snapshot"
    private const val KEY_REMAINING = "remaining_min"
    private const val KEY_GOAL = "goal_min"
    private const val KEY_FOCUS_ACTIVE = "focus_active"
    private const val KEY_PAUSED = "paused"
    private const val KEY_DEVICES = "devices"
    private const val KEY_LAST_SYNC = "last_sync_ms"
    private const val KEY_IS_FA = "is_fa"

    fun writeAndRefresh(context: Context, snapshot: WidgetCachedSnapshot) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rem = snapshot.remainingSharedMinutes.coerceAtLeast(0L)
        val goal = snapshot.dailyGoalMinutes.coerceAtLeast(1L)
        val devices = snapshot.activeDeviceCount.coerceAtLeast(0)
        val syncMs = snapshot.lastSyncEpochMs.coerceAtLeast(0L)
        val prevSyncMs = prefs.getLong(KEY_LAST_SYNC, -1L)
        val unchangedCore = prefs.getLong(KEY_REMAINING, -1L) == rem &&
            prefs.getLong(KEY_GOAL, -1L) == goal &&
            prefs.getBoolean(KEY_FOCUS_ACTIVE, false) == snapshot.isFocusActive &&
            prefs.getBoolean(KEY_PAUSED, false) == snapshot.isPaused &&
            prefs.getInt(KEY_DEVICES, -1) == devices &&
            prefs.getBoolean(KEY_IS_FA, !snapshot.isFa) == snapshot.isFa
        if (unchangedCore && prevSyncMs >= 0L && kotlin.math.abs(syncMs - prevSyncMs) < 60_000L) {
            return
        }
        prefs.edit()
            .putLong(KEY_REMAINING, rem)
            .putLong(KEY_GOAL, goal)
            .putBoolean(KEY_FOCUS_ACTIVE, snapshot.isFocusActive)
            .putBoolean(KEY_PAUSED, snapshot.isPaused)
            .putInt(KEY_DEVICES, devices)
            .putLong(KEY_LAST_SYNC, syncMs)
            .putBoolean(KEY_IS_FA, snapshot.isFa)
            .apply()
        notifyWidgets(appCtx)
    }

    fun read(context: Context): WidgetCachedSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return WidgetCachedSnapshot(
            remainingSharedMinutes = prefs.getLong(KEY_REMAINING, 0L),
            dailyGoalMinutes = prefs.getLong(KEY_GOAL, 180L),
            isFocusActive = prefs.getBoolean(KEY_FOCUS_ACTIVE, false),
            isPaused = prefs.getBoolean(KEY_PAUSED, false),
            activeDeviceCount = prefs.getInt(KEY_DEVICES, 1),
            lastSyncEpochMs = prefs.getLong(KEY_LAST_SYNC, 0L),
            isFa = prefs.getBoolean(KEY_IS_FA, LocalPreferencesStore.readCachedIsFa(context))
        )
    }

    fun notifyWidgets(context: Context) {
        val appCtx = context.applicationContext
        runCatching {
            val mgr = AppWidgetManager.getInstance(appCtx)
            val component = ComponentName(appCtx, SharedTimeWidgetProvider::class.java)
            val ids = mgr.getAppWidgetIds(component)
            if (ids.isNotEmpty()) {
                val intent = Intent(appCtx, SharedTimeWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                appCtx.sendBroadcast(intent)
            }
        }
    }
}
