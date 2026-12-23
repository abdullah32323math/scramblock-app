package com.scramblock.app.guard

import android.app.ActivityManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.scramblock.app.data.Store
import com.scramblock.app.data.TrustedClock
import com.scramblock.app.ui.BlockedActivity

/**
 * The backup guard for when the accessibility service is off: Usage access plus Display over other apps.
 * Reads which app is in front from Usage access and covers blocked apps with the lock screen,
 * which Android lets it open from the background thanks to "Display over other apps".
 * Runs inside [GuardService].
 */
class ForegroundWatcher(private val context: Context) {

    private val handler = Handler(Looper.getMainLooper())
    private var env: Policy.Env? = null
    private var envBuiltAt = 0L
    private val labelCache = HashMap<String, String?>()

    private var lastQueryAt = 0L
    private var current: String? = null
    private var currentTs = 0L
    private var lastBlockPkg: String? = null
    private var lastBlockAt = 0L

    private var paused = false
    private var running = false

    private val loop = object : Runnable {
        override fun run() {
            val delay = try { step() } catch (_: Exception) { null }
            if (delay != null && !paused) handler.postDelayed(this, delay) else running = false
        }
    }

    /** Check now and keep checking while there is something to guard. Cheap to call often. */
    fun kick() {
        if (paused) return
        handler.removeCallbacks(loop)
        running = true
        handler.post(loop)
    }

    fun start() { paused = false; kick() }

    /** Screen off: stop completely. Nothing can be opened while the screen is off. */
    fun pause() { paused = true; running = false; handler.removeCallbacks(loop) }

    /** Screen on: read only what happened since the last check, then carry on. */
    fun resume() { paused = false; kick() }

    fun stop() { paused = true; running = false; handler.removeCallbacksAndMessages(null) }

    /** One check. Returns how long to wait before the next, or null to stop until the next [kick]. */
    private fun step(): Long? {
        val state = Store.current
        val session = Store.activeSession(TrustedClock.now())
        // Nothing to guard: stop. A session starting or a new install block kicks the watcher again.
        if (session == null && state.installBlocks.isEmpty()) return null
        // The accessibility service sees more and works from events, so it takes over whenever it's on.
        if (GuardAccessibilityService.running || Perms.accessibilityOn(context)) return null
        // Without Usage access there is nothing to read; check again rarely in case it gets turned on.
        if (!Perms.usageAccessOn(context)) return 30_000L

        val next = if (session != null) SESSION_MS else INSTALL_ONLY_MS
        val pkg = foreground() ?: return next
        val nowEl = SystemClock.elapsedRealtime()
        if (env == null || nowEl - envBuiltAt > 10 * 60_000) {
            labelCache.clear()
            env = Policy.buildEnv(context, ::labelOf)
            envBuiltAt = nowEl
        }
        val v = Policy.decide(pkg, null, state, session, env!!, coarse = true)
        if (v is Policy.Verdict.BlockApp) block(v, nowEl)
        return next
    }

    /** The app most recently brought to the front, from Usage access events. */
    private fun foreground(): String? {
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return current
        val now = System.currentTimeMillis()
        // Read only the events since the last check. Only the very first read (or one after a clock change) looks back further.
        val fresh = lastQueryAt == 0L || now < lastQueryAt - 5_000
        val from = if (fresh) now - 10 * 60_000 else lastQueryAt - 2_000
        if (fresh) { current = null; currentTs = 0L }
        val events = usm.queryEvents(from, now)
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            @Suppress("DEPRECATION")
            if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND && e.timeStamp >= currentTs) {
                current = e.packageName
                currentTs = e.timeStamp
            }
        }
        lastQueryAt = now
        return current
    }

    private fun block(v: Policy.Verdict.BlockApp, nowEl: Long) {
        if (v.pkg == lastBlockPkg && nowEl - lastBlockAt < 1500) return
        lastBlockPkg = v.pkg; lastBlockAt = nowEl
        DecisionLog.add(context, v.pkg, v.reason, v.why)
        Engine.countBlockedAttempt()
        val i = Intent(context, BlockedActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            .putExtra(BlockedActivity.EXTRA_PKG, v.pkg)
            .putExtra(BlockedActivity.EXTRA_LABEL, labelOf(v.pkg) ?: v.pkg)
            .putExtra(BlockedActivity.EXTRA_REASON, v.reason.name)
        try { context.startActivity(i) } catch (_: Exception) {}
        handler.postDelayed({
            try { context.getSystemService(ActivityManager::class.java).killBackgroundProcesses(v.pkg) } catch (_: Exception) {}
        }, 900)
    }

    private fun labelOf(pkg: String): String? = labelCache.getOrPut(pkg) {
        try {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) { null }
    }

    private companion object {
        /** During a session: fast enough that a blocked app shows for under a second. */
        const val SESSION_MS = 800L
        /** No session, only forbidden installs to keep shut: a little slower. */
        const val INSTALL_ONLY_MS = 1_500L
    }
}
