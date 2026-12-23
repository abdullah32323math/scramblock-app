package com.scramblock.app.data

/**
 * One entry from Android's usage event log, reduced to what screen-time counting needs.
 * [type] uses the same numbers as android.app.usage.UsageEvents.Event, so this file has no Android
 * dependency and can be tested on its own.
 */
data class UsageEv(val time: Long, val type: Int, val pkg: String, val cls: String?)

/**
 * Turns the usage event log into "app in front" intervals, the way Android's own screen time counts:
 * an app is in use while at least one of its screens (activities) is resumed.
 *
 * Android logs a switch between two screens of the same app as "A paused, B resumed, A stopped",
 * so each screen is tracked on its own. Only pauses close a screen: a late "stopped" is ignored,
 * because when one settings page opens over another of the same kind, the older page's "stopped"
 * arrives after the newer one has resumed and would otherwise end the app's time.
 */
object UsageCounter {
    const val ACTIVITY_RESUMED = 1
    const val ACTIVITY_PAUSED = 2
    const val SCREEN_NON_INTERACTIVE = 16
    const val ACTIVITY_STOPPED = 23
    const val DEVICE_SHUTDOWN = 26

    /**
     * Calls [add] once for each continuous stretch an app was in front, from start to end in ms.
     * Apps still open at the end of the log are closed at [end]. Packages in [ignored] are skipped.
     */
    fun count(events: Iterable<UsageEv>, ignored: Set<String>, end: Long, add: (pkg: String, start: Long, end: Long) -> Unit) {
        val open = HashMap<String, MutableSet<String>>() // package -> its resumed screens
        val since = HashMap<String, Long>()

        fun close(pkg: String, t: Long) {
            val s = since.remove(pkg) ?: return
            open.remove(pkg)
            if (t > s) add(pkg, s, t)
        }
        fun closeAll(t: Long) { open.keys.toList().forEach { close(it, t) } }

        for (e in events) {
            when (e.type) {
                ACTIVITY_RESUMED -> {
                    if (e.pkg in ignored) continue
                    val screens = open.getOrPut(e.pkg) { HashSet() }
                    if (screens.isEmpty()) since[e.pkg] = e.time
                    screens += e.cls.orEmpty()
                }
                ACTIVITY_PAUSED -> {
                    val screens = open[e.pkg] ?: continue
                    if (screens.remove(e.cls.orEmpty()) && screens.isEmpty()) close(e.pkg, e.time)
                }
                SCREEN_NON_INTERACTIVE, DEVICE_SHUTDOWN -> closeAll(e.time)
            }
        }
        closeAll(end)
    }
}
