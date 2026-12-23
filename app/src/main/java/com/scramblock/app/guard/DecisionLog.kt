package com.scramblock.app.guard

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * The last 10 times Scramblock closed something: when, which app, why, and what it matched.
 * Kept on the phone only. Shown by long-pressing the version line at the bottom of the You tab,
 * so a wrong block can be traced.
 */
object DecisionLog {
    private const val PREFS = "decision_log"
    private const val MAX = 10

    data class Entry(val at: Long, val pkg: String, val reason: String, val why: String)

    fun add(context: Context, pkg: String, reason: Policy.Reason, why: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = try { JSONArray(prefs.getString("log", "[]")) } catch (_: Exception) { JSONArray() }
        val list = (0 until arr.length()).map { arr.getJSONObject(it) }.toMutableList()
        // Repeats of the same block within a few seconds are one decision.
        val last = list.lastOrNull()
        val now = System.currentTimeMillis()
        if (last != null && last.optString("pkg") == pkg && last.optString("why") == why && now - last.optLong("at") < 5_000) return
        list += JSONObject().put("at", now).put("pkg", pkg).put("reason", reason.name).put("why", why)
        prefs.edit().putString("log", JSONArray(list.takeLast(MAX)).toString()).apply()
    }

    fun entries(context: Context): List<Entry> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = try { JSONArray(prefs.getString("log", "[]")) } catch (_: Exception) { JSONArray() }
        return (0 until arr.length()).map { arr.getJSONObject(it) }
            .map { Entry(it.optLong("at"), it.optString("pkg"), it.optString("reason"), it.optString("why")) }
            .reversed()
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("log").apply()
    }
}
