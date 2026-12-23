package com.scramblock.app.guard

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import com.scramblock.app.data.Store
import com.scramblock.app.data.TrustedClock

/**
 * One alarm for the next moment something must happen while the phone sleeps: the running session
 * ends, or a schedule starts. Replaces a loop that woke the phone every few seconds.
 * When the screen comes on, the guard also checks right away, so a late alarm never lets anything through.
 */
object Alarms {
    fun reschedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(context)
        val now = TrustedClock.now()
        val st = Store.current
        val candidates = mutableListOf<Long>()
        Store.activeSession(now)?.let { candidates += it.endAt }
        for (sch in st.schedules) {
            if (!sch.enabled) continue
            Engine.nextStart(sch, now)?.let { candidates += it.toInstant().toEpochMilli() }
        }
        val next = candidates.filter { it > now }.minOrNull()
        if (next == null) { am.cancel(pi); return }
        val at = SystemClock.elapsedRealtime() + (next - now) + 1_000
        try {
            val exactOk = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            if (exactOk) am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
        }
    }

    private fun pending(context: Context) = PendingIntent.getBroadcast(
        context, 0, Intent(context, AlarmReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Engine.tick(context)
        Alarms.reschedule(context)
        GuardService.start(context)
    }
}
