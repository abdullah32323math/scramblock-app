package com.scramblock.app.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.scramblock.app.admin.Owner
import com.scramblock.app.data.AppState
import com.scramblock.app.data.Store
import com.scramblock.app.guard.Perms
import com.scramblock.app.ui.components.Backdrop
import com.scramblock.app.ui.components.GhostButton
import com.scramblock.app.ui.components.Panel
import com.scramblock.app.ui.components.ScreenHeader
import com.scramblock.app.ui.components.SectionLabel
import com.scramblock.app.ui.components.StatTile
import com.scramblock.app.ui.components.ToggleRow
import com.scramblock.app.ui.components.formatLocalTime
import com.scramblock.app.ui.components.rememberResumeTick
import com.scramblock.app.ui.theme.Palette
import com.scramblock.app.unlock.ForgotPasswordFlow

@Composable
fun ProfileScreen(state: AppState) {
    val context = LocalContext.current
    val tick = rememberResumeTick()
    val inSession = Store.activeSession() != null
    val access = remember(tick) { Perms.accessibilityOn(context) }
    val usage = remember(tick) { Perms.usageAccessOn(context) }
    val overlay = remember(tick) { Perms.overlayOn(context) }
    val admin = remember(tick, state) { Owner.isAdmin(context) }
    val battery = remember(tick) { Perms.batteryUnrestricted(context) }
    val notif = remember(tick) { Perms.notificationsAllowed(context) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var changePw by remember { mutableStateOf(false) }
    var forgotPw by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var confirmRemoveAdmin by remember { mutableStateOf(false) }
    var insights by rememberSaveable { mutableStateOf(false) }
    if (insights) {
        InsightsScreen(state) { insights = false }
        return
    }
    var hardUninstall by rememberSaveable { mutableStateOf(false) }
    if (hardUninstall) {
        com.scramblock.app.unlock.HardUninstallFlow { hardUninstall = false }
        return
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
        Spacer(Modifier.height(18.dp))
        ScreenHeader("You", "Your record.")
        Spacer(Modifier.height(18.dp))
        val st = state.stats
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("${st.streak}", "Day streak", Modifier.weight(1f), accent = Palette.Gold)
            StatTile("${st.bestStreak}", "Best streak", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("${st.completed}", "Kept", Modifier.weight(1f), accent = Palette.Success)
            StatTile("${st.broken}", "Broken", Modifier.weight(1f), accent = Palette.Danger)
            StatTile(com.scramblock.app.ui.components.formatFocus(st.focusMinutes), "Focused", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("${st.blockedAttempts}", "Urges blocked", Modifier.weight(1f))
            StatTile("${Store.emergenciesLeft()} of 2", "Emergencies left", Modifier.weight(1f), accent = Palette.Calm)
        }
        Spacer(Modifier.height(12.dp))
        Panel(Modifier.fillMaxWidth(), onClick = { insights = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Insights", style = MaterialTheme.typography.titleMedium, color = Palette.Bone)
                    Text("Screen time, most used apps and focus, in graphs.", style = MaterialTheme.typography.bodyMedium, color = Palette.Steel)
                }
                Text("Open", style = MaterialTheme.typography.labelLarge, color = Palette.Gold)
            }
        }
        Store.nextEmergencyAt()?.let {
            Spacer(Modifier.height(6.dp))
            Text("Next emergency unlock returns ${formatLocalTime(it - com.scramblock.app.data.TrustedClock.now() + System.currentTimeMillis())}.",
                style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim)
        }

        Spacer(Modifier.height(28.dp))
        SectionLabel("Protection")
        Spacer(Modifier.height(10.dp))
        PermissionCard("Accessibility service", "Closes blocked apps and sites, guards Settings.", access, "Turn on") { Perms.openAccessibility(context) }
        Spacer(Modifier.height(10.dp))
        PermissionCard("Device admin", "Blocks uninstalling while anything is blocked.", admin, "Activate") { Perms.requestAdmin(context) }
        Spacer(Modifier.height(10.dp))
        PermissionCard("Unrestricted battery", "Keeps the guard awake.", battery, "Allow") { Perms.requestBattery(context) }
        Spacer(Modifier.height(10.dp))
        PermissionCard("Notifications", "Time left and session results.", notif, "Allow") {
            if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        Spacer(Modifier.height(28.dp))
        SectionLabel("Rules")
        Spacer(Modifier.height(4.dp))
        Panel(Modifier.fillMaxWidth()) {
            ToggleRow("Block the Play Store", "No installing or browsing apps while locked.", state.settings.blockPlayStoreInSession, enabled = !inSession) { on ->
                Store.update { it.copy(settings = it.settings.copy(blockPlayStoreInSession = on)) }
            }
            ToggleRow("Block developer options", "Closes the ADB and USB debugging back door.", state.settings.blockDeveloperOptions, enabled = !inSession) { on ->
                Store.update { it.copy(settings = it.settings.copy(blockDeveloperOptions = on)) }
            }
            ToggleRow("Block reset pages", "Closes factory reset in Settings.", state.settings.blockFactoryResetPage, enabled = !inSession) { on ->
                Store.update { it.copy(settings = it.settings.copy(blockFactoryResetPage = on)) }
            }
            Text("Settings stays usable. Whenever a session, a forbidden app or a forbidden website is active, the pages that could stop, clear, uninstall or switch off Scramblock close. During a session, date and time closes too.",
                style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim, modifier = Modifier.padding(top = 6.dp))
        }

        Spacer(Modifier.height(28.dp))
        SectionLabel("Account")
        Spacer(Modifier.height(10.dp))
        GhostButton("Change password", Modifier.fillMaxWidth(), enabled = !inSession) { changePw = true }
        if (!inSession) Text("Changing it takes 45 seconds of breathing, then your current password in the one real box of ten moving boxes.",
            style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(10.dp))
        GhostButton(if (state.resetWaitStart != null) "Continue password reset" else "Forgot password",
            Modifier.fillMaxWidth(), color = Palette.Gold) { forgotPw = true }
        Spacer(Modifier.height(10.dp))
        GhostButton("Prepare to uninstall", Modifier.fillMaxWidth(),
            enabled = !inSession && !state.hasLongTermBlocks && admin, color = Palette.Steel) {
            confirmRemoveAdmin = true
        }
        Text(
            when {
                inSession -> "Changing your password and uninstalling are locked until your session ends. Forgot password still works, but the session keeps running."
                state.hasLongTermBlocks -> "Uninstalling is locked while you have forbidden apps, websites or Settings pages. Remove them first."
                else -> "Uninstalling needs device admin switched off first. It can only be done outside a session."
            },
            style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim, modifier = Modifier.padding(top = 6.dp)
        )
        Spacer(Modifier.height(10.dp))
        GhostButton(if (state.hardUninstallStart != null) "Continue hard uninstall" else "Hard uninstall",
            Modifier.fillMaxWidth(), color = Palette.Danger) { hardUninstall = true }
        Text("Works any time, even during a session: a wait, a breathing exercise, then typing two paragraphs of nonsense words exactly. It ends your session and clears your forbidden lists.",
            style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(28.dp))
        // Long-press shows the last blocks, to trace a wrong one.
        Text(
            "Scramblock ${com.scramblock.app.BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim,
            modifier = Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures(onLongPress = { showLog = true }) }
                .padding(vertical = 8.dp)
        )
        Spacer(Modifier.height(24.dp))
    }

    if (showLog) {
        val entries = remember { com.scramblock.app.guard.DecisionLog.entries(context) }
        val fmt = remember { java.text.SimpleDateFormat("MMM d HH:mm:ss", java.util.Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { showLog = false },
            containerColor = Palette.Graphite,
            title = { Text("Last blocks", color = Palette.Bone) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (entries.isEmpty()) Text("Nothing has been closed yet.", color = Palette.Steel)
                    entries.forEach { e ->
                        SelectionContainer {
                            Text("${fmt.format(java.util.Date(e.at))}\n${e.pkg}\n${e.reason}: ${e.why}",
                                color = Palette.Steel, fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 6.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLog = false }) { Text("Close", color = Palette.Gold) } },
            dismissButton = {
                TextButton(onClick = { com.scramblock.app.guard.DecisionLog.clear(context); showLog = false }) { Text("Clear", color = Palette.Steel) }
            },
        )
    }

    if (changePw) {
        Dialog(onDismissRequest = { changePw = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            com.scramblock.app.unlock.ChangePasswordFlow(onClose = { changed ->
                changePw = false
                if (changed) Toast.makeText(context, "Password changed.", Toast.LENGTH_SHORT).show()
            })
        }
    }

    if (forgotPw) {
        Dialog(onDismissRequest = { forgotPw = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            ForgotPasswordFlow(onClose = { changed ->
                forgotPw = false
                if (changed) Toast.makeText(context, "New password set.", Toast.LENGTH_SHORT).show()
            })
        }
    }

    if (confirmRemoveAdmin) {
        AlertDialog(
            onDismissRequest = { confirmRemoveAdmin = false },
            containerColor = Palette.Graphite,
            title = { Text("Switch off uninstall protection?", color = Palette.Bone) },
            text = { Text("Scramblock can then be uninstalled. You can switch it back on any time.", color = Palette.Steel) },
            confirmButton = {
                TextButton(onClick = { Owner.removeAdmin(context); confirmRemoveAdmin = false }) { Text("Switch off", color = Palette.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmRemoveAdmin = false }) { Text("Keep it", color = Palette.Gold) } }
        )
    }
}
