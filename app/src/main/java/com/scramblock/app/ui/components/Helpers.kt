package com.scramblock.app.ui.components

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.scramblock.app.data.TrustedClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Trusted time, refreshed every second, for countdowns. */
@Composable
fun rememberTrustedNow(): State<Long> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Ticks only while the screen is visible, so a backgrounded app costs no battery.
    return produceState(TrustedClock.now(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { value = TrustedClock.now(); delay(1000) }
        }
    }
}

/** A number that changes every time the screen comes back to the front, to re-check permissions. */
@Composable
fun rememberResumeTick(): Int {
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return tick
}

fun formatClock(ms: Long): String {
    val s = (ms.coerceAtLeast(0) + 999) / 1000
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

fun formatLocalTime(ms: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

fun formatMinuteOfDay(min: Int): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(java.time.LocalTime.of((min / 60) % 24, min % 60))

data class AppEntry(val pkg: String, val label: String, val icon: ImageBitmap?)

/** Apps with a launcher icon, sorted by name. Loaded off the main thread. */
@Composable
fun rememberInstalledApps(): State<List<AppEntry>?> {
    val context = LocalContext.current
    return produceState<List<AppEntry>?>(null) {
        value = withContext(Dispatchers.IO) { loadApps(context) }
    }
}

fun loadApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val acts = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_ALL)
    return acts.map { it.activityInfo.applicationInfo }
        .distinctBy { it.packageName }
        .filter { it.packageName != context.packageName }
        .map { ai ->
            val icon = try { pm.getApplicationIcon(ai).toBitmap(96, 96).asImageBitmap() } catch (_: Exception) { null }
            AppEntry(ai.packageName, pm.getApplicationLabel(ai).toString(), icon)
        }
        .sortedBy { it.label.lowercase() }
}

fun labelFor(context: Context, pkg: String): String? = try {
    context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString()
} catch (_: Exception) { null }

val disciplineLines = listOf(
    "Discipline is remembering what you want.",
    "The urge is loud. It is also temporary.",
    "You set this lock with a clear head. Trust that version of you.",
    "Every no here builds the yes you care about.",
    "Strength is quiet. Sometimes it looks like waiting.",
    "Not now is a complete answer.",
    "Hold the line. The feeling passes.",
    "Small promises kept make a strong mind.",
)

/** Focused time for the stat tiles: "25m" under an hour, "1h 25m" above, "12h" past ten hours. */
fun formatFocus(minutes: Long): String = when {
    minutes < 60 -> "${minutes}m"
    minutes < 600 -> if (minutes % 60 == 0L) "${minutes / 60}h" else "${minutes / 60}h ${minutes % 60}m"
    else -> "${minutes / 60}h"
}
