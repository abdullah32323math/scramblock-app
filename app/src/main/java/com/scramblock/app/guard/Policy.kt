package com.scramblock.app.guard

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.inputmethod.InputMethodManager
import com.scramblock.app.R
import android.view.accessibility.AccessibilityNodeInfo
import com.scramblock.app.data.AppState
import com.scramblock.app.data.Catalog
import com.scramblock.app.data.InstallBlock
import com.scramblock.app.data.Session
import com.scramblock.app.data.SessionMode
import java.util.ArrayDeque

/** Decides what to do with whatever is on screen. Pure rules, no side effects. */
object Policy {

    enum class Reason { SESSION_APP, PHONE_LOCK, INSTALL_BLOCK, PLAY_STORE, PROTECTED_SETTINGS, WEBSITE, FORBIDDEN_SITE, FORBIDDEN_SETTINGS, FORBIDDEN_LISTING }

    sealed interface Verdict {
        data object Allow : Verdict
        /** Send the user home and show the lock screen. */
        data class BlockApp(val pkg: String, val reason: Reason, val why: String = "") : Verdict
        /** Press back out of one screen (a protected settings page, a website, a Play Store page). */
        data class Back(val pkg: String, val reason: Reason, val why: String = "") : Verdict
    }

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    fun matchesInstallBlock(pkg: String, label: String?, blocks: List<InstallBlock>): Boolean =
        matchingInstallBlock(pkg, label, blocks) != null

    /**
     * The install block that [pkg] falls under, if any: the exact app id, or an app whose displayed name is
     * exactly the typed name. "Facebook" never catches Messenger or Facebook Lite.
     */
    fun matchingInstallBlock(pkg: String, label: String?, blocks: List<InstallBlock>): InstallBlock? {
        if (pkg in neverBlock) return null
        val labelNorm = label?.let(::norm).orEmpty()
        for (b in blocks) {
            if (b.packageName != null && b.packageName == pkg) return b
            val kw = b.keyword?.let(::norm) ?: continue
            if (kw.length < 3) continue
            if (labelNorm == kw) return b
        }
        return null
    }

    /** Apps the rules never touch, so the phone stays usable and recoverable. */
    private val neverBlock = setOf(
        "android", Catalog.SYSTEM_UI, "com.android.settings", "com.android.phone",
        "com.google.android.permissioncontroller", "com.android.permissioncontroller",
    )

    /** Context the rules need that comes from the system at runtime. */
    class Env(
        val ownPackage: String,
        val ownLabel: String,
        val launchers: Set<String>,
        val keyboards: Set<String>,
        val browsers: Set<String>,
        val settingsMarkers: SettingsMarkers,
        val labelOf: (String) -> String?,
        /** Normalised page titles for each forbiddable Settings page. */
        val settingsTitles: Map<String, Set<String>> = emptyMap(),
    )

    class SettingsMarkers(
        /** Buttons that only Scramblock's own App info and storage pages show next to its name. */
        val appInfoButtons: Set<String>,
        /** Switches on Scramblock's own special-access pages (Usage access, Display over other apps). */
        val specialAccess: List<String>,
        val dateTime: List<String>,
        val developer: List<String>,
        val reset: List<String>,
    )

    /** Builds [Env] from what is installed on the phone. */
    fun buildEnv(context: Context, labelOf: (String) -> String?): Env {
        val pm = context.packageManager
        val launchers = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_ALL
        ).map { it.activityInfo.packageName }.toSet()
        val keyboards = try {
            context.getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName }.toSet()
        } catch (_: Exception) { emptySet() }
        val browsers = pm.queryIntentActivities(
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE),
            PackageManager.MATCH_ALL
        ).map { it.activityInfo.packageName }.toSet() - context.packageName - Catalog.PLAY_STORE -
            Catalog.settingsLikePackages
        return Env(
            ownPackage = context.packageName,
            ownLabel = context.getString(R.string.app_name),
            launchers = launchers,
            keyboards = keyboards,
            browsers = browsers,
            settingsMarkers = loadSettingsMarkers(context),
            labelOf = labelOf,
            settingsTitles = com.scramblock.app.data.SettingsPages.loadTitles(context),
        )
    }

    /** Scramblock's own uninstall prompt for a forbidden app is let through until this time (elapsed realtime). */
    @Volatile var allowInstallerUntil = 0L

    fun noteOwnUninstallPrompt() { allowInstallerUntil = SystemClock.elapsedRealtime() + 30_000 }

    /**
     * @param root the window's node tree, used for settings, browsers and the Play Store.
     * @param coarse true when only the app in front is known (Usage access, no accessibility service).
     *   Settings pages can't be told apart then, so the whole Settings app is covered during a session.
     */
    fun decide(
        pkg: String,
        root: AccessibilityNodeInfo?,
        state: AppState,
        session: Session?,
        env: Env,
        coarse: Boolean = false,
        windowTitle: String? = null,
    ): Verdict {
        if (pkg == env.ownPackage) return Verdict.Allow

        // 1. Forbidden installs are blocked at all times, session or not.
        if (pkg !in env.launchers && pkg !in env.keyboards && pkg != Catalog.PLAY_STORE && state.installBlocks.isNotEmpty()) {
            matchingInstallBlock(pkg, env.labelOf(pkg), state.installBlocks)?.let {
                return Verdict.BlockApp(pkg, Reason.INSTALL_BLOCK, "install block: ${it.title}")
            }
        }

        // 2. The Play Store is never touched for forbidden apps: they may be installed from anywhere,
        //    they just can't open (step 1). It is blocked only during a session that asks for it (step 5).

        // 3. Browsers: forbidden websites (always),
        //    plus the session's blocked sites. Works in any browser whose address bar can be read,
        //    including incognito tabs and in-app browsers.
        if (root != null && (pkg in env.browsers || Catalog.urlBarIds.any { it.startsWith("$pkg:") })) {
            val host = readUrl(pkg, root)
            if (host != null) {
                val full = host.second
                state.siteBlocks.firstOrNull { it.matches(host.first, full) }?.let {
                    return Verdict.Back(pkg, Reason.FORBIDDEN_SITE, "${host.first} matches forbidden ${it.title}")
                }
                if (session != null && session.sites.any { Catalog.hostMatches(host.first, it) })
                    return Verdict.Back(pkg, Reason.WEBSITE, "${host.first} blocked in session")
            }
        }

        // 4. Protect the blocker itself whenever anything is enforced (a session, forbidden installs or sites).
        //    Settings stays usable: only Scramblock's own risky pages are closed.
        val guardActive = session != null || state.hasLongTermBlocks
        if (guardActive) {
            val settingsLike = pkg in Catalog.settingsLikePackages || pkg.contains("settings") || pkg.contains("packageinstaller")
            if (coarse) {
                // Without accessibility only the app is known, not the page. Covering all of Settings is an opt-in.
                val ownPrompt = pkg.contains("packageinstaller") && SystemClock.elapsedRealtime() < allowInstallerUntil
                if (session != null && settingsLike && state.settings.lockWholeSettings && !ownPrompt)
                    return Verdict.BlockApp(pkg, Reason.PROTECTED_SETTINGS, "whole Settings locked (option)")
            } else if (settingsLike && root != null) {
                if (state.settingsBlocks.isNotEmpty() && !pkg.contains("packageinstaller")) {
                    forbiddenSettingsPage(pkg, root, windowTitle, state, env)?.let {
                        return Verdict.Back(pkg, Reason.FORBIDDEN_SETTINGS, it)
                    }
                }
                protectedSettingsPage(pkg, nodeTexts(root), state, session != null, env)?.let {
                    return Verdict.Back(pkg, Reason.PROTECTED_SETTINGS, it)
                }
            }
            if (pkg == Catalog.SYSTEM_UI && root != null && systemUiOffersStop(root, env.ownLabel))
                return Verdict.Back(pkg, Reason.PROTECTED_SETTINGS, "Stop button for Scramblock in quick settings")
        }

        if (session == null) return Verdict.Allow

        // 5. The session's own rules.
        if (session.blockPlayStore && pkg == Catalog.PLAY_STORE) return Verdict.BlockApp(pkg, Reason.PLAY_STORE, "session blocks the Play Store")
        return when (session.mode) {
            SessionMode.APPS ->
                if (pkg in session.blocked) Verdict.BlockApp(pkg, Reason.SESSION_APP, "blocked in session") else Verdict.Allow
            SessionMode.PHONE -> {
                val allowed = pkg in session.allowed || pkg in Catalog.alwaysAllowed ||
                    pkg in env.launchers || pkg in env.keyboards
                if (allowed) Verdict.Allow else Verdict.BlockApp(pkg, Reason.PHONE_LOCK, "not on the allowed list")
            }
        }
    }

    /**
     * Pages that could switch Scramblock off are closed whenever anything is enforced: its App info
     * (uninstall, force stop, clear storage), its accessibility page, device admin, Usage access,
     * Display over other apps and battery optimisation for it, and the uninstall prompt.
     * Date and time, developer options and reset pages are closed only during a session.
     */
    /**
     * A forbidden Settings page, recognised by its title only: the window title, or the toolbar's title.
     * Settings home and every other page stay open, even when they list the forbidden page as an entry.
     */
    private fun forbiddenSettingsPage(pkg: String, root: AccessibilityNodeInfo, windowTitle: String?, state: AppState, env: Env): String? {
        val titles = LinkedHashSet<String>()
        windowTitle?.let { titles += com.scramblock.app.data.SettingsPages.normalise(it) }
        titles += toolbarTitles(pkg, root).map { com.scramblock.app.data.SettingsPages.normalise(it) }
        titles.removeAll { it.isEmpty() }
        if (titles.isEmpty()) return null
        for (b in state.settingsBlocks) {
            val presetTitles = b.preset?.let { env.settingsTitles[it] }
            if (presetTitles != null) titles.firstOrNull { it in presetTitles }?.let { return "forbidden Settings page \"$it\"" }
            val kw = b.keyword?.let { com.scramblock.app.data.SettingsPages.normalise(it) }
            if (kw != null && kw.length >= 3) titles.firstOrNull { it.contains(kw) }?.let { return "forbidden Settings page \"$it\" (word \"$kw\")" }
        }
        return null
    }

    /** Texts of the page's toolbar, where Settings shows the page title. */
    private fun toolbarTitles(pkg: String, root: AccessibilityNodeInfo): List<String> {
        val out = ArrayList<String>()
        val ids = listOf("$pkg:id/collapsing_toolbar", "$pkg:id/action_bar", "$pkg:id/toolbar", "$pkg:id/app_bar",
            "android:id/action_bar", "$pkg:id/action_bar_title", "android:id/action_bar_title")
        for (id in ids) {
            val nodes = try { root.findAccessibilityNodeInfosByViewId(id) } catch (_: Exception) { null } ?: continue
            for (n in nodes.take(2)) {
                n.text?.let { out += it.toString() }
                n.contentDescription?.let { out += it.toString() }
                for (i in 0 until minOf(n.childCount, 6)) {
                    val c = n.getChild(i) ?: continue
                    c.text?.let { out += it.toString() }
                }
            }
        }
        return out.filter { it.length in 2..40 }
    }

    private fun protectedSettingsPage(pkg: String, texts: List<String>, state: AppState, inSession: Boolean, env: Env): String? {
        val label = env.ownLabel.lowercase()
        val m = env.settingsMarkers
        // Scramblock's own page: its name is a line of its own (the page header), next to a control that
        // only appears on that kind of page. Lists that merely include Scramblock, and Settings home, never match.
        val ownHeader = texts.any { it == label }
        if (ownHeader) {
            texts.firstOrNull { it in m.appInfoButtons }?.let { return "Scramblock App info ($it)" }
            texts.firstOrNull { it == "use $label" || it == "$label shortcut" }?.let { return "Scramblock accessibility page ($it)" }
            texts.firstOrNull { t -> m.specialAccess.any { t.startsWith(it) } }?.let { return "Scramblock special access page ($it)" }
            texts.firstOrNull { it.startsWith("deactivate") }?.let { return "Scramblock device admin page ($it)" }
            if (texts.any { it == "restricted" } && texts.any { it == "optimized" || it == "optimised" })
                return "Scramblock battery page"
            if (pkg.contains("packageinstaller") && texts.any { it.contains("uninstall") }) return "uninstall prompt for Scramblock"
        }
        // Dialogs that turn the accessibility service off name it in their question.
        texts.firstOrNull { it.startsWith("stop $label") || it.startsWith("turn off $label") }?.let { return "dialog: $it" }
        if (!inSession) return null
        texts.firstOrNull { t -> m.dateTime.any { t.startsWith(it) } }?.let { return "date and time page ($it)" }
        if (state.settings.blockDeveloperOptions) texts.firstOrNull { t -> m.developer.any { t.startsWith(it) } }?.let { return "developer page ($it)" }
        if (state.settings.blockFactoryResetPage) texts.firstOrNull { t -> m.reset.any { t.startsWith(it) } }?.let { return "reset page ($it)" }
        return null
    }

    /** Android 13+ lets people stop apps from the quick settings "Active apps" panel. */
    private fun systemUiOffersStop(root: AccessibilityNodeInfo, ownLabel: String): Boolean {
        val stops = root.findAccessibilityNodeInfosByText("Stop") ?: return false
        val label = ownLabel.lowercase()
        for (n in stops) {
            if (n.text?.toString()?.trim()?.equals("stop", ignoreCase = true) != true) continue
            var p: AccessibilityNodeInfo? = n.parent
            var depth = 0
            while (p != null && depth < 3) {
                if (collectText(p, 40).contains(label)) return true
                p = p.parent; depth++
            }
        }
        return false
    }

    /** Returns (host, full lowercase text) of the browser address bar, if found. */
    fun readUrl(pkg: String, root: AccessibilityNodeInfo): Pair<String, String>? {
        for (id in Catalog.urlBarIds) {
            if (!id.startsWith("$pkg:")) continue
            val nodes = try { root.findAccessibilityNodeInfosByViewId(id) } catch (_: Exception) { null }
            val t = nodes?.firstOrNull()?.text?.toString()
            if (!t.isNullOrBlank()) Catalog.hostFromAddressBar(t)?.let { return it to t.lowercase() }
        }
        // Unknown browser: look for an address-bar-like field.
        val q = ArrayDeque<AccessibilityNodeInfo>(); q.add(root)
        var seen = 0
        while (q.isNotEmpty() && seen < 400) {
            val n = q.removeFirst(); seen++
            val id = n.viewIdResourceName?.lowercase()
            if (id != null && (id.contains("url") || id.contains("omnibox") || id.contains("address") || id.contains("location_bar"))) {
                val t = n.text?.toString()
                if (!t.isNullOrBlank()) Catalog.hostFromAddressBar(t)?.let { return it to t.lowercase() }
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let(q::add)
        }
        return null
    }

    /** Each text and description in a window as its own trimmed, lowercased line, in screen order. */
    fun nodeTexts(root: AccessibilityNodeInfo, limit: Int = 600): List<String> {
        val out = ArrayList<String>()
        val stack = ArrayDeque<AccessibilityNodeInfo>(); stack.push(root)
        var seen = 0
        // Depth-first, so a page header comes before the content below it.
        while (stack.isNotEmpty() && seen < limit) {
            val n = stack.pop(); seen++
            n.text?.toString()?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let(out::add)
            n.contentDescription?.toString()?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let(out::add)
            for (i in n.childCount - 1 downTo 0) n.getChild(i)?.let(stack::push)
        }
        return out
    }

    /** All visible text and descriptions in a window, lowercased. */
    fun collectText(root: AccessibilityNodeInfo, limit: Int = 700): String {
        val sb = StringBuilder()
        val q = ArrayDeque<AccessibilityNodeInfo>(); q.add(root)
        var seen = 0
        while (q.isNotEmpty() && seen < limit) {
            val n = q.removeFirst(); seen++
            n.text?.let { sb.append(it).append('\n') }
            n.contentDescription?.let { sb.append(it).append('\n') }
            for (i in 0 until n.childCount) n.getChild(i)?.let(q::add)
        }
        return sb.toString().lowercase()
    }

    /** Settings titles in the phone's own language, read from the Settings app, plus English. */
    fun loadSettingsMarkers(context: Context): SettingsMarkers {
        fun fromSettings(vararg names: String): List<String> {
            val out = mutableListOf<String>()
            for (pkg in listOf("com.android.settings", "com.samsung.android.settings")) {
                try {
                    val res = context.packageManager.getResourcesForApplication(pkg)
                    for (n in names) {
                        val id = res.getIdentifier(n, "string", pkg)
                        if (id != 0) res.getString(id).lowercase().trim().takeIf { it.length >= 4 }?.let(out::add)
                    }
                } catch (_: Exception) {}
            }
            return out
        }
        return SettingsMarkers(
            appInfoButtons = (fromSettings("force_stop", "uninstall_text", "clear_user_data_text", "clear_storage_btn_text") +
                listOf("force stop", "uninstall", "clear storage", "clear data", "deactivate & uninstall", "deactivate and uninstall"))
                .map { it.lowercase().trim() }.toSet(),
            specialAccess = listOf("permit usage access", "allow usage tracking", "allow display over other apps",
                "allow permission", "allow restricted settings"),
            // Only words found on the risky pages themselves, not their menu titles, so menus like System stay open.
            dateTime = (fromSettings("date_time_auto", "zone_auto_title", "date_time_set_time_title",
                "date_time_set_date_title", "date_time_set_timezone_title") +
                listOf("automatic date", "set time zone", "automatic time zone", "set date", "set time")).distinct(),
            developer = (fromSettings("enable_adb", "adb_wireless_settings") +
                listOf("usb debugging", "wireless debugging")).distinct(),
            reset = (fromSettings("main_clear_title", "main_clear_button_text", "main_clear_short_title") +
                listOf("factory data reset", "erase all data")).distinct(),
        )
    }
}
