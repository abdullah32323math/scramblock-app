package com.scramblock.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scramblock.app.admin.Owner
import com.scramblock.app.data.Store
import com.scramblock.app.data.TrustedClock
import com.scramblock.app.guard.GuardService
import com.scramblock.app.ui.components.Backdrop
import com.scramblock.app.ui.screens.BlocksScreen
import com.scramblock.app.ui.screens.FocusScreen
import com.scramblock.app.ui.screens.OnboardingScreen
import com.scramblock.app.ui.screens.ProfileScreen
import com.scramblock.app.ui.screens.ScheduleScreen
import com.scramblock.app.ui.theme.Palette
import com.scramblock.app.ui.theme.ScramblockTheme
import com.scramblock.app.unlock.UnlockFlow
import com.scramblock.app.unlock.UnlockPurpose
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    /** Requests from outside (the lock screen) to open a specific flow. */
    private val externalRoute = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Light status bar icons on the app's dark background, whatever the phone's theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        externalRoute.value = intent?.getStringExtra(EXTRA_ROUTE)
        if (Store.current.setupDone) GuardService.start(this)
        setContent {
            ScramblockTheme {
                val ext by externalRoute.collectAsStateWithLifecycle()
                AppRoot(ext, consumeExternal = { externalRoute.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_ROUTE)?.let { externalRoute.value = it }
    }

    companion object {
        const val EXTRA_ROUTE = "route"
        const val ROUTE_BREAK = "break"
        const val ROUTE_EMERGENCY = "emergency"
    }
}

enum class Tab(val title: String, val icon: ImageVector) {
    FOCUS("Focus", Icons.Outlined.Timer),
    BLOCKS("Blocks", Icons.Outlined.Shield),
    SCHEDULE("Schedule", Icons.Outlined.CalendarMonth),
    YOU("You", Icons.Outlined.Person),
}

/** Target id meaning "every item in the list" for the install and website removal rituals. */
const val ALL_TARGET = "*all*"

/** Starts the unlock ritual. [targetId] names the install block or website, or [ALL_TARGET]. */
typealias StartUnlock = (purpose: UnlockPurpose, targetId: String?) -> Unit

/** Simple navigation: onboarding, the four tabs, and the unlock ritual on top. */
@Composable
private fun AppRoot(external: String?, consumeExternal: () -> Unit) {
    val context = LocalContext.current
    val state by Store.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.FOCUS) }
    var unlock by rememberSaveable { mutableStateOf<String?>(null) }
    var unlockTarget by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(external) {
        if (external != null) {
            if (Store.current.setupDone && Store.activeSession() != null) {
                unlock = if (external == MainActivity.ROUTE_EMERGENCY && Store.emergenciesLeft() > 0)
                    UnlockPurpose.EMERGENCY.name else UnlockPurpose.END_SESSION.name
                unlockTarget = null
            }
            consumeExternal()
        }
    }

    if (!state.setupDone) {
        OnboardingScreen()
        return
    }

    val u = unlock
    if (u != null) {
        val purpose = UnlockPurpose.valueOf(u)
        val subject = unlockTarget?.let { id ->
            when {
                id == ALL_TARGET && (purpose == UnlockPurpose.REMOVE_SITE_BLOCK || purpose == UnlockPurpose.EMERGENCY_SITE) ->
                    "these ${state.siteBlocks.size} websites"
                id == ALL_TARGET && (purpose == UnlockPurpose.REMOVE_SETTINGS_BLOCK || purpose == UnlockPurpose.EMERGENCY_SETTINGS) ->
                    "these ${state.settingsBlocks.size} Settings pages"
                id == ALL_TARGET -> "these ${state.installBlocks.size} apps"
                else -> state.installBlocks.firstOrNull { it.id == id }?.title ?: state.siteBlocks.firstOrNull { it.id == id }?.title
                    ?: state.settingsBlocks.firstOrNull { it.id == id }?.title
            }
        }
        UnlockFlow(purpose, subject) { ok ->
            if (ok) {
                val id = unlockTarget
                when (purpose) {
                    UnlockPurpose.REMOVE_INSTALL_BLOCK -> if (id != null) {
                        Store.update { s -> s.copy(installBlocks = s.installBlocks.filterNot { id == ALL_TARGET || it.id == id }) }
                    }
                    UnlockPurpose.EMERGENCY_INSTALL -> if (id != null) {
                        val now = TrustedClock.now()
                        Store.update { s ->
                            s.copy(installBlocks = s.installBlocks.filterNot { id == ALL_TARGET || it.id == id }, installEmergencyLog = s.installEmergencyLog + now)
                        }
                    }
                    UnlockPurpose.REMOVE_SETTINGS_BLOCK -> if (id != null) {
                        Store.update { s -> s.copy(settingsBlocks = s.settingsBlocks.filterNot { id == ALL_TARGET || it.id == id }) }
                    }
                    UnlockPurpose.EMERGENCY_SETTINGS -> if (id != null) {
                        val now = TrustedClock.now()
                        Store.update { s ->
                            s.copy(settingsBlocks = s.settingsBlocks.filterNot { id == ALL_TARGET || it.id == id }, settingsEmergencyLog = s.settingsEmergencyLog + now)
                        }
                    }
                    UnlockPurpose.REMOVE_SITE_BLOCK -> if (id != null) {
                        Store.update { s -> s.copy(siteBlocks = s.siteBlocks.filterNot { id == ALL_TARGET || it.id == id }) }
                    }
                    UnlockPurpose.EMERGENCY_SITE -> if (id != null) {
                        val now = TrustedClock.now()
                        Store.update { s ->
                            s.copy(siteBlocks = s.siteBlocks.filterNot { id == ALL_TARGET || it.id == id }, siteEmergencyLog = s.siteEmergencyLog + now)
                        }
                    }
                    else -> {}
                }
            }
            unlock = null; unlockTarget = null
        }
        return
    }

    val startUnlock: StartUnlock = { p, target -> unlock = p.name; unlockTarget = target }

    Backdrop {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                when (tab) {
                    Tab.FOCUS -> FocusScreen(state, startUnlock)
                    Tab.BLOCKS -> BlocksScreen(state, startUnlock)
                    Tab.SCHEDULE -> ScheduleScreen(state)
                    Tab.YOU -> ProfileScreen(state)
                }
            }
            BottomBar(tab) { if (it != Tab.BLOCKS) com.scramblock.app.ui.screens.ListGate.close(); tab = it }
        }
    }
}

@Composable
private fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Palette.Graphite).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceAround
    ) {
        for (t in Tab.entries) {
            val sel = t == current
            Column(
                Modifier.clip(RoundedCornerShape(14.dp)).clickable { onSelect(t) }.padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.clip(RoundedCornerShape(12.dp))
                        .background(if (sel) Palette.GoldGlow else Palette.Graphite)
                        .border(1.dp, if (sel) Palette.Gold.copy(alpha = 0.4f) else Palette.Graphite, RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) { Icon(t.icon, t.title, tint = if (sel) Palette.Gold else Palette.Steel, modifier = Modifier.size(22.dp)) }
                Spacer(Modifier.height(4.dp))
                Text(t.title.uppercase(), style = MaterialTheme.typography.labelSmall, color = if (sel) Palette.Gold else Palette.Steel)
            }
        }
    }
}
