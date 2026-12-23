package com.scramblock.app.data

import com.scramblock.app.data.UsageCounter.ACTIVITY_PAUSED
import com.scramblock.app.data.UsageCounter.ACTIVITY_RESUMED
import com.scramblock.app.data.UsageCounter.ACTIVITY_STOPPED
import com.scramblock.app.data.UsageCounter.DEVICE_SHUTDOWN
import com.scramblock.app.data.UsageCounter.SCREEN_NON_INTERACTIVE
import org.junit.Assert.assertEquals
import org.junit.Test

class UsageCounterTest {
    private val min = 60_000L

    private fun totals(events: List<UsageEv>, ignored: Set<String> = emptySet(), end: Long = 1_000 * min): Map<String, Long> {
        val out = HashMap<String, Long>()
        UsageCounter.count(events, ignored, end) { pkg, s, e -> out[pkg] = (out[pkg] ?: 0L) + (e - s) }
        return out
    }

    private fun ev(t: Long, type: Int, pkg: String, cls: String? = "$pkg.Main") = UsageEv(t * min, type, pkg, cls)

    @Test fun singleScreen() {
        val r = totals(listOf(ev(0, ACTIVITY_RESUMED, "yt"), ev(10, ACTIVITY_PAUSED, "yt"), ev(11, ACTIVITY_STOPPED, "yt")))
        assertEquals(10 * min, r["yt"])
    }

    /** The case that used to lose time: A paused, B resumed, then the late "A stopped". */
    @Test fun switchBetweenScreensOfOneApp() {
        val r = totals(listOf(
            ev(0, ACTIVITY_RESUMED, "yt", "yt.Home"),
            ev(5, ACTIVITY_PAUSED, "yt", "yt.Home"),
            ev(5, ACTIVITY_RESUMED, "yt", "yt.Player"),
            ev(5, ACTIVITY_STOPPED, "yt", "yt.Home"),
            ev(30, ACTIVITY_PAUSED, "yt", "yt.Player"),
            ev(30, ACTIVITY_STOPPED, "yt", "yt.Player"),
        ))
        assertEquals(30 * min, r["yt"])
    }

    @Test fun switchBetweenApps() {
        val r = totals(listOf(
            ev(0, ACTIVITY_RESUMED, "a"),
            ev(4, ACTIVITY_PAUSED, "a"),
            ev(4, ACTIVITY_RESUMED, "b"),
            ev(4, ACTIVITY_STOPPED, "a"),
            ev(9, ACTIVITY_PAUSED, "b"),
        ))
        assertEquals(4 * min, r["a"])
        assertEquals(5 * min, r["b"])
    }

    /** One settings page opened on top of another of the same class: the first pausing doesn't end the app's time. */
    @Test fun sameScreenClassTwice() {
        val r = totals(listOf(
            ev(0, ACTIVITY_RESUMED, "s", "s.Main"),
            ev(10, ACTIVITY_PAUSED, "s", "s.Main"),
            ev(10, ACTIVITY_RESUMED, "s", "s.Sub"),
            ev(10, ACTIVITY_STOPPED, "s", "s.Main"),
            ev(20, ACTIVITY_PAUSED, "s", "s.Sub"),
            ev(20, ACTIVITY_RESUMED, "s", "s.Sub"),
            ev(20, ACTIVITY_STOPPED, "s", "s.Sub"),
            ev(45, ACTIVITY_PAUSED, "s", "s.Sub"),
        ))
        assertEquals(45 * min, r["s"])
    }

    @Test fun screenOffEndsEverything() {
        val r = totals(listOf(ev(0, ACTIVITY_RESUMED, "a"), ev(7, SCREEN_NON_INTERACTIVE, "android", null), ev(20, ACTIVITY_PAUSED, "a")))
        assertEquals(7 * min, r["a"])
    }

    @Test fun shutdownEndsEverything() {
        val r = totals(listOf(ev(0, ACTIVITY_RESUMED, "a"), ev(3, DEVICE_SHUTDOWN, "android", null)))
        assertEquals(3 * min, r["a"])
    }

    @Test fun splitScreenCountsBothApps() {
        val r = totals(listOf(
            ev(0, ACTIVITY_RESUMED, "a"), ev(0, ACTIVITY_RESUMED, "b"),
            ev(10, ACTIVITY_PAUSED, "b"), ev(15, ACTIVITY_PAUSED, "a"),
        ))
        assertEquals(15 * min, r["a"])
        assertEquals(10 * min, r["b"])
    }

    @Test fun stillOpenIsCountedUntilNow() {
        val r = totals(listOf(ev(990, ACTIVITY_RESUMED, "a")), end = 1_000 * min)
        assertEquals(10 * min, r["a"])
    }

    @Test fun ignoredPackagesDontCount() {
        val r = totals(listOf(ev(0, ACTIVITY_RESUMED, "launcher"), ev(5, ACTIVITY_PAUSED, "launcher")), ignored = setOf("launcher"))
        assertEquals(null, r["launcher"])
    }

    @Test fun repeatedResumeOfSameScreenDoesNotRestartTheClock() {
        val r = totals(listOf(ev(0, ACTIVITY_RESUMED, "a"), ev(5, ACTIVITY_RESUMED, "a"), ev(10, ACTIVITY_PAUSED, "a")))
        assertEquals(10 * min, r["a"])
    }

    @Test fun pauseWithoutResumeIsIgnored() {
        val r = totals(listOf(ev(5, ACTIVITY_PAUSED, "a"), ev(6, ACTIVITY_STOPPED, "a")))
        assertEquals(null, r["a"])
    }
}

class UsageMergeTest {
    @Test fun recountReplacesInsteadOfAdding() {
        val saved = mapOf(1L to mapOf("a" to 10L))
        val r = UsageMerge.merge(saved, mapOf(1L to mapOf("a" to 15L)))
        assertEquals(15L, r[1]!!["a"])
    }

    @Test fun aDayNeverShrinksWhenAndroidForgotPartOfIt() {
        val saved = mapOf(1L to mapOf("a" to 40L, "b" to 5L))
        val r = UsageMerge.merge(saved, mapOf(1L to mapOf("a" to 12L)))
        assertEquals(40L, r[1]!!["a"])
        assertEquals(5L, r[1]!!["b"])
    }

    @Test fun removedAppsStay() {
        val saved = mapOf(1L to mapOf("gone" to 30L), 2L to mapOf("gone" to 20L))
        val r = UsageMerge.merge(saved, mapOf(2L to mapOf("other" to 7L)))
        assertEquals(30L, r[1]!!["gone"])
        assertEquals(20L, r[2]!!["gone"])
        assertEquals(7L, r[2]!!["other"])
    }
}
