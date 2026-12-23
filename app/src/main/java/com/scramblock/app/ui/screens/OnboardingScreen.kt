package com.scramblock.app.ui.screens

import android.Manifest
import android.os.Build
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.scramblock.app.R
import com.scramblock.app.admin.Owner
import com.scramblock.app.data.Store
import com.scramblock.app.data.Vault
import com.scramblock.app.guard.GuardService
import com.scramblock.app.guard.Perms
import com.scramblock.app.ui.components.Backdrop
import com.scramblock.app.ui.components.GhostButton
import com.scramblock.app.ui.components.LogoMark
import com.scramblock.app.ui.components.Panel
import com.scramblock.app.ui.components.PrimaryButton
import com.scramblock.app.ui.components.ScreenHeader
import com.scramblock.app.ui.components.rememberResumeTick
import com.scramblock.app.ui.theme.Palette

@Composable
fun OnboardingScreen() {
    var step by rememberSaveable { mutableIntStateOf(if (Vault.isSet) 2 else 0) }
    Backdrop {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 24.dp)
        ) {
            when (step) {
                0 -> WelcomeStep { step = 1 }
                1 -> PasswordSetup(onDone = { step = 2 })
                else -> PermissionsStep()
            }
        }
    }
}

@Composable
private fun WelcomeStep(onNext: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        LogoMark(132.dp)
        Spacer(Modifier.height(28.dp))
        Text(LocalContext.current.getString(R.string.app_name).uppercase(), style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
        Spacer(Modifier.height(12.dp))
        Text("Your word.\nLocked in.", style = MaterialTheme.typography.displayLarge, color = Palette.Bone, textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        Text(
            "Choose what distracts you. Start a session. Until it ends, those apps stay shut. " +
                "Breaking out takes a warning, 45 seconds of breathing and a scrambled password. Most urges pass long before that.",
            style = MaterialTheme.typography.bodyLarge, color = Palette.Steel, textAlign = TextAlign.Center
        )
        Spacer(Modifier.weight(1.2f))
        PrimaryButton("Begin", Modifier.fillMaxWidth(), onClick = onNext)
        Spacer(Modifier.height(24.dp))
    }
}

/** Password rules: 3 to 14 characters, letters and digits mixed. Reused to change the password later. */
@Composable
fun PasswordSetup(onDone: () -> Unit, title: String = "Forge your key.", requireCurrent: Boolean = false, eyebrow: String? = null) {
    var current by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(32.dp))
        ScreenHeader(eyebrow ?: if (requireCurrent) "Password" else "Step 1 of 2", title,
            subtitle = "This password locks your sessions. To break one early, you'll solve a puzzle made from its letters, then type it into the one real box.")
        Spacer(Modifier.height(28.dp))
        if (requireCurrent) {
            PwField(current, { current = it }, "Current password")
            Spacer(Modifier.height(12.dp))
        }
        PwField(pw, { pw = it; error = null }, "New password")
        Spacer(Modifier.height(12.dp))
        PwField(confirm, { confirm = it; error = null }, "Repeat it")
        Spacer(Modifier.height(18.dp))
        Rule("3 to 14 characters", pw.length in Vault.MIN_LENGTH..Vault.MAX_LENGTH)
        Rule("At least one letter", pw.any { it.isLetter() })
        Rule("At least one digit", pw.any { it.isDigit() })
        Rule("Only letters and digits", pw.isNotEmpty() && pw.all { it.isLetterOrDigit() && it.code < 128 })
        Rule("Both entries match", pw.isNotEmpty() && pw == confirm)
        Spacer(Modifier.height(10.dp))
        Text(error ?: "Pick something you'll remember. If you forget it, Forgot password in the You tab gets you a new one, slowly on purpose.",
            style = MaterialTheme.typography.bodyMedium, color = if (error != null) Palette.Danger else Palette.SteelDim)
        Spacer(Modifier.height(28.dp))
        PrimaryButton("Set password", Modifier.fillMaxWidth(), enabled = Vault.validate(pw) == null && pw == confirm) {
            when {
                requireCurrent && !Vault.verify(current) -> error = "The current password is wrong."
                else -> { Vault.setPassword(pw); onDone() }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PwField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value, onValueChange = { onChange(it.take(Vault.MAX_LENGTH)) }, singleLine = true,
        label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Palette.Gold, unfocusedBorderColor = Palette.Line, cursorColor = Palette.Gold,
            focusedLabelColor = Palette.Gold, focusedContainerColor = Palette.Graphite, unfocusedContainerColor = Palette.Graphite
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun Rule(text: String, ok: Boolean) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (ok) Icons.Filled.Check else Icons.Outlined.Circle, null,
            tint = if (ok) Palette.Success else Palette.SteelDim, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = if (ok) Palette.Bone else Palette.Steel)
    }
}

@Composable
private fun PermissionsStep() {
    val context = LocalContext.current
    val tick = rememberResumeTick()
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val access = remember(tick) { Perms.accessibilityOn(context) }
    val admin = remember(tick) { Owner.isAdmin(context) }
    val battery = remember(tick) { Perms.batteryUnrestricted(context) }
    val notif = remember(tick) { Perms.notificationsAllowed(context) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(32.dp))
        ScreenHeader("Step 2 of 2", "Arm the lock.",
            subtitle = "Each switch closes a way out. The first two are required.")
        Spacer(Modifier.height(24.dp))
        PermissionCard(
            "Accessibility service", "Sees which app or website is open and closes blocked ones. Also closes the Settings pages that could switch Scramblock off.",
            access, "Turn on"
        ) { Perms.openAccessibility(context) }
        if (!access && Build.VERSION.SDK_INT >= 33) {
            Text(
                "Switch greyed out? Android limits apps installed from a file. Tap \"App info\" below, open the menu in the top corner, " +
                    "choose \"Allow restricted settings\", then come back and turn it on.",
                style = MaterialTheme.typography.bodyMedium, color = Palette.Steel, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
            )
            GhostButton("App info", Modifier.fillMaxWidth()) { Perms.openAppInfo(context) }
        }
        Spacer(Modifier.height(12.dp))
        PermissionCard("Device admin", "Stops Scramblock from being uninstalled while anything is blocked.", admin, "Activate") {
            Perms.requestAdmin(context)
        }
        Spacer(Modifier.height(12.dp))
        PermissionCard("Unrestricted battery", "Stops Android from putting the guard to sleep.", battery, "Allow") {
            Perms.requestBattery(context)
        }
        Spacer(Modifier.height(12.dp))
        PermissionCard("Notifications", "Shows the time left and tells you when a session is done.", notif, "Allow") {
            if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        Spacer(Modifier.height(28.dp))
        PrimaryButton("Enter", Modifier.fillMaxWidth(), enabled = access && admin) {
            Store.update { it.copy(setupDone = true) }
            GuardService.start(context)
        }
        if (!(access && admin)) {
            Spacer(Modifier.height(8.dp))
            Text("Accessibility and device admin are required.", style = MaterialTheme.typography.bodyMedium,
                color = Palette.SteelDim, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun PermissionCard(title: String, body: String, granted: Boolean, action: String, onClick: () -> Unit) {
    Panel(Modifier.fillMaxWidth(), border = if (granted) Palette.Success.copy(alpha = 0.35f) else Palette.Line) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(if (granted) Palette.Success.copy(alpha = 0.15f) else Palette.Slate),
                contentAlignment = Alignment.Center
            ) {
                if (granted) Icon(Icons.Filled.Check, null, tint = Palette.Success, modifier = Modifier.size(18.dp))
                else Box(Modifier.size(10.dp).clip(CircleShape).background(Palette.Gold))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Palette.Bone)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = Palette.Steel)
            }
        }
        if (!granted) {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                GhostButton(action, color = Palette.Gold, onClick = onClick)
            }
        }
    }
}

