package com.scramblock.app.data

import android.content.Context
import org.json.JSONObject

/**
 * Scramblock's own copy of screen time per app and day, kept on the phone so it stays after an app is
 * uninstalled or Android forgets old days. Never sent anywhere (the app has no internet permission).
 */
object UsageHistory {
    private const val PREFS = "usage_history"
    private const val KEY = "history"

    data class Data(
        /** epoch day -> package -> ms in front that day */
        val days: Map<Long, Map<String, Long>> = emptyMap(),
        /** package -> app name, kept so a removed app still shows its name */
        val labels: Map<String, String> = emptyMap(),
        /** Time (ms) of the last "clear usage data"; anything before it is ignored. */
        val clearedAt: Long = 0L,
    )

    @Synchronized
    fun load(context: Context): Data {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return Data()
        return try {
            val o = JSONObject(raw)
            val days = HashMap<Long, Map<String, Long>>()
            o.optJSONObject("days")?.let { d ->
                for (k in d.keys()) {
                    val day = k.toLongOrNull() ?: continue
                    val apps = d.optJSONObject(k) ?: continue
                    days[day] = apps.keys().asSequence().associateWith { apps.optLong(it) }
                }
            }
            val labels = o.optJSONObject("labels")?.let { l -> l.keys().asSequence().associateWith { l.optString(it) } } ?: emptyMap()
            Data(days, labels, o.optLong("clearedAt"))
        } catch (_: Exception) { Data() }
    }

    @Synchronized
    private fun store(context: Context, data: Data) {
        val d = JSONObject()
        data.days.forEach { (day, apps) -> d.put(day.toString(), JSONObject().also { a -> apps.forEach { (p, ms) -> a.put(p, ms) } }) }
        val l = JSONObject().also { o -> data.labels.forEach { (p, n) -> o.put(p, n) } }
        val o = JSONObject().put("days", d).put("labels", l).put("clearedAt", data.clearedAt)
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, o.toString()).commit()
    }

    /** Merges freshly counted days into the saved history and returns the result. */
    @Synchronized
    fun merge(context: Context, fresh: Map<Long, Map<String, Long>>, labels: Map<String, String>): Data {
        val cur = load(context)
        val next = cur.copy(days = UsageMerge.merge(cur.days, fresh), labels = cur.labels + labels)
        if (next != cur) store(context, next)
        return next
    }

    /** Clears screen time per app and day. Streaks, sessions, focused minutes and urges blocked aren't touched. */
    @Synchronized
    fun clear(context: Context, now: Long = System.currentTimeMillis()) {
        store(context, Data(clearedAt = now))
    }
}

/** Plain merge rule, kept apart so it can be tested on its own. */
object UsageMerge {
    /**
     * Each fresh value is a full recount of that app's day, so it replaces rather than adds, and
     * the larger value wins: a day never shrinks when Android has forgotten part of it, and the same
     * minutes are never counted twice.
     */
    fun merge(saved: Map<Long, Map<String, Long>>, fresh: Map<Long, Map<String, Long>>): Map<Long, Map<String, Long>> {
        val out = HashMap(saved)
        for ((day, apps) in fresh) {
            val old = out[day] ?: emptyMap()
            val merged = HashMap(old)
            for ((pkg, ms) in apps) if (ms > (merged[pkg] ?: 0L)) merged[pkg] = ms
            out[day] = merged
        }
        return out
    }
}
