package com.scramblock.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.scramblock.app.data.Store
import com.scramblock.app.guard.Policy
import com.scramblock.app.ui.components.Backdrop
import com.scramblock.app.ui.components.GhostButton
import com.scramblock.app.ui.components.LogoMark
import com.scramblock.app.ui.components.PrimaryButton
import com.scramblock.app.ui.components.ProgressRing
import com.scramblock.app.ui.components.SectionLabel
import com.scramblock.app.ui.components.disciplineLines
import com.scramblock.app.ui.components.formatClock
import com.scramblock.app.ui.components.rememberTrustedNow
import com.scramblock.app.ui.theme.Palette
import com.scramblock.app.ui.theme.ScramblockTheme

/** Shown on top of a blocked app or website. Back and Home both lead to the home screen. */
class BlockedActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Light status bar icons on the app's dark background, whatever the phone's theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goHome()
        })
        render()
    }

    override fun onResume() {
        super.onResume()
        inFront = true
    }

    override fun onPause() {
        super.onPause()
        inFront = false
        if (isFinishing) lastLeftAt = SystemClock.elapsedRealtime()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        render()
    }

    private fun render() {
        val label = intent.getStringExtra(EXTRA_LABEL) ?: "This app"
        val pkg = intent.getStringExtra(EXTRA_PKG)
        val reason = runCatching { Policy.Reason.valueOf(intent.getStringExtra(EXTRA_REASON) ?: "") }.getOrDefault(Policy.Reason.SESSION_APP)
        setContent {
            ScramblockTheme {
                BlockedScreen(label, reason,
                    onHome = ::goHome,
                    onUninstall = pkg?.let { p -> { Policy.noteOwnUninstallPrompt(); startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$p"))); finish() } },
                    onOpenApp = { route ->
                        startActivity(Intent(this, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            .putExtra(MainActivity.EXTRA_ROUTE, route))
                        finish()
                    })
            }
        }
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object {
        const val EXTRA_PKG = "pkg"
        const val EXTRA_LABEL = "label"
        const val EXTRA_REASON = "reason"
        /** Whether the lock screen is in front now, and when the person last closed it (elapsed realtime). */
        @Volatile var inFront = false
        @Volatile var lastLeftAt = 0L
    }
}

@Composable
private fun BlockedScreen(
    label: String,
    reason: Policy.Reason,
    onHome: () -> Unit,
    onUninstall: (() -> Unit)?,
    onOpenApp: (String) -> Unit,
) {
    val now by rememberTrustedNow()
    val session = Store.current.session?.takeIf { now < it.endAt }
    val line = remember { disciplineLines.random() }
    val forbidden = reason == Policy.Reason.INSTALL_BLOCK || reason == Policy.Reason.FORBIDDEN_SITE
    Backdrop {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(0.7f))
            if (session != null && !forbidden) {
                ProgressRing((session.endAt - now).toFloat() / session.durationMs.coerceAtLeast(1), 200.dp) {
                    LogoMark(84.dp)
                }
            } else LogoMark(120.dp)
            Spacer(Modifier.height(26.dp))
            SectionLabel(if (forbidden) "Forbidden" else "Locked")
            Spacer(Modifier.height(10.dp))
            val title = when (reason) {
                Policy.Reason.WEBSITE -> "This website is locked."
                Policy.Reason.FORBIDDEN_SITE -> "This website is forbidden."
                Policy.Reason.INSTALL_BLOCK -> "$label is forbidden."
                Policy.Reason.PHONE_LOCK -> "Your phone is locked."
                else -> "$label is locked."
            }
            Text(title, style = MaterialTheme.typography.headlineLarge, color = Palette.Bone, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            if (session != null && !forbidden) {
                Text(formatClock(session.endAt - now), style = MaterialTheme.typography.displayMedium, color = Palette.Gold)
                Text("until you're free", style = MaterialTheme.typography.bodyMedium, color = Palette.Steel)
            } else if (forbidden) {
                Text(if (reason == Policy.Reason.FORBIDDEN_SITE) "You put it on your forbidden list. It can't be opened in any browser on this phone."
                    else "You put it on your forbidden list. It can't be opened on this phone.",
                    style = MaterialTheme.typography.bodyLarge, color = Palette.Steel, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(22.dp))
            Text(line, style = MaterialTheme.typography.titleMedium, color = Palette.Bone, textAlign = TextAlign.Center)
            Spacer(Modifier.weight(1f))
            PrimaryButton("Back to home", Modifier.fillMaxWidth(), onClick = onHome)
            Spacer(Modifier.height(12.dp))
            if (reason == Policy.Reason.INSTALL_BLOCK && onUninstall != null) {
                GhostButton("Uninstall it", Modifier.fillMaxWidth(), color = Palette.Danger, onClick = onUninstall)
            } else if (session != null && !forbidden) {
                val left = Store.emergenciesLeft(now)
                GhostButton("Emergency unlock ($left left)", Modifier.fillMaxWidth(), enabled = left > 0, color = Palette.Calm) {
                    onOpenApp(MainActivity.ROUTE_EMERGENCY)
                }
                TextButton(onClick = { onOpenApp(MainActivity.ROUTE_BREAK) }) {
                    Text("Break my commitment", color = Palette.Danger.copy(alpha = 0.75f), style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
