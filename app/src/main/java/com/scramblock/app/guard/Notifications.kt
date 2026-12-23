package com.scramblock.app.guard

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.scramblock.app.R
import com.scramblock.app.data.Session
import com.scramblock.app.ui.MainActivity

object Notifications {
    const val CH_GUARD = "guard"
    const val CH_ALERT = "alerts"
    const val ID_GUARD = 1
    const val ID_ALERT = 2
    const val ID_DONE = 3

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_GUARD, context.getString(R.string.channel_guard), NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERT, context.getString(R.string.channel_alerts), NotificationManager.IMPORTANCE_HIGH)
        )
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun guard(context: Context, session: Session?, remainingMs: Long, protectionOff: Boolean = false): Notification {
        val title = when {
            protectionOff -> context.getString(R.string.notif_protection_off_title)
            session != null -> context.getString(R.string.notif_session_title)
            else -> context.getString(R.string.notif_idle_title)
        }
        val text = when {
            protectionOff -> context.getString(R.string.notif_protection_off_text)
            session != null -> context.getString(R.string.notif_session_text_live)
            else -> context.getString(R.string.notif_idle_text)
        }
        // The system counts the time down itself, so the guard never has to wake up to refresh it.
        return NotificationCompat.Builder(context, CH_GUARD)
            .setSmallIcon(R.drawable.ic_stat_lock)
            .setContentTitle(title)
            .setContentText(text)
            .apply {
                if (session != null) {
                    setWhen(System.currentTimeMillis() + remainingMs.coerceAtLeast(0))
                    setShowWhen(true)
                    setUsesChronometer(true)
                    setChronometerCountDown(true)
                } else setShowWhen(false)
            }
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setColor(0xFFE9B949.toInt())
            .setContentIntent(openApp(context))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun canPost(context: Context) =
        android.os.Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun alert(context: Context, title: String, text: String, id: Int = ID_ALERT) {
        if (!canPost(context)) return
        val n = NotificationCompat.Builder(context, CH_ALERT)
            .setSmallIcon(R.drawable.ic_stat_lock)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setColor(0xFFE9B949.toInt())
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        try { NotificationManagerCompat.from(context).notify(id, n) } catch (_: SecurityException) {}
    }

    fun sessionComplete(context: Context, session: Session) {
        alert(context, context.getString(R.string.notif_done_title),
            context.getString(R.string.notif_done_text, formatRemaining(session.durationMs)), ID_DONE)
    }

    fun formatRemaining(ms: Long): String {
        val totalMin = ((ms + 59_999) / 60_000).coerceAtLeast(0)
        val d = totalMin / (24 * 60)
        val h = (totalMin % (24 * 60)) / 60
        val m = totalMin % 60
        return when {
            d > 0 -> "${d}d ${h}h"
            h > 0 -> "${h}h ${m}m"
            else -> "${m}m"
        }
    }
}
