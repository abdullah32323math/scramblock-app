package com.scramblock.app.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import com.scramblock.app.guard.Perms
import java.time.LocalDate
import java.time.ZoneId
import kotlin.concurrent.thread

/** One app's screen time in the chosen period. [removed] is true when the app is no longer installed. */
data class AppUsage(val pkg: String, val label: String, val ms: Long, val removed: Boolean = false)

/** Screen time for the last 7 days. */
data class UsageReport(
    /** Oldest first, 7 entries: local epoch day to total screen time in ms. */
    val days: List<Pair<Long, Long>>,
    val topToday: List<AppUsage>,
    val topWeek: List<AppUsage>,
    /** Days with no saved history and older than Android's kept records, so their real total isn't known. */
    val noRecordDays: Set<Long> = emptySet(),
)

/**
 * Counts screen time from Android's usage records and keeps the totals in [UsageHistory].
 *
 * It reads the records only at these moments, with no polling: when the Insights screen opens,
 * once a day from an inexact alarm that doesn't wake the phone, and when an uninstall prompt appears,
 * because Android drops an app's records once it's removed.
 */
object UsageInsights {
    private const val DAYS_SHOWN = 7
    /** Android keeps its detailed records for only a few days; read everything it may still have. */
    private const val DAYS_READ = 10
    /** Read this much before the first day, so an app already open at midnight is counted from midnight. */
    private const val LEAD_IN_MS = 6L * 3600 * 1000

    /** Call off the main thread. Returns null when Usage access isn't allowed or the records can't be read. */
    fun read(context: Context): UsageReport? = try {
        collect(context)?.let { report(context, it) }
    } catch (_: Exception) { null }

    /** Saves the latest totals on a background thread, at most every two minutes. */
    @Volatile private var lastSave = 0L
    fun saveSoon(context: Context) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastSave < 120_000 || !Perms.usageAccessOn(context)) return
        lastSave = now
        val app = context.applicationContext
        thread(isDaemon = true, name = "usage-save") { try { collect(app) } catch (_: Exception) {} }
    }

    /** Counts the days Android still has, merges them into the saved history and returns it. */
    private fun collect(context: Context): UsageHistory.Data? {
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return null
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val dayStarts = (DAYS_READ - 1 downTo 0).map { today.minusDays(it.toLong()) }
            .map { it.toEpochDay() to it.atStartOfDay(zone).toInstant().toEpochMilli() }
        val now = System.currentTimeMillis()
        val clearedAt = UsageHistory.load(context).clearedAt

        val log = ArrayList<UsageEv>()
        val events = usm.queryEvents(dayStarts.first().second - LEAD_IN_MS, now) ?: return null
        val ev = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            log += UsageEv(ev.timeStamp, ev.eventType, ev.packageName ?: continue, ev.className)
        }
        val oldest = log.firstOrNull()?.time ?: now

        val fresh = HashMap<Long, HashMap<String, Long>>()
        UsageCounter.count(log, ignoredPackages(context), now) { pkg, start, end ->
            for (i in dayStarts.indices) {
                val dStart = dayStarts[i].second
                val dEnd = if (i + 1 < dayStarts.size) dayStarts[i + 1].second else Long.MAX_VALUE
                val s = maxOf(start, dStart, clearedAt)
                val e = minOf(end, dEnd)
                if (e > s) fresh.getOrPut(dayStarts[i].first) { HashMap() }.merge(pkg, e - s, Long::plus)
            }
        }
        // Days that start before Android's oldest record are only partly known; they still merge,
        // and the merge never lets a saved day shrink.
        val pm = context.packageManager
        val labels = fresh.values.flatMap { it.keys }.toSet().mapNotNull { p -> installedLabel(pm, p)?.let { p to it } }.toMap()
        val data = UsageHistory.merge(context, fresh, labels)
        lastOldest = oldest
        return data
    }

    @Volatile private var lastOldest = 0L

    private fun report(context: Context, data: UsageHistory.Data): UsageReport {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val days = (DAYS_SHOWN - 1 downTo 0).map { today.minusDays(it.toLong()) }
        val dayIds = days.map { it.toEpochDay() }
        val pm = context.packageManager

        val noRecord = days.filter { d ->
            val id = d.toEpochDay()
            val end = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            data.days[id].isNullOrEmpty() && (end <= lastOldest || end <= data.clearedAt)
        }.map { it.toEpochDay() }.toSet()

        fun top(range: List<Long>): List<AppUsage> {
            val sum = HashMap<String, Long>()
            for (d in range) data.days[d]?.forEach { (p, ms) -> sum.merge(p, ms, Long::plus) }
            return sum.entries.filter { it.value >= 60_000 }.sortedByDescending { it.value }.take(6).map { (p, ms) ->
                val installed = installedLabel(pm, p)
                AppUsage(p, installed ?: data.labels[p] ?: p, ms, removed = installed == null)
            }
        }
        return UsageReport(
            dayIds.map { d -> d to (data.days[d]?.values?.sum() ?: 0L) },
            top(listOf(dayIds.last())), top(dayIds), noRecord,
        )
    }

    /**
     * Only the home screen app and the system UI are left out, as in Android's own screen time.
     * Settings also answers the home intent on many phones (as a fallback), so it isn't treated as a home app.
     */
    private fun ignoredPackages(context: Context): Set<String> {
        val out = hashSetOf("com.android.systemui")
        try {
            val pm = context.packageManager
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val default = pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            if (default != null && default != "android") out += default
            else pm.queryIntentActivities(home, 0).map { it.activityInfo.packageName }
                .filter { it != "com.android.settings" && it != "android" && it != context.packageName }
                .forEach { out += it }
        } catch (_: Exception) { }
        return out
    }

    private fun installedLabel(pm: PackageManager, pkg: String): String? = try {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) { null }

    /** Once a day, when the phone is awake anyway, save the latest totals. Doesn't wake the phone. */
    fun scheduleDailySave(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val i = Intent(context, UsageSaveReceiver::class.java)
        val existing = PendingIntent.getBroadcast(context, 7, i, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        if (existing != null) return
        val pi = PendingIntent.getBroadcast(context, 7, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        try {
            am.setInexactRepeating(AlarmManager.RTC, System.currentTimeMillis() + AlarmManager.INTERVAL_HALF_DAY,
                AlarmManager.INTERVAL_DAY, pi)
        } catch (_: Exception) {}
    }
}

class UsageSaveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!Perms.usageAccessOn(context)) return
        val done = goAsync()
        val app = context.applicationContext
        thread(isDaemon = true, name = "usage-daily") {
            try { UsageInsights.read(app) } catch (_: Exception) {} finally { done.finish() }
        }
    }
}
