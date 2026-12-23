package com.scramblock.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.scramblock.app.admin.Owner
import com.scramblock.app.data.InstallBlock
import com.scramblock.app.data.PlayLink
import com.scramblock.app.data.Store
import com.scramblock.app.data.TrustedClock
import com.scramblock.app.ui.components.Backdrop
import com.scramblock.app.ui.components.DangerSign
import com.scramblock.app.ui.components.GhostButton
import com.scramblock.app.ui.components.LogoMark
import com.scramblock.app.ui.components.PrimaryButton
import com.scramblock.app.ui.components.SectionLabel
import com.scramblock.app.ui.components.ToggleRow
import com.scramblock.app.ui.theme.Palette
import com.scramblock.app.ui.theme.ScramblockTheme

/** Receives a Play Store link shared from the Play Store app and offers to forbid installing it. */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Light status bar icons on the app's dark background, whatever the phone's theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val text = if (intent?.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty() else ""
        val parsed = PlayLink.parse(text)
        setContent { ScramblockTheme { ShareScreen(parsed, onClose = { finish() }) } }
    }
}

@Composable
private fun ShareScreen(parsed: PlayLink.Parsed?, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var alsoSessions by remember { mutableStateOf(true) }
    val already = parsed != null && Store.current.installBlocks.any { it.packageName == parsed.packageName }
    Backdrop {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(1f))
            if (parsed == null) {
                DangerSign(80.dp)
                Spacer(Modifier.height(20.dp))
                Text("That isn't a Play Store app link.", style = MaterialTheme.typography.headlineMedium, color = Palette.Bone, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text("Open the app's page in the Play Store, tap Share, and choose Scramblock.",
                    style = MaterialTheme.typography.bodyLarge, color = Palette.Steel, textAlign = TextAlign.Center)
                Spacer(Modifier.weight(1f))
                PrimaryButton("Close", Modifier.fillMaxWidth(), onClick = onClose)
            } else {
                LogoMark(96.dp)
                Spacer(Modifier.height(20.dp))
                SectionLabel("Forbid this app")
                Spacer(Modifier.height(8.dp))
                Text(parsed.label ?: parsed.packageName, style = MaterialTheme.typography.headlineLarge, color = Palette.Bone, textAlign = TextAlign.Center)
                Text(parsed.packageName, style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim)
                Spacer(Modifier.height(14.dp))
                Text(
                    if (already) "It's already on your forbidden list."
                    else "It can still be installed, but it will never open on this phone. Removing the block takes the scramble twice and ${com.scramblock.app.unlock.REMOVE_APP_WORDS} typed words.",
                    style = MaterialTheme.typography.bodyLarge, color = Palette.Steel, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                if (!already) ToggleRow("Also block it in sessions", "Adds it to your blocked apps list.", alsoSessions) { alsoSessions = it }
                Spacer(Modifier.weight(1f))
                if (!already) PrimaryButton("Forbid it", Modifier.fillMaxWidth()) {
                    Store.update { s ->
                        s.copy(
                            installBlocks = s.installBlocks + InstallBlock(Store.newId(), parsed.packageName, null, parsed.label, TrustedClock.now()),
                            blockedApps = if (alsoSessions) s.blockedApps + parsed.packageName else s.blockedApps,
                        )
                    }
                    onClose()
                }
                Spacer(Modifier.height(12.dp))
                GhostButton(if (already) "Close" else "Cancel", Modifier.fillMaxWidth(), onClick = onClose)
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
