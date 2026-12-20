package com.example.enforcement

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

/**
 * Schedules exact (when permitted) or inexact wakeup alarms for:
 * - Focus session completion
 * - Bedtime DND start & end transitions
 * - Active extension expiry re-check
 */
object EnforcementScheduler {

    const val ACTION_FOCUS_END = "com.example.focussync.ACTION_FOCUS_END"
    const val ACTION_BEDTIME_START = "com.example.focussync.ACTION_BEDTIME_START"
    const val ACTION_BEDTIME_END = "com.example.focussync.ACTION_BEDTIME_END"
    const val ACTION_EXTENSION_EXPIRED = "com.example.focussync.ACTION_EXTENSION_EXPIRED"

    const val EXTRA_SESSION_ID = "extra_session_id"
    const val EXTRA_PACKAGE_ID = "extra_package_id"

    private const val REQ_FOCUS_END = 4101
    private const val REQ_BEDTIME_START = 4102
    private const val REQ_BEDTIME_END = 4103
    private const val REQ_EXT_BASE = 4200

    fun scheduleFocusEnd(context: Context, sessionId: String, endsAtEpochMs: Long) {
        if (endsAtEpochMs <= System.currentTimeMillis()) return
        val intent = Intent(context, EnforcementAlarmReceiver::class.java).apply {
            action = ACTION_FOCUS_END
            putExtra(EXTRA_SESSION_ID, sessionId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_FOCUS_END,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAt(context, endsAtEpochMs, pi)
    }

    fun cancelFocusEnd(context: Context) {
        val intent = Intent(context, EnforcementAlarmReceiver::class.java).apply {
            action = ACTION_FOCUS_END
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_FOCUS_END,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching { am.cancel(pi) }
    }

    fun scheduleBedtimeAlarms(context: Context, enabled: Boolean, startMin: Int, endMin: Int) {
        cancelBedtimeAlarms(context)
        if (!enabled || startMin == endMin) return

        val nextStart = nextOccurrenceEpochMs(startMin)
        val nextEnd = nextOccurrenceEpochMs(endMin)

        val startPi = PendingIntent.getBroadcast(
            context,
            REQ_BEDTIME_START,
            Intent(context, EnforcementAlarmReceiver::class.java).apply { action = ACTION_BEDTIME_START },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val endPi = PendingIntent.getBroadcast(
            context,
            REQ_BEDTIME_END,
            Intent(context, EnforcementAlarmReceiver::class.java).apply { action = ACTION_BEDTIME_END },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAt(context, nextStart, startPi)
        scheduleAt(context, nextEnd, endPi)
    }

    fun cancelBedtimeAlarms(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        listOf(
            REQ_BEDTIME_START to ACTION_BEDTIME_START,
            REQ_BEDTIME_END to ACTION_BEDTIME_END
        ).forEach { (req, act) ->
            val pi = PendingIntent.getBroadcast(
                context,
                req,
                Intent(context, EnforcementAlarmReceiver::class.java).apply { action = act },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            runCatching { am.cancel(pi) }
        }
    }

    fun scheduleExtensionExpiry(context: Context, packageId: String, expiresAtEpochMs: Long) {
        if (expiresAtEpochMs <= System.currentTimeMillis()) return
        val reqCode = REQ_EXT_BASE + (packageId.hashCode() and 0x3FF)
        val intent = Intent(context, EnforcementAlarmReceiver::class.java).apply {
            action = ACTION_EXTENSION_EXPIRED
            putExtra(EXTRA_PACKAGE_ID, packageId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAt(context, expiresAtEpochMs, pi)
    }

    private fun scheduleAt(context: Context, triggerAtMs: Long, pi: PendingIntent) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.canScheduleExactAlarms()
            } else true

            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            }
        }
    }

    private fun nextOccurrenceEpochMs(minuteOfDay: Int): Long {
        val safeMin = minuteOfDay.coerceIn(0, 1439)
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, safeMin / 60)
            set(Calendar.MINUTE, safeMin % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= now + 1000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }
}
