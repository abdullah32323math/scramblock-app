package com.scramblock.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.scramblock.app.admin.Owner
import com.scramblock.app.data.AppState
import com.scramblock.app.data.Catalog
import com.scramblock.app.data.InstallBlock
import com.scramblock.app.data.SiteBlock
import com.scramblock.app.data.SettingsBlock
import com.scramblock.app.data.SettingsPages
import com.scramblock.app.data.PlayLink
import com.scramblock.app.data.SessionMode
import com.scramblock.app.data.Store
import com.scramblock.app.data.TrustedClock
import com.scramblock.app.guard.Engine
import com.scramblock.app.ui.ALL_TARGET
import com.scramblock.app.ui.StartUnlock
import com.scramblock.app.ui.components.AppEntry
import com.scramblock.app.ui.components.ChoiceChip
import com.scramblock.app.ui.components.Panel
import com.scramblock.app.ui.components.ScreenHeader
import com.scramblock.app.ui.components.SectionLabel
import com.scramblock.app.ui.components.labelFor
import com.scramblock.app.ui.components.rememberInstalledApps
import com.scramblock.app.guard.Perms
import com.scramblock.app.ui.theme.Palette
import com.scramblock.app.unlock.UnlockPurpose
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.scramblock.app.data.Vault
import com.scramblock.app.ui.components.PrimaryButton
import kotlinx.coroutines.delay

private enum class BlockTab(val title: String) { APPS("Apps"), SITES("Sites"), INSTALLS("Installs"), SETTINGS("Settings"), ALLOWED("Allowed") }

@Composable
fun BlocksScreen(state: AppState, startUnlock: StartUnlock) {
    var tab by rememberSaveable { mutableStateOf(BlockTab.APPS) }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 22.dp)) {
        Spacer(Modifier.height(18.dp))
        ScreenHeader("Blocks", "Choose your walls.")
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            BlockTab.entries.forEach { t ->
                ChoiceChip(t.title, tab == t, Modifier.weight(1f), compact = true) { tab = t }
            }
        }
        Spacer(Modifier.height(14.dp))
        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
        DisposableEffect(lifecycle) {
            val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) ListGate.close() }
            lifecycle.lifecycle.addObserver(obs)
            onDispose { lifecycle.lifecycle.removeObserver(obs) }
        }
        val gated = tab == BlockTab.SITES || tab == BlockTab.INSTALLS || tab == BlockTab.SETTINGS
        if (gated && !ListGate.open) {
            ListGateScreen()
            return@Column
        }
        when (tab) {
            BlockTab.APPS -> AppsTab(state)
            BlockTab.SITES -> SitesTab(state, startUnlock)
            BlockTab.INSTALLS -> InstallsTab(state, startUnlock)
            BlockTab.SETTINGS -> SettingsPagesTab(state, startUnlock)
            BlockTab.ALLOWED -> AllowedTab(state)
        }
    }
}

/**
 * The permanent lists (forbidden websites, installs and Settings pages) stay hidden until the
 * password is typed. They close again when you leave the Blocks tab or the app goes to the background.
 */
object ListGate {
    var open by mutableStateOf(false)
        private set
    fun unlock() { open = true }
    fun close() { open = false }
}

@Composable
private fun ColumnScope.ListGateScreen() {
    var typed by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var attempts by remember { mutableIntStateOf(0) }
    var cooldown by remember { mutableIntStateOf(0) }
    LaunchedEffect(cooldown) { if (cooldown > 0) { delay(1000); cooldown-- } }
    fun submit() {
        if (cooldown > 0 || typed.isEmpty()) return
        if (Vault.verify(typed)) { typed = ""; ListGate.unlock() } else {
            attempts++; typed = ""; error = "Wrong password."
            cooldown = (3 shl (attempts - 1).coerceAtMost(4)).coerceAtMost(30)
        }
    }
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(12.dp))
        Panel(Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.Lock, null, tint = Palette.Gold, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(10.dp))
            Text("Permanent lists are locked", style = MaterialTheme.typography.titleMedium, color = Palette.Bone)
            Spacer(Modifier.height(4.dp))
            Text("Enter your password to see, add or remove forbidden websites, installs and Settings pages.",
                style = MaterialTheme.typography.bodyMedium, color = Palette.Steel)
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = typed, onValueChange = { typed = it.take(14); error = null }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                isError = error != null,
                supportingText = { Text(error ?: "Forgot it? You tab > Forgot password.") },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Gold, unfocusedBorderColor = Palette.Line, cursorColor = Palette.Gold),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            PrimaryButton(if (cooldown > 0) "Wait ${cooldown}s" else "Show the lists", Modifier.fillMaxWidth(),
                enabled = typed.isNotEmpty() && cooldown == 0) { submit() }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, hint: String) {
    OutlinedTextField(
        value = query, onValueChange = onChange, singleLine = true,
        leadingIcon = { Icon(Icons.Outlined.Search, null, tint = Palette.Steel) },
        placeholder = { Text(hint, color = Palette.SteelDim) },
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Palette.Gold, unfocusedBorderColor = Palette.Line, cursorColor = Palette.Gold,
            focusedContainerColor = Palette.Graphite, unfocusedContainerColor = Palette.Graphite
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun AppRow(app: AppEntry, checked: Boolean, locked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .clickable(enabled = !locked) { onToggle(!checked) }
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (app.icon != null) Image(app.icon, null, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
        else Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Palette.Slate))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, style = MaterialTheme.typography.titleMedium, color = Palette.Bone, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(app.pkg, style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (locked) Icon(Icons.Outlined.Lock, "Locked by the running session", tint = Palette.Gold, modifier = Modifier.padding(12.dp))
        else Checkbox(
            checked = checked, onCheckedChange = onToggle,
            colors = CheckboxDefaults.colors(checkedColor = Palette.Gold, uncheckedColor = Palette.Steel, checkmarkColor = Palette.Obsidian)
        )
    }
}

@Composable
private fun ColumnScope.AppsTab(state: AppState) {
    val apps by rememberInstalledApps()
    var query by rememberSaveable { mutableStateOf("") }
    val session = Store.activeSession()
    val context = LocalContext.current
    SearchField(query, { query = it }, "Search apps")
    Spacer(Modifier.height(8.dp))
    Text(
        if (session != null) "A session is running. You can add apps to it, but not remove them until it ends."
        else "Blocked apps stay blocked by their app id, even if you uninstall and reinstall them.",
        style = MaterialTheme.typography.bodyMedium, color = Palette.Steel
    )
    Spacer(Modifier.height(8.dp))
    val list = apps
    if (list == null) {
        Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Palette.Gold) }
        return
    }
    val q = query.trim().lowercase()
    val installed = list.map { it.pkg }.toSet()
    val missing = state.blockedApps.filter { it !in installed }
    val filtered = list.filter { q.isEmpty() || it.label.lowercase().contains(q) || it.pkg.contains(q) }
        .sortedByDescending { it.pkg in state.blockedApps }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
        items(filtered, key = { it.pkg }) { app ->
            val inSession = session != null && session.mode == SessionMode.APPS && app.pkg in session.blocked
            AppRow(app, app.pkg in state.blockedApps || inSession, locked = inSession) { on ->
                Store.update { s -> s.copy(blockedApps = if (on) s.blockedApps + app.pkg else s.blockedApps - app.pkg) }
                if (on && session != null) Engine.strengthen(addApps = setOf(app.pkg))
            }
        }
        if (missing.isNotEmpty()) {
            item {
                Spacer(Modifier.height(12.dp))
                SectionLabel("Blocked but not installed", color = Palette.Steel)
                Spacer(Modifier.height(4.dp))
            }
            items(missing, key = { "missing-$it" }) { pkg ->
                val inSession = session?.blocked?.contains(pkg) == true
                AppRow(AppEntry(pkg, labelFor(context, pkg) ?: pkg, null), true, locked = inSession) { on ->
                    if (!on) Store.update { s -> s.copy(blockedApps = s.blockedApps - pkg) }
                }
            }
        }
    }
}

/** Websites: blocked during sessions, or forbidden at all times (removing one is as hard as an install block). */
@Composable
private fun ColumnScope.SitesTab(state: AppState, startUnlock: StartUnlock) {
    var forbidden by rememberSaveable { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ChoiceChip("During sessions", !forbidden, Modifier.weight(1f)) { forbidden = false }
        ChoiceChip("Forbidden always", forbidden, Modifier.weight(1f)) { forbidden = true }
    }
    Spacer(Modifier.height(10.dp))
    if (forbidden) ForbiddenSites(state, startUnlock) else SessionSites(state)
}

@Composable
private fun ColumnScope.ForbiddenSites(state: AppState, startUnlock: StartUnlock) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    fun add() {
        val t = input.trim()
        val block = parseSiteBlock(t)
        if (block == null) { error = "Type a website like facebook.com, or a word of at least 3 letters."; return }
        if (state.siteBlocks.any { it.title == block.title }) { error = "That's already forbidden."; return }
        Store.update { s -> s.copy(siteBlocks = s.siteBlocks + block) }
        input = ""; error = null
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { SearchField(input, { input = it; error = null }, "facebook.com or a word") }
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = ::add) { Icon(Icons.Outlined.Add, "Forbid website", tint = Palette.Gold) }
    }
    Text(
        error ?: ("Closed at all times, in every browser, incognito tabs and in-app browsers too. " +
            "Subdomains are included. A word blocks any address that contains it. Removing one takes the scramble twice."),
        style = MaterialTheme.typography.bodyMedium, color = if (error != null) Palette.Danger else Palette.Steel,
        modifier = Modifier.padding(vertical = 8.dp)
    )
    val left = Store.siteEmergenciesLeft()
    RemoveAllRow("websites", state.siteBlocks.map { it.title }, left,
        onRemoveAll = { startUnlock(UnlockPurpose.REMOVE_SITE_BLOCK, ALL_TARGET) },
        onEmergencyAll = { startUnlock(UnlockPurpose.EMERGENCY_SITE, ALL_TARGET) })
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(state.siteBlocks, key = { it.id }) { b ->
            Panel(Modifier.fillMaxWidth(), padding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Public, null, tint = Palette.Danger)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(b.title, style = MaterialTheme.typography.titleMedium, color = Palette.Bone)
                        Text(if (b.domain != null) "And all its subdomains" else "Any address containing \"${b.keyword}\"",
                            style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(enabled = left > 0, onClick = { startUnlock(UnlockPurpose.EMERGENCY_SITE, b.id) }) {
                        Text("Emergency ($left/month)", color = if (left > 0) Palette.Calm else Palette.SteelDim)
                    }
                    TextButton(onClick = { startUnlock(UnlockPurpose.REMOVE_SITE_BLOCK, b.id) }) {
                        Text("Remove", color = Palette.Danger)
                    }
                }
            }
        }
        if (state.siteBlocks.isEmpty()) item {
            Text("No forbidden websites yet.", style = MaterialTheme.typography.bodyLarge, color = Palette.SteelDim, modifier = Modifier.padding(top = 20.dp))
        }
    }
}

/** "Remove all" and "Emergency: all" for a forbidden list, with a confirmation that lists every item first. */
@Composable
private fun RemoveAllRow(
    noun: String,
    titles: List<String>,
    emergencyLeft: Int,
    onRemoveAll: () -> Unit,
    onEmergencyAll: () -> Unit,
) {
    if (titles.size < 2) return
    var confirm by remember { mutableStateOf<Boolean?>(null) } // true = puzzle, false = emergency
    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
        TextButton(enabled = emergencyLeft > 0, onClick = { confirm = false }) {
            Text("Emergency: all", color = if (emergencyLeft > 0) Palette.Calm else Palette.SteelDim)
        }
        TextButton(onClick = { confirm = true }) { Text("Remove all", color = Palette.Danger) }
    }
    confirm?.let { puzzle ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = Palette.Graphite,
            title = { Text("Remove all ${titles.size} forbidden $noun?", color = Palette.Bone) },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    Text(if (puzzle) "This takes the full scramble twice" + (if (noun == "apps") " and the ${com.scramblock.app.unlock.REMOVE_APP_WORDS} typed words" else "") + ", once for the whole list." else
                        "This uses your one emergency removal for the next 30 days, once for the whole list.",
                        color = Palette.Steel)
                    Spacer(Modifier.height(10.dp))
                    titles.forEach { Text("• $it", color = Palette.Bone, style = MaterialTheme.typography.bodyMedium) }
                }
            },
            confirmButton = {
                TextButton(onClick = { confirm = null; if (puzzle) onRemoveAll() else onEmergencyAll() }) {
                    Text("Continue", color = Palette.Danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Keep them", color = Palette.Steel) } },
        )
    }
}

/**
 * Settings pages forbidden at all times. The rest of Settings stays usable. Removing one costs the
 * same as other forbidden items: the scramble twice, or 1 emergency removal per 30 days.
 */
@Composable
private fun ColumnScope.SettingsPagesTab(state: AppState, startUnlock: StartUnlock) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmPreset by remember { mutableStateOf<SettingsPages.Preset?>(null) }
    val taken = state.settingsBlocks.mapNotNull { it.preset }.toSet()

    fun addPreset(p: SettingsPages.Preset) {
        Store.update { s -> s.copy(settingsBlocks = s.settingsBlocks + SettingsBlock(Store.newId(), p.id, null, TrustedClock.now())) }
    }
    fun addKeyword() {
        val k = SettingsPages.normalise(input)
        when {
            k.length < 3 -> error = "Type a word of at least 3 letters from the page's title."
            SettingsPages.isProtectedKeyword(k) -> error = "Emergency and safety pages can't be forbidden."
            state.settingsBlocks.any { it.keyword == k } -> error = "That's already forbidden."
            else -> {
                Store.update { s -> s.copy(settingsBlocks = s.settingsBlocks + SettingsBlock(Store.newId(), null, k, TrustedClock.now())) }
                input = ""; error = null
            }
        }
    }

    Text(
        error ?: ("Forbidden pages close as soon as they open, at all times. The rest of Settings works as usual. " +
            "A page is recognised by its title. Removing one takes the scramble twice."),
        style = MaterialTheme.typography.bodyMedium, color = if (error != null) Palette.Danger else Palette.Steel,
        modifier = Modifier.padding(bottom = 8.dp)
    )
    val left = Store.settingsEmergenciesLeft()
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (state.settingsBlocks.isNotEmpty()) item {
            SectionLabel("Forbidden now")
            RemoveAllRow("Settings pages", state.settingsBlocks.map { it.title }, left,
                onRemoveAll = { startUnlock(UnlockPurpose.REMOVE_SETTINGS_BLOCK, ALL_TARGET) },
                onEmergencyAll = { startUnlock(UnlockPurpose.EMERGENCY_SETTINGS, ALL_TARGET) })
        }
        items(state.settingsBlocks, key = { it.id }) { b ->
            Panel(Modifier.fillMaxWidth(), padding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Block, null, tint = Palette.Danger)
                    Spacer(Modifier.width(12.dp))
                    Text(b.title, style = MaterialTheme.typography.titleMedium, color = Palette.Bone, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(enabled = left > 0, onClick = { startUnlock(UnlockPurpose.EMERGENCY_SETTINGS, b.id) }) {
                        Text("Emergency ($left/month)", color = if (left > 0) Palette.Calm else Palette.SteelDim)
                    }
                    TextButton(onClick = { startUnlock(UnlockPurpose.REMOVE_SETTINGS_BLOCK, b.id) }) {
                        Text("Remove", color = Palette.Danger)
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            SectionLabel("Add a page")
        }
        items(SettingsPages.presets.filter { it.id !in taken }, key = { "p-" + it.id }) { p ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                if (p.warning != null) confirmPreset = p else addPreset(p)
            }.padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(p.title, style = MaterialTheme.typography.titleMedium, color = Palette.Bone, modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.Add, "Forbid ${p.title}", tint = Palette.Gold)
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            SectionLabel("Or a word from a page's title")
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SearchField(input, { input = it; error = null }, "e.g. Private DNS") }
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = ::addKeyword) { Icon(Icons.Outlined.Add, "Forbid pages with this word", tint = Palette.Gold) }
            }
            Text("Emergency and safety pages can never be forbidden, so emergency calls always work.",
                style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim, modifier = Modifier.padding(top = 6.dp))
        }
    }
    confirmPreset?.let { p ->
        AlertDialog(
            onDismissRequest = { confirmPreset = null },
            containerColor = Palette.Graphite,
            title = { Text("Forbid ${p.title}?", color = Palette.Bone) },
            text = { Text("${p.warning} Removing it later takes the scramble twice.", color = Palette.Steel) },
            confirmButton = { TextButton(onClick = { addPreset(p); confirmPreset = null }) { Text("Forbid it", color = Palette.Danger) } },
            dismissButton = { TextButton(onClick = { confirmPreset = null }) { Text("Not now", color = Palette.Steel) } },
        )
    }
}

/** A domain if [t] looks like one, otherwise a keyword of at least 3 letters. */
private fun parseSiteBlock(t: String): SiteBlock? {
    if (t.contains('.') || t.contains("://")) {
        val d = Catalog.normaliseDomain(t) ?: return null
        return SiteBlock(Store.newId(), d, null, TrustedClock.now())
    }
    val k = t.lowercase().filter { it.isLetterOrDigit() }
    return if (k.length >= 3) SiteBlock(Store.newId(), null, k, TrustedClock.now()) else null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.SessionSites(state: AppState) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val session = Store.activeSession()
    fun add() {
        val d = Catalog.normaliseDomain(input)
        if (d == null) { error = "That doesn't look like a website address."; return }
        Store.update { s -> s.copy(sites = s.sites + d) }
        if (session != null) Engine.strengthen(addSites = setOf(d))
        input = ""; error = null
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { SearchField(input, { input = it; error = null }, "example.com") }
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = ::add) { Icon(Icons.Outlined.Add, "Add website", tint = Palette.Gold) }
    }
    Text(error ?: "Blocked in Chrome, Samsung Internet, Firefox, Edge, Brave, Opera and other browsers. Subdomains are included.",
        style = MaterialTheme.typography.bodyMedium, color = if (error != null) Palette.Danger else Palette.Steel,
        modifier = Modifier.padding(vertical = 8.dp))
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
        items(state.sites.sorted(), key = { it }) { site ->
            val locked = session?.sites?.contains(site) == true
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Public, null, tint = Palette.Gold)
                Spacer(Modifier.width(12.dp))
                Text(site, style = MaterialTheme.typography.titleMedium, color = Palette.Bone, modifier = Modifier.weight(1f))
                if (locked) Icon(Icons.Outlined.Lock, "Locked by the running session", tint = Palette.Gold, modifier = Modifier.padding(12.dp))
                else IconButton(onClick = { Store.update { s -> s.copy(sites = s.sites - site) } }) {
                    Icon(Icons.Outlined.Close, "Remove", tint = Palette.Steel)
                }
            }
        }
        val auto = state.blockedApps.flatMap { Catalog.appSites[it].orEmpty() }.distinct().filter { it !in state.sites }
        if (auto.isNotEmpty()) item {
            Spacer(Modifier.height(16.dp))
            SectionLabel("Also blocked with your apps", color = Palette.Steel)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                auto.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = Palette.Steel,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Palette.Slate).padding(horizontal = 10.dp, vertical = 6.dp)) }
            }
        }
    }
}

@Composable
private fun ColumnScope.InstallsTab(state: AppState, startUnlock: StartUnlock) {
    val context = LocalContext.current
    var offerSites by remember { mutableStateOf<List<String>?>(null) }
    var offerFor by remember { mutableStateOf("") }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    fun add() {
        val t = input.trim()
        val parsed = PlayLink.parse(t)
        val block = when {
            parsed != null -> InstallBlock(Store.newId(), parsed.packageName, null, parsed.label, TrustedClock.now())
            PlayLink.isPackageName(t) -> InstallBlock(Store.newId(), t, null, labelFor(context, t), TrustedClock.now())
            t.filter { it.isLetterOrDigit() }.length >= 3 && !t.contains("://") ->
                InstallBlock(Store.newId(), null, t, null, TrustedClock.now())
            else -> null
        }
        if (block == null) { error = "Paste a Play Store link, an app id, or a name of at least 3 letters."; return }
        Store.update { s -> s.copy(installBlocks = s.installBlocks + block) }
        input = ""; error = null
        // Offer to forbid the app's websites too, so its web version can't stand in for it.
        val known = Store.current.siteBlocks.mapNotNull { it.domain }.toSet()
        offerSites = Catalog.sitesFor(block.packageName, block.label ?: block.keyword).filter { it !in known }
            .takeIf { it.isNotEmpty() }
        offerFor = block.title
    }
    offerSites?.let { sites ->
        AlertDialog(
            onDismissRequest = { offerSites = null },
            containerColor = Palette.Graphite,
            title = { Text("Forbid its websites too?", color = Palette.Bone) },
            text = {
                Text("$offerFor can also be used in a browser. Forbid ${sites.joinToString(", ")} at all times? " +
                    "Removing them later takes the scramble twice.", color = Palette.Steel)
            },
            confirmButton = {
                TextButton(onClick = {
                    val now = TrustedClock.now()
                    Store.update { s -> s.copy(siteBlocks = s.siteBlocks + sites.map { SiteBlock(Store.newId(), it, null, now) }) }
                    offerSites = null
                }) { Text("Forbid them", color = Palette.Danger) }
            },
            dismissButton = { TextButton(onClick = { offerSites = null }) { Text("Not now", color = Palette.Steel) } },
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { SearchField(input, { input = it; error = null }, "Link, app id or name (e.g. PUBG)") }
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = ::add) { Icon(Icons.Outlined.Add, "Add install block", tint = Palette.Gold) }
    }
    Text(
        error ?: "A forbidden app can still be installed, from the Play Store or anywhere else, but it never opens. " +
            "Tip: in the Play Store, open the app, tap Share and pick Scramblock.",
        style = MaterialTheme.typography.bodyMedium, color = if (error != null) Palette.Danger else Palette.Steel,
        modifier = Modifier.padding(vertical = 8.dp)
    )
    val left = Store.installEmergenciesLeft()
    RemoveAllRow("apps", state.installBlocks.map { it.title }, left,
        onRemoveAll = { startUnlock(UnlockPurpose.REMOVE_INSTALL_BLOCK, ALL_TARGET) },
        onEmergencyAll = { startUnlock(UnlockPurpose.EMERGENCY_INSTALL, ALL_TARGET) })
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(state.installBlocks, key = { it.id }) { b ->
            Panel(Modifier.fillMaxWidth(), padding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Block, null, tint = Palette.Danger)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(b.title, style = MaterialTheme.typography.titleMedium, color = Palette.Bone)
                        Text(
                            when {
                                b.packageName != null -> b.packageName
                                else -> "Any app whose name or id contains \"${b.keyword}\""
                            },
                            style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(enabled = left > 0, onClick = { startUnlock(UnlockPurpose.EMERGENCY_INSTALL, b.id) }) {
                        Text("Emergency ($left/month)", color = if (left > 0) Palette.Calm else Palette.SteelDim)
                    }
                    TextButton(onClick = { startUnlock(UnlockPurpose.REMOVE_INSTALL_BLOCK, b.id) }) {
                        Text("Remove", color = Palette.Danger)
                    }
                }
            }
        }
        if (state.installBlocks.isEmpty()) item {
            Text("No forbidden apps yet.", style = MaterialTheme.typography.bodyLarge, color = Palette.SteelDim, modifier = Modifier.padding(top = 20.dp))
        }
    }
}

@Composable
private fun ColumnScope.AllowedTab(state: AppState) {
    val apps by rememberInstalledApps()
    var query by rememberSaveable { mutableStateOf("") }
    val session = Store.activeSession()
    val frozen = session != null && session.mode == SessionMode.PHONE
    SearchField(query, { query = it }, "Search apps")
    Text(
        if (frozen) "A whole-phone session is running. The allowed list can't change until it ends."
        else "In whole-phone mode, only these apps open. Your home screen, keyboard and emergency calls always work.",
        style = MaterialTheme.typography.bodyMedium, color = Palette.Steel, modifier = Modifier.padding(vertical = 8.dp)
    )
    val list = apps
    if (list == null) {
        Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Palette.Gold) }
        return
    }
    val q = query.trim().lowercase()
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
        items(list.filter { q.isEmpty() || it.label.lowercase().contains(q) }.sortedByDescending { it.pkg in state.allowedApps },
            key = { it.pkg }) { app ->
            AppRow(app, app.pkg in state.allowedApps, locked = frozen) { on ->
                Store.update { s -> s.copy(allowedApps = if (on) s.allowedApps + app.pkg else s.allowedApps - app.pkg) }
            }
        }
    }
}

