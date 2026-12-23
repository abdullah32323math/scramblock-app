package com.scramblock.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scramblock.app.R
import com.scramblock.app.admin.Owner
import com.scramblock.app.data.AppState
import com.scramblock.app.data.Catalog
import com.scramblock.app.data.SessionMode
import com.scramblock.app.data.Store
import com.scramblock.app.guard.Engine
import com.scramblock.app.guard.Notifications
import com.scramblock.app.guard.Perms
import com.scramblock.app.ui.StartUnlock
import com.scramblock.app.ui.components.ChoiceChip
import com.scramblock.app.ui.components.GhostButton
import com.scramblock.app.ui.components.LogoMark
import com.scramblock.app.ui.components.Panel
import com.scramblock.app.ui.components.PrimaryButton
import com.scramblock.app.ui.components.ProgressRing
import com.scramblock.app.ui.components.SectionLabel
import com.scramblock.app.ui.components.StatTile
import com.scramblock.app.ui.components.disciplineLines
import com.scramblock.app.ui.components.formatClock
import com.scramblock.app.ui.components.formatLocalTime
import com.scramblock.app.ui.components.rememberResumeTick
import com.scramblock.app.ui.components.rememberTrustedNow
import com.scramblock.app.ui.theme.Palette
import com.scramblock.app.unlock.UnlockPurpose

private val presets = listOf(
    "25m" to 25L, "1h" to 60L, "2h" to 120L, "4h" to 240L, "8h" to 480L, "1 day" to 1440L,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusScreen(state: AppState, startUnlock: StartUnlock) {
    val context = LocalContext.current
    val now by rememberTrustedNow()
    val session = state.session?.takeIf { now < it.endAt }
    val tick = rememberResumeTick()
    val protectedOk = remember(tick) { Perms.protectionOk(context) }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LogoMark(34.dp)
            Spacer(Modifier.width(10.dp))
            Text(context.getString(R.string.app_name).uppercase(), style = MaterialTheme.typography.labelMedium, color = Palette.Bone)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Outlined.Bolt, null, tint = Palette.Gold, modifier = Modifier.padding(end = 4.dp))
            Text("${state.stats.streak} day streak", style = MaterialTheme.typography.labelLarge, color = Palette.Gold)
        }
        Spacer(Modifier.height(20.dp))

        if (!protectedOk) {
            Panel(Modifier.fillMaxWidth(), border = Palette.Danger.copy(alpha = 0.5f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.WarningAmber, null, tint = Palette.Danger)
                    Spacer(Modifier.width(10.dp))
                    Text("Protection is incomplete. Turn on the accessibility service and device admin in the You tab.",
                        style = MaterialTheme.typography.bodyMedium, color = Palette.Bone)
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        if (session != null) ActiveSession(state, now, startUnlock) else IdleSession(state)

        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("${state.stats.completed}", "Kept", Modifier.weight(1f), accent = Palette.Gold)
            StatTile(com.scramblock.app.ui.components.formatFocus(state.stats.focusMinutes), "Focused", Modifier.weight(1f))
            StatTile("${state.stats.bestStreak}", "Best streak", Modifier.weight(1f))
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun ActiveSession(state: AppState, now: Long, startUnlock: StartUnlock) {
    val s = state.session ?: return
    val remaining = s.endAt - now
    val progress = remaining.toFloat() / s.durationMs.coerceAtLeast(1)
    val line = remember(s.id) { disciplineLines.random() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        ProgressRing(progress, 290.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.Lock, null, tint = Palette.Gold)
                Spacer(Modifier.height(6.dp))
                Text(formatClock(remaining), fontSize = 44.sp, fontFamily = FontFamily.SansSerif,
                    style = MaterialTheme.typography.displayMedium, color = Palette.Bone)
                Spacer(Modifier.height(2.dp))
                SectionLabel("Locked in")
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(line, style = MaterialTheme.typography.titleMedium, color = Palette.Bone, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        val what = if (s.mode == SessionMode.PHONE) "Whole phone locked, ${s.allowed.size} apps allowed"
        else "${s.blocked.size} apps and ${s.sites.size} sites blocked"
        Text("$what. Ends ${formatLocalTime(System.currentTimeMillis() + remaining)}.",
            style = MaterialTheme.typography.bodyMedium, color = Palette.Steel, textAlign = TextAlign.Center)
        Spacer(Modifier.height(22.dp))
        val left = Store.emergenciesLeft(now)
        GhostButton("Emergency unlock ($left left this week)", Modifier.fillMaxWidth(), enabled = left > 0, color = Palette.Calm) {
            startUnlock(UnlockPurpose.EMERGENCY, null)
        }
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = { startUnlock(UnlockPurpose.END_SESSION, null) }) {
            Text("Break my commitment", color = Palette.Danger.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdleSession(state: AppState) {
    val context = LocalContext.current
    var minutes by rememberSaveable { mutableLongStateOf(60L) }
    var custom by rememberSaveable { mutableStateOf(false) }
    var slider by remember { mutableFloatStateOf(60f) }
    var mode by rememberSaveable { mutableStateOf(state.settings.defaultMode) }
    var confirm by remember { mutableStateOf(false) }

    val sites = (state.sites + state.blockedApps.flatMap { Catalog.appSites[it].orEmpty() }).size
    val nothingToBlock = mode == SessionMode.APPS && state.blockedApps.isEmpty() && state.sites.isEmpty()

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        ProgressRing(1f, 230.dp, color = Palette.GoldDeep) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Notifications.formatRemaining(minutes * 60_000), style = MaterialTheme.typography.displayMedium, color = Palette.Bone)
                SectionLabel("Ready")
            }
        }
    }
    Spacer(Modifier.height(22.dp))
    SectionLabel("Duration", color = Palette.Steel)
    Spacer(Modifier.height(10.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        presets.forEach { (label, m) ->
            ChoiceChip(label, !custom && minutes == m) { custom = false; minutes = m }
        }
        ChoiceChip("Custom", custom) { custom = true; minutes = slider.toLong() }
    }
    if (custom) {
        Spacer(Modifier.height(8.dp))
        Slider(
            value = slider, onValueChange = { slider = it; minutes = ((it / 5).toLong() * 5).coerceAtLeast(5) },
            valueRange = 5f..(7 * 24 * 60f),
            colors = SliderDefaults.colors(thumbColor = Palette.Gold, activeTrackColor = Palette.Gold, inactiveTrackColor = Palette.Slate)
        )
        Text("5 minutes to 7 days", style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim)
    }
    Spacer(Modifier.height(18.dp))
    SectionLabel("Mode", color = Palette.Steel)
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoiceChip("Chosen apps", mode == SessionMode.APPS, Modifier.weight(1f)) { mode = SessionMode.APPS }
        ChoiceChip("Whole phone", mode == SessionMode.PHONE, Modifier.weight(1f)) { mode = SessionMode.PHONE }
    }
    Spacer(Modifier.height(8.dp))
    Text(
        if (mode == SessionMode.APPS) "${state.blockedApps.size} apps and $sites websites will be blocked."
        else "Everything is blocked except the ${state.allowedApps.size} apps you allow. Emergency calls always work.",
        style = MaterialTheme.typography.bodyMedium, color = Palette.Steel
    )
    Spacer(Modifier.height(20.dp))
    PrimaryButton("Lock in", Modifier.fillMaxWidth(), enabled = !nothingToBlock, icon = Icons.Outlined.Lock) { confirm = true }
    if (nothingToBlock) {
        Spacer(Modifier.height(6.dp))
        Text("Pick apps or websites in the Blocks tab first.", style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim)
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = Palette.Graphite,
            title = { Text("Lock in for ${Notifications.formatRemaining(minutes * 60_000)}?", color = Palette.Bone) },
            text = {
                Text("Once it starts, the only ways out are the scramble or an emergency unlock. Scramblock can't be uninstalled until it ends.",
                    color = Palette.Steel)
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    Engine.startSession(context, minutes * 60_000, mode)
                }) { Text("I commit", color = Palette.Gold) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Not yet", color = Palette.Steel) } }
        )
    }
}
