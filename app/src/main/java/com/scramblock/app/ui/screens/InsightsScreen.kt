package com.scramblock.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.scramblock.app.data.AppState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.scramblock.app.data.UsageHistory
import com.scramblock.app.data.Vault
import com.scramblock.app.ui.components.NoPasteZone
import com.scramblock.app.ui.components.typedByHand
import kotlinx.coroutines.delay
import com.scramblock.app.data.AppUsage
import com.scramblock.app.data.UsageInsights
import com.scramblock.app.data.UsageReport
import com.scramblock.app.guard.Perms
import com.scramblock.app.ui.components.ChoiceChip
import com.scramblock.app.ui.components.GhostButton
import com.scramblock.app.ui.components.Panel
import com.scramblock.app.ui.components.PrimaryButton
import com.scramblock.app.ui.components.ScreenHeader
import com.scramblock.app.ui.components.SectionLabel
import com.scramblock.app.ui.components.StatTile
import com.scramblock.app.ui.components.formatFocus
import com.scramblock.app.ui.components.rememberResumeTick
import com.scramblock.app.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * Screen time and focus graphs. Screen time comes from Android's usage records, read when this screen
 * is shown, and is kept in Scramblock's own history on the phone (see [UsageInsights]).
 */
@Composable
fun InsightsScreen(state: AppState, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val tick = rememberResumeTick()
    val usageOn = remember(tick) { Perms.usageAccessOn(context) }
    var report by remember { mutableStateOf<UsageReport?>(null) }
    var loading by remember { mutableStateOf(true) }
    var week by rememberSaveable { mutableStateOf(false) }
    var clearAsk by remember { mutableStateOf(false) }
    var cleared by remember { mutableIntStateOf(0) }

    LaunchedEffect(tick, usageOn, cleared) {
        if (usageOn) {
            loading = report == null
            report = withContext(Dispatchers.IO) { UsageInsights.read(context) }
        }
        loading = false
    }

    val today = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
    val last7 = (today - 6..today).toList()

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
        Spacer(Modifier.height(18.dp))
        GhostButton("Back", onClick = onBack)
        Spacer(Modifier.height(12.dp))
        ScreenHeader("Insights", "Where your time goes.")
        Spacer(Modifier.height(20.dp))

        SectionLabel("Screen time")
        Spacer(Modifier.height(10.dp))
        val r = report
        when {
            !usageOn -> Panel(Modifier.fillMaxWidth()) {
                Text("See your screen time", style = MaterialTheme.typography.titleMedium, color = Palette.Bone)
                Spacer(Modifier.height(6.dp))
                Text("Allow Usage access to see which apps take your time. Scramblock keeps a daily total per app on this phone, so the numbers stay even after an app is uninstalled. Nothing leaves the phone.",
                    style = MaterialTheme.typography.bodyMedium, color = Palette.Steel)
                Spacer(Modifier.height(14.dp))
                PrimaryButton("Allow Usage access", Modifier.fillMaxWidth()) { Perms.openUsageAccess(context) }
            }
            loading -> Panel(Modifier.fillMaxWidth()) {
                Text("Reading your screen time…", style = MaterialTheme.typography.bodyMedium, color = Palette.Steel)
            }
            r == null -> Panel(Modifier.fillMaxWidth()) {
                Text("This phone didn't share its usage records just now. Try again in a moment.",
                    style = MaterialTheme.typography.bodyMedium, color = Palette.Steel)
            }
            else -> {
                val todayMs = r.days.lastOrNull()?.second ?: 0L
                val avgMs = r.days.filter { it.first !in r.noRecordDays }.map { it.second }.average().takeIf { !it.isNaN() }?.toLong() ?: 0L
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile(formatDuration(todayMs), "Today", Modifier.weight(1f), accent = Palette.Gold)
                    StatTile(formatDuration(avgMs), "Daily average", Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Panel(Modifier.fillMaxWidth()) {
                    Text("Last 7 days", style = MaterialTheme.typography.titleMedium, color = Palette.Bone)
                    Spacer(Modifier.height(14.dp))
                    LineChart(
                        values = r.days.map { it.second.toFloat() },
                        labels = r.days.map { dayLabel(it.first, today) },
                        valueText = { compactDuration(it.toLong()) },
                        highlightLast = true,
                        missing = r.days.mapIndexedNotNull { i, d -> if (d.first in r.noRecordDays) i else null }.toSet(),
                    )
                    if (r.noRecordDays.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Android keeps detailed usage records for only a few days. A dash marks a day it no longer has.",
                            style = MaterialTheme.typography.bodySmall, color = Palette.SteelDim)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Panel(Modifier.fillMaxWidth()) {
                    Text("Most used apps", style = MaterialTheme.typography.titleMedium, color = Palette.Bone)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChip("Today", !week, Modifier.weight(1f), compact = true) { week = false }
                        ChoiceChip("This week", week, Modifier.weight(1f), compact = true) { week = true }
                    }
                    Spacer(Modifier.height(14.dp))
                    val apps = if (week) r.topWeek else r.topToday
                    if (apps.isEmpty()) Text("No app used for more than a minute yet.", style = MaterialTheme.typography.bodyMedium, color = Palette.Steel)
                    else AppBars(apps, blocked = state.blockedApps)
                }
                Spacer(Modifier.height(10.dp))
                GhostButton("Clear usage data", Modifier.fillMaxWidth(), color = Palette.Steel) { clearAsk = true }
            }
        }

        Spacer(Modifier.height(28.dp))
        SectionLabel("Focus")
        Spacer(Modifier.height(10.dp))
        val st = state.stats
        val focus = last7.map { (st.focusByDay[it] ?: 0L).toFloat() }
        val blocked = last7.map { (st.blockedByDay[it] ?: 0L).toFloat() }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(formatFocus(focus.sum().toLong()), "Focused this week", Modifier.weight(1f), accent = Palette.Calm)
            StatTile("${blocked.sum().toLong()}", "Urges blocked this week", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Panel(Modifier.fillMaxWidth()) {
            Text("Focused time per day", style = MaterialTheme.typography.titleMedium, color = Palette.Bone)
            Spacer(Modifier.height(14.dp))
            LineChart(focus, last7.map { dayLabel(it, today) }, { formatFocus(it.toLong()) }, color = Palette.Calm, emptyText = "No focused time this week yet")
        }
        Spacer(Modifier.height(12.dp))
        Panel(Modifier.fillMaxWidth()) {
            Text("Urges blocked per day", style = MaterialTheme.typography.titleMedium, color = Palette.Bone)
            Spacer(Modifier.height(14.dp))
            LineChart(blocked, last7.map { dayLabel(it, today) }, { it.toLong().toString() }, color = Palette.Danger, emptyText = "No urges blocked this week")
        }
        Spacer(Modifier.height(8.dp))
        Text("Daily focus and blocked counts are kept from this version on.", style = MaterialTheme.typography.bodySmall, color = Palette.SteelDim)
        Spacer(Modifier.height(32.dp))
    }

    if (clearAsk) ClearUsageDialog(onDone = { ok ->
        clearAsk = false
        if (ok) { UsageHistory.clear(context); report = null; cleared++ }
    })
}

/** Confirms once and asks for the password before clearing screen time history. */
@Composable
private fun ClearUsageDialog(onDone: (Boolean) -> Unit) {
    var typed by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var attempts by remember { mutableIntStateOf(0) }
    var cooldown by remember { mutableIntStateOf(0) }
    LaunchedEffect(cooldown) { if (cooldown > 0) { delay(1000); cooldown-- } }
    fun submit() {
        if (cooldown > 0 || typed.isEmpty()) return
        if (Vault.verify(typed)) onDone(true) else {
            attempts++; typed = ""; error = "Wrong password."
            cooldown = (5 shl (attempts - 1).coerceAtMost(4)).coerceAtMost(60)
        }
    }
    AlertDialog(
        onDismissRequest = { onDone(false) },
        containerColor = Palette.Graphite,
        title = { Text("Clear usage data?", color = Palette.Bone) },
        text = {
            Column {
                Text("This deletes the screen time per app and day that Scramblock has kept, including apps you've uninstalled. " +
                    "Your streak, kept and broken sessions, focused minutes and urges blocked stay. Type your password to clear it.",
                    color = Palette.Steel, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                NoPasteZone {
                    OutlinedTextField(
                        value = typed, onValueChange = { if (typedByHand(typed, it)) { typed = it.take(14); error = null } }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        isError = error != null,
                        supportingText = { Text(error ?: " ") },
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Gold, unfocusedBorderColor = Palette.Line, cursorColor = Palette.Gold),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = typed.isNotEmpty() && cooldown == 0, onClick = ::submit) {
                Text(if (cooldown > 0) "Wait ${cooldown}s" else "Clear", color = Palette.Danger)
            }
        },
        dismissButton = { TextButton(onClick = { onDone(false) }) { Text("Cancel", color = Palette.Steel) } }
    )
}

/**
 * Seven days as a line: a dot and its value for each day, today picked out, a baseline at zero.
 * Days in [missing] have no record and break the line. An all-zero week shows [emptyText].
 */
@Composable
private fun LineChart(
    values: List<Float>,
    labels: List<String>,
    valueText: (Float) -> String,
    color: Color = Palette.Gold,
    highlightLast: Boolean = true,
    missing: Set<Int> = emptySet(),
    emptyText: String = "Nothing this week yet",
) {
    val measurer = rememberTextMeasurer()
    val valueStyle = MaterialTheme.typography.labelSmall.copy(color = Palette.Steel)
    val todayStyle = MaterialTheme.typography.labelMedium.copy(color = Palette.Bone)
    val known = values.filterIndexed { i, _ -> i !in missing }
    val max = known.maxOrNull()?.takeIf { it > 0f } ?: 1f
    val empty = known.all { it <= 0f }
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(150.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val n = values.size.coerceAtLeast(1)
                val slot = size.width / n
                val top = 30.dp.toPx()
                val base = size.height - 8.dp.toPx()
                fun x(i: Int) = slot * (i + 0.5f)
                fun y(v: Float) = base - (base - top) * (v / max).coerceIn(0f, 1f)
                drawLine(Palette.Line, Offset(0f, base), Offset(size.width, base), strokeWidth = 1.dp.toPx())
                if (empty) return@Canvas
                // soft fill under each continuous stretch, then the line itself
                var i = 0
                while (i < values.size) {
                    if (i in missing) { i++; continue }
                    var j = i
                    while (j + 1 < values.size && (j + 1) !in missing) j++
                    if (j > i) {
                        val line = Path().apply { moveTo(x(i), y(values[i])); for (k in i + 1..j) lineTo(x(k), y(values[k])) }
                        val fill = Path().apply { addPath(line); lineTo(x(j), base); lineTo(x(i), base); close() }
                        drawPath(fill, color.copy(alpha = 0.12f))
                        drawPath(line, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    i = j + 1
                }
                values.forEachIndexed { k, v ->
                    if (k in missing) return@forEachIndexed
                    val today = highlightLast && k == values.lastIndex
                    val c = Offset(x(k), y(v))
                    if (today) {
                        drawCircle(color.copy(alpha = 0.25f), radius = 9.dp.toPx(), center = c)
                        drawCircle(color, radius = 5.dp.toPx(), center = c)
                    } else {
                        drawCircle(Palette.Graphite, radius = 4.dp.toPx(), center = c)
                        drawCircle(color, radius = 3.dp.toPx(), center = c)
                    }
                }
                values.forEachIndexed { k, v ->
                    val today = highlightLast && k == values.lastIndex
                    val txt = if (k in missing) "–" else valueText(v)
                    val layout = measurer.measure(txt, if (today) todayStyle else valueStyle, maxLines = 1)
                    val py = if (k in missing) base - 4.dp.toPx() else y(v)
                    val tx = (x(k) - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
                    val ty = (py - 10.dp.toPx() - layout.size.height).coerceAtLeast(0f)
                    drawText(layout, topLeft = Offset(tx, ty))
                }
            }
            if (empty) Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim,
                modifier = Modifier.align(Alignment.Center))
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, l ->
                Text(l, style = MaterialTheme.typography.labelSmall,
                    color = if (highlightLast && i == labels.lastIndex) Palette.Bone else Palette.SteelDim,
                    maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** One horizontal bar per app, longest first. Apps on the blocked list are marked. */
@Composable
private fun AppBars(apps: List<AppUsage>, blocked: Set<String>) {
    val max = apps.maxOf { it.ms }.coerceAtLeast(1L).toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        apps.forEach { a ->
            val isBlocked = a.pkg in blocked
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(a.label, style = MaterialTheme.typography.bodyLarge, color = Palette.Bone,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (a.removed) {
                        Text("REMOVED", style = MaterialTheme.typography.labelSmall, color = Palette.SteelDim)
                        Spacer(Modifier.width(8.dp))
                    } else if (isBlocked) {
                        Text("BLOCKED", style = MaterialTheme.typography.labelSmall, color = Palette.Danger)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(formatDuration(a.ms), style = MaterialTheme.typography.labelLarge, color = Palette.Steel)
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Palette.Slate)) {
                    Box(Modifier.fillMaxWidth(a.ms / max).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                        .background(if (isBlocked) Palette.Danger else Palette.Gold))
                }
            }
        }
    }
}

private fun dayLabel(epochDay: Long, today: Long): String =
    if (epochDay == today) "Today"
    else LocalDate.ofEpochDay(epochDay).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())

/** Short form for the small labels on the chart: 45m, 2h, 2.5h. */
private fun compactDuration(ms: Long): String {
    val m = ms / 60_000
    if (m < 60) return "${m}m"
    val tenths = (m * 10 + 30) / 60
    return if (tenths % 10 == 0L) "${tenths / 10}h" else "${tenths / 10}.${tenths % 10}h"
}

private fun formatDuration(ms: Long): String {
    val m = ms / 60_000
    return when {
        m < 1 -> "0m"
        m < 60 -> "${m}m"
        m % 60 == 0L -> "${m / 60}h"
        else -> "${m / 60}h ${m % 60}m"
    }
}
