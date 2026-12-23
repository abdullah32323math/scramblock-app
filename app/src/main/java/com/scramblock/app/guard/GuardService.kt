package com.scramblock.app.guard

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.scramblock.app.R
import com.scramblock.app.data.Store
import com.scramblock.app.data.TrustedClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps protection alive. It does almost nothing on its own:
 * it reacts to the screen turning on or off, to changes in sessions and schedules, and to one
 * alarm for the next session end or schedule start. While the screen is off it does no work at all.
 */
class GuardService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var lastProtectionWarning = 0L
    private lateinit var watcher: ForegroundWatcher

    private val installReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val pkg = intent.data?.schemeSpecificPart ?: return
            InstallWatcher.onPackageAdded(context, pkg)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> { watcher.pause(); handler.removeCallbacks(screenOnTick) }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> onScreenOn()
                Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> Alarms.reschedule(context)
            }
        }
    }

    /**
     * While the screen is on and a session or schedule exists, check once a minute that a session that
     * should start or end has done so (alarms can be late on newer Android). Stops when the screen is off.
     */
    private val screenOnTick = object : Runnable {
        override fun run() {
            Engine.tick(this@GuardService)
            val st = Store.current
            if (isInteractive() && (Store.activeSession() != null || st.schedules.any { it.enabled })) {
                handler.postDelayed(this, 60_000)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        goForeground()
        watcher = ForegroundWatcher(this)
        com.scramblock.app.data.UsageInsights.scheduleDailySave(this)
        com.scramblock.app.admin.Owner.retireOwnerMode(this)
        ContextCompat.registerReceiver(this, installReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }, ContextCompat.RECEIVER_EXPORTED)
        ContextCompat.registerReceiver(this, screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)

        // React to a session starting or ending, schedules and install blocks changing.
        scope.launch {
            Store.state
                .map { listOf(it.session, it.schedules, it.installBlocks, it.siteBlocks, it.settingsBlocks) }
                .distinctUntilChanged()
                .collect {
                    Engine.tick(this@GuardService)
                    Alarms.reschedule(this@GuardService)
                    refreshNotification()
                    watcher.kick()
                    GuardAccessibilityService.kick()
                    handler.removeCallbacks(screenOnTick)
                    if (isInteractive()) handler.postDelayed(screenOnTick, 60_000)
                }
        }
        if (isInteractive()) onScreenOn()
    }

    private fun onScreenOn() {
        Engine.tick(this)
        Alarms.reschedule(this)
        refreshNotification()
        checkProtection()
        watcher.resume()
        handler.removeCallbacks(screenOnTick)
        handler.postDelayed(screenOnTick, 60_000)
    }

    private fun isInteractive() = getSystemService(PowerManager::class.java)?.isInteractive != false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        if (::watcher.isInitialized) watcher.kick()
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        if (::watcher.isInitialized) watcher.stop()
        try { unregisterReceiver(installReceiver) } catch (_: Exception) {}
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Swiping the app away from recents must not stop protection.
        start(applicationContext)
        super.onTaskRemoved(rootIntent)
    }

    /** Protection is off while something should be enforced: shown in the always-on notification until fixed. */
    private fun protectionOff(): Boolean = Store.guardActive() && !Perms.protectionOk(this)

    private fun currentNotification() = run {
        val now = TrustedClock.now()
        val s = Store.activeSession(now)
        Notifications.guard(this, s, (s?.endAt ?: now) - now, protectionOff())
    }

    private fun goForeground() {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            ServiceCompat.startForeground(this, Notifications.ID_GUARD, currentNotification(), type)
        } catch (_: Exception) {}
    }

    private fun refreshNotification() {
        try { NotificationManagerCompat.from(this).notify(Notifications.ID_GUARD, currentNotification()) } catch (_: SecurityException) {}
    }

    /**
     * Runs every time the screen comes on. If a permission Scramblock needs was pulled while something
     * is enforced, the always-on notification says so until it's fixed, and during a session it counts
     * as breaking the commitment (once per session).
     */
    private fun checkProtection() {
        if (!protectionOff()) return
        if (Store.activeSession() != null) Engine.countTamper()
        val now = System.currentTimeMillis()
        if (now - lastProtectionWarning < 15 * 60_000) return
        lastProtectionWarning = now
        Notifications.alert(this, getString(R.string.notif_protection_off_title), getString(R.string.notif_protection_off_text))
    }

    companion object {
        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, GuardService::class.java))
            } catch (_: Exception) {
                // Android may refuse a start from the background; the accessibility service keeps running anyway.
            }
        }
    }
}
