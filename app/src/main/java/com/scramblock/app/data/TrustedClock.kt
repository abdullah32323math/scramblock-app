package com.scramblock.app.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.SystemClock
import android.provider.Settings

/**
 * A clock the user cannot wind forward to end a session early.
 *
 * - Inside one boot, time only advances with [SystemClock.elapsedRealtime], which ignores
 *   any change to the date, time or time zone.
 * - After a reboot it uses network time when Android offers it (API 33+), otherwise the wall
 *   clock, but never goes backwards from the last time it saved.
 * - The Date & time settings page is also blocked during a session.
 */
object TrustedClock {
    private const val PREFS = "trusted_clock"
    private lateinit var prefs: SharedPreferences
    private lateinit var appContext: Context
    private val lock = Any()

    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    // The boot count can't change while this process lives (a reboot ends it), so read it once.
    private val cachedBootCount: Int by lazy {
        try { Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT) } catch (_: Exception) { -1 }
    }
    private fun bootCount(): Int = cachedBootCount

    private fun networkTimeOrNull(): Long? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return try { SystemClock.currentNetworkTimeClock().millis() } catch (_: Exception) { null }
    }

    /** Current trusted time in milliseconds since 1970. */
    fun now(): Long = synchronized(lock) {
        val elapsed = SystemClock.elapsedRealtime()
        val boot = bootCount()
        val savedBoot = prefs.getInt("boot", Int.MIN_VALUE)
        val savedTrusted = prefs.getLong("trusted", 0L)
        val savedElapsed = prefs.getLong("elapsed", 0L)

        val trusted = if (savedTrusted > 0 && savedBoot == boot && elapsed >= savedElapsed) {
            savedTrusted + (elapsed - savedElapsed)
        } else {
            val base = networkTimeOrNull() ?: System.currentTimeMillis()
            maxOf(base, savedTrusted)
        }
        // Save at most once a minute to keep disk writes low.
        if (savedBoot != boot || elapsed - savedElapsed > 60_000 || elapsed < savedElapsed) {
            prefs.edit().putInt("boot", boot).putLong("trusted", trusted).putLong("elapsed", elapsed).apply()
        }
        trusted
    }
}
