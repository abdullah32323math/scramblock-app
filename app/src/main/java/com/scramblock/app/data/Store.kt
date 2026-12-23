package com.scramblock.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.UUID

/** The single source of truth. Every screen and every guard reads [state]. */
object Store {
    private const val PREFS = "scramblock_state"
    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()
    private val lock = Any()

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString("state", null)
        _state.value = raw?.let {
            try { AppState.fromJson(JSONObject(it)) } catch (_: Exception) { AppState() }
        } ?: AppState()
        dropAddedSitesOnce()
    }

    /**
     * Older versions added an app's websites to a session by themselves (Facebook -> facebook.com). Once, after
     * updating, take those out of a running session unless the user listed them too.
     */
    private fun dropAddedSitesOnce() {
        if (prefs.getBoolean("exactSites", false)) return
        val s = _state.value
        val session = s.session
        if (session != null) {
            val added = session.blocked.flatMap { Catalog.appSites[it].orEmpty() }.toSet() - s.sites
            if (added.any { it in session.sites }) update { it.copy(session = session.copy(sites = session.sites - added)) }
        }
        prefs.edit().putBoolean("exactSites", true).apply()
    }

    val current: AppState get() = _state.value

    /** Change the state and save it right away, so a sudden power-off loses nothing. */
    fun update(transform: (AppState) -> AppState): AppState = synchronized(lock) {
        val next = transform(_state.value)
        if (next != _state.value) {
            _state.value = next
            prefs.edit().putString("state", next.toJson().toString()).commit()
        }
        next
    }

    fun newId(): String = UUID.randomUUID().toString()

    /** The session if it is still running at trusted time [now]. */
    fun activeSession(now: Long = TrustedClock.now()): Session? =
        current.session?.takeIf { now < it.endAt }

    fun emergenciesLeft(now: Long = TrustedClock.now()): Int {
        val weekAgo = now - 7L * 24 * 3600 * 1000
        return (EMERGENCY_PER_WEEK - current.emergencyLog.count { it > weekAgo }).coerceAtLeast(0)
    }

    fun installEmergenciesLeft(now: Long = TrustedClock.now()): Int {
        val monthAgo = now - 30L * 24 * 3600 * 1000
        return (INSTALL_EMERGENCY_PER_MONTH - current.installEmergencyLog.count { it > monthAgo }).coerceAtLeast(0)
    }

    fun siteEmergenciesLeft(now: Long = TrustedClock.now()): Int {
        val monthAgo = now - 30L * 24 * 3600 * 1000
        return (SITE_EMERGENCY_PER_MONTH - current.siteEmergencyLog.count { it > monthAgo }).coerceAtLeast(0)
    }

    fun settingsEmergenciesLeft(now: Long = TrustedClock.now()): Int {
        val monthAgo = now - 30L * 24 * 3600 * 1000
        return (SETTINGS_EMERGENCY_PER_MONTH - current.settingsEmergencyLog.count { it > monthAgo }).coerceAtLeast(0)
    }

    /** True while anything is being enforced: a session, forbidden installs or forbidden websites. */
    fun guardActive(now: Long = TrustedClock.now()): Boolean = activeSession(now) != null || current.hasLongTermBlocks

    /** When the oldest emergency in the window expires, so the user knows when one comes back. */
    fun nextEmergencyAt(): Long? {
        val log = current.emergencyLog.sorted()
        return if (log.size >= EMERGENCY_PER_WEEK) log[log.size - EMERGENCY_PER_WEEK] + 7L * 24 * 3600 * 1000 else null
    }

    fun easyResetsLeft(now: Long = TrustedClock.now()): Int {
        val monthAgo = now - 30L * 24 * 3600 * 1000
        return (EASY_RESETS_PER_MONTH - current.easyResetLog.count { it > monthAgo }).coerceAtLeast(0)
    }

    /** When the oldest easy reset in the window expires. */
    fun nextEasyResetAt(): Long? {
        val log = current.easyResetLog.sorted()
        return if (log.size >= EASY_RESETS_PER_MONTH) log[log.size - EASY_RESETS_PER_MONTH] + 30L * 24 * 3600 * 1000 else null
    }

    const val EASY_RESETS_PER_MONTH = 2
    /** Long password reset wait: 30 minutes. */
    const val RESET_WAIT_MS = 30L * 60 * 1000
    private val resetWaitMinutes get() = RESET_WAIT_MS / 60_000
    /** "a 30 minute wait" */
    val resetWaitLabel: String get() = "$resetWaitMinutes minute"
    /** "wait 30 minutes" */
    val resetWaitPlain: String get() = if (resetWaitMinutes == 1L) "1 minute" else "$resetWaitMinutes minutes"
    const val EMERGENCY_PER_WEEK = 2
    const val INSTALL_EMERGENCY_PER_MONTH = 1
    const val SITE_EMERGENCY_PER_MONTH = 1
    const val SETTINGS_EMERGENCY_PER_MONTH = 1
}
