package com.scramblock.app.guard

import android.accessibilityservice.AccessibilityService
import android.app.ActivityManager
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import com.scramblock.app.R
import com.scramblock.app.data.Store
import com.scramblock.app.data.TrustedClock
import com.scramblock.app.ui.BlockedActivity
import com.scramblock.app.data.UsageInsights

/**
 * The eyes of the blocker. Watches which app and screen is in front, including split screen
 * and floating windows, and acts on [Policy] verdicts.
 */
class GuardAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var env: Policy.Env
    private var envBuiltAt = 0L
    private var lastEval = 0L
    private var lastBlockScreenAt = 0L
    private var lastBackAt = 0L
    private var lastBackPkg: String? = null
    private val labelCache = HashMap<String, String?>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        running = true
        instance = this
        buildEnv()
        updateEventMask()
        GuardService.start(this)
        evaluate(force = true)
    }

    override fun onDestroy() {
        running = false
        if (instance === this) instance = null
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        // An uninstall prompt: save screen time first, because Android drops a removed app's records.
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.packageName?.toString()?.contains("packageinstaller") == true) UsageInsights.saveSoon(this)
        // Nothing enforced: do nothing else.
        if (!Store.guardActive()) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> { handler.removeCallbacks(debounced); evaluate(force = true) }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> {
                // Content changes fire constantly while scrolling or typing. They only matter where text decides
                // the verdict (browsers, Settings, the Play Store, quick settings), and they are bundled:
                // one check 400 ms after the last change, on that app's window only.
                val pkg = event.packageName?.toString() ?: return
                if (!textMatters(pkg)) return
                debouncedPkg = pkg
                handler.removeCallbacks(debounced)
                handler.postDelayed(debounced, 400)
            }
        }
    }

    private var debouncedPkg: String? = null
    private val debounced = Runnable { evaluate(force = true, onlyPkg = debouncedPkg) }

    /**
     * Ask Android for content-change events only while something is enforced. With no session and no
     * forbidden apps or websites, only app switches are delivered, so the service costs next to nothing.
     */
    private fun updateEventMask() {
        val info = serviceInfo ?: return
        val want = if (Store.guardActive())
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOWS_CHANGED or
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
        else AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        if (info.eventTypes != want) { info.eventTypes = want; serviceInfo = info }
    }

    private fun buildEnv() {
        env = Policy.buildEnv(this, ::labelOf)
        envBuiltAt = SystemClock.elapsedRealtime()
    }

    private fun textMatters(pkg: String): Boolean {
        if (!::env.isInitialized) return true
        return pkg in env.browsers ||
            pkg == com.scramblock.app.data.Catalog.SYSTEM_UI || pkg in com.scramblock.app.data.Catalog.settingsLikePackages ||
            pkg.contains("settings") || pkg.contains("packageinstaller") ||
            com.scramblock.app.data.Catalog.urlBarIds.any { it.startsWith("$pkg:") }
    }

    private fun labelOf(pkg: String): String? = labelCache.getOrPut(pkg) {
        try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { null }
    }

    /** @param onlyPkg check only that app's windows (after a content change), or every visible window when null. */
    private fun evaluate(force: Boolean, onlyPkg: String? = null) {
        val nowEl = SystemClock.elapsedRealtime()
        if (!force && nowEl - lastEval < 350) return
        lastEval = nowEl
        if (nowEl - envBuiltAt > 10 * 60_000) { labelCache.clear(); buildEnv() }

        val state = Store.current
        val session = Store.activeSession(TrustedClock.now())
        if (session == null && !state.hasLongTermBlocks) return

        // Every visible window counts: full screen, split screen halves, floating and picture-in-picture.
        val targets = mutableListOf<Triple<String, AccessibilityNodeInfo?, String?>>()
        try {
            for (w in windows) {
                val type = w.type
                if (type != AccessibilityWindowInfo.TYPE_APPLICATION && type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
                val root = w.root ?: continue
                val pkg = root.packageName?.toString() ?: continue
                if (onlyPkg != null && pkg != onlyPkg) continue
                // The status bar is always on screen; only look inside it when it changed itself.
                if (pkg == com.scramblock.app.data.Catalog.SYSTEM_UI && onlyPkg == null) continue
                targets += Triple(pkg, root, w.title?.toString())
            }
        } catch (_: Exception) {}
        if (targets.isEmpty()) {
            val root = rootInActiveWindow
            val pkg = root?.packageName?.toString()
            if (pkg != null) targets += Triple(pkg, root, null)
        }

        for ((pkg, root, title) in targets) {
            val v = Policy.decide(pkg, root, state, session, env, windowTitle = title)
            if (v != Policy.Verdict.Allow) { act(v, root); return }
        }
    }

    private fun act(v: Policy.Verdict, root: AccessibilityNodeInfo?) {
        val nowEl = SystemClock.elapsedRealtime()
        when (v) {
            is Policy.Verdict.BlockApp -> DecisionLog.add(this, v.pkg, v.reason, v.why)
            is Policy.Verdict.Back -> DecisionLog.add(this, v.pkg, v.reason, v.why)
            Policy.Verdict.Allow -> {}
        }
        when (v) {
            is Policy.Verdict.BlockApp -> {
                // Try to close floating and picture-in-picture windows first.
                root?.let { tryDismiss(it) }
                performGlobalAction(GLOBAL_ACTION_HOME)
                if (nowEl - lastBlockScreenAt > 1200) {
                    lastBlockScreenAt = nowEl
                    Engine.countBlockedAttempt()
                    showBlockScreen(v.pkg, v.reason)
                }
                handler.postDelayed({
                    try { getSystemService(ActivityManager::class.java).killBackgroundProcesses(v.pkg) } catch (_: Exception) {}
                }, 900)
            }
            is Policy.Verdict.Back -> {
                val repeat = lastBackPkg == v.pkg && nowEl - lastBackAt < 1500
                performGlobalAction(if (repeat) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK)
                lastBackAt = nowEl; lastBackPkg = v.pkg
                when (v.reason) {
                    Policy.Reason.WEBSITE, Policy.Reason.FORBIDDEN_SITE -> if (nowEl - lastBlockScreenAt > 1200) {
                        lastBlockScreenAt = nowEl
                        Engine.countBlockedAttempt()
                        showBlockScreen(v.pkg, v.reason)
                    }
                    Policy.Reason.PROTECTED_SETTINGS -> toast(getString(R.string.toast_protected))
                    Policy.Reason.FORBIDDEN_SETTINGS -> toast(getString(R.string.toast_forbidden_settings))
                    Policy.Reason.FORBIDDEN_LISTING -> toast(getString(R.string.toast_forbidden_listing))
                    else -> {}
                }
            }
            Policy.Verdict.Allow -> {}
        }
    }

    private fun tryDismiss(root: AccessibilityNodeInfo) {
        try {
            if (root.actionList.any { it.id == AccessibilityNodeInfo.ACTION_DISMISS }) {
                root.performAction(AccessibilityNodeInfo.ACTION_DISMISS)
            }
        } catch (_: Exception) {}
    }

    /**
     * Shows the "is locked" screen. The Home or Back action that closes the blocked app is still
     * settling when this runs, and on some phones the home screen then lands on top of the lock screen.
     * So the lock screen opens a moment later, and once more if it still isn't in front.
     */
    private fun showBlockScreen(pkg: String, reason: Policy.Reason) {
        val label = labelOf(pkg) ?: pkg
        val asked = SystemClock.elapsedRealtime()
        fun launch() {
            val i = Intent(this, BlockedActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra(BlockedActivity.EXTRA_PKG, pkg)
                .putExtra(BlockedActivity.EXTRA_LABEL, label)
                .putExtra(BlockedActivity.EXTRA_REASON, reason.name)
            try { startActivity(i) } catch (_: Exception) {}
        }
        handler.postDelayed({ launch() }, 350)
        handler.postDelayed({
            // Only if it isn't in front now and the person hasn't closed it since this block.
            if (!BlockedActivity.inFront && BlockedActivity.lastLeftAt < asked) launch()
        }, 1300)
    }

    private var lastToast = 0L
    private fun toast(msg: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastToast < 2500) return
        lastToast = now
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    companion object {
        @Volatile var running = false
            private set
        @Volatile private var instance: GuardAccessibilityService? = null

        /** Re-check what is on screen now, e.g. when a session has just started over an open app. */
        fun kick() {
            val s = instance ?: return
            s.handler.post { s.updateEventMask(); s.evaluate(force = true) }
        }
    }
}
