package com.example.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.data.local.WidgetSnapshotStore

/**
 * Native Quick Settings Tile displaying cached shared remaining balance or active Focus state
 * with an honest Stale indicator when offline data ages past threshold.
 */
class SharedTimeTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                4042,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val snap = WidgetSnapshotStore.read(this)
        val isFa = snap.isFa
        val isStale = snap.isStale()

        val hrs = snap.remainingSharedMinutes / 60L
        val mins = snap.remainingSharedMinutes % 60L
        val bal = if (hrs > 0L) {
            if (isFa) "${hrs}س ${mins}د" else "${hrs}h ${mins}m"
        } else {
            if (isFa) "${mins}د" else "${mins}m"
        }

        tile.label = if (isFa) "زمان مشترک" else "Shared Time"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                isStale -> if (isFa) "$bal • قدیمی" else "$bal • Stale"
                snap.isFocusActive -> if (isFa) "$bal • تمرکز" else "$bal • Focus"
                else -> bal
            }
        }
        tile.state = when {
            isStale -> Tile.STATE_UNAVAILABLE
            snap.isFocusActive -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.updateTile()
    }
}
