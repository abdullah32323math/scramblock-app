package com.scramblock.app.data

import android.net.Uri

/** Fixed knowledge about well-known apps, browsers and system screens. */
object Catalog {

    /** Websites that belong to popular apps, so blocking the app also blocks its site. */
    val appSites: Map<String, List<String>> = mapOf(
        "com.instagram.android" to listOf("instagram.com"),
        "com.instagram.lite" to listOf("instagram.com"),
        "com.facebook.katana" to listOf("facebook.com", "fb.com", "fb.watch"),
        "com.facebook.lite" to listOf("facebook.com", "fb.com"),
        "com.facebook.orca" to listOf("messenger.com"),
        "com.google.android.youtube" to listOf("youtube.com", "youtu.be"),
        "com.zhiliaoapp.musically" to listOf("tiktok.com"),
        "com.ss.android.ugc.trill" to listOf("tiktok.com"),
        "com.twitter.android" to listOf("twitter.com", "x.com"),
        "com.reddit.frontpage" to listOf("reddit.com"),
        "com.snapchat.android" to listOf("snapchat.com"),
        "com.netflix.mediaclient" to listOf("netflix.com"),
        "com.pinterest" to listOf("pinterest.com"),
        "com.linkedin.android" to listOf("linkedin.com"),
        "com.discord" to listOf("discord.com"),
        "tv.twitch.android.app" to listOf("twitch.tv"),
        "com.amazon.avod.thirdpartyclient" to listOf("primevideo.com"),
        "com.tencent.ig" to listOf("pubgmobile.com"),
        "com.pubg.imobile" to listOf("battlegroundsmobileindia.com"),
        "com.dts.freefireth" to listOf("ff.garena.com"),
        "com.whatsapp" to listOf("web.whatsapp.com"),
        "org.telegram.messenger" to listOf("web.telegram.org"),
        "com.google.android.apps.youtube.music" to listOf("music.youtube.com"),
        "com.spotify.music" to listOf("open.spotify.com"),
        "com.threads.android" to listOf("threads.net", "threads.com"),
        "com.bereal.ft" to listOf("bere.al"),
        "com.tumblr" to listOf("tumblr.com"),
        "com.quora.android" to listOf("quora.com"),
    )

    /** Address bar view ids of common browsers. Unknown browsers fall back to a generic search. */
    val urlBarIds: List<String> = listOf(
        "com.android.chrome:id/url_bar",
        "com.chrome.beta:id/url_bar",
        "com.chrome.dev:id/url_bar",
        "com.chrome.canary:id/url_bar",
        "com.brave.browser:id/url_bar",
        "com.microsoft.emmx:id/url_bar",
        "com.vivaldi.browser:id/url_bar",
        "com.kiwibrowser.browser:id/url_bar",
        "org.chromium.chrome:id/url_bar",
        "com.sec.android.app.sbrowser:id/location_bar_edit_text",
        "com.sec.android.app.sbrowser.beta:id/location_bar_edit_text",
        "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
        "org.mozilla.firefox_beta:id/mozac_browser_toolbar_url_view",
        "org.mozilla.fenix:id/mozac_browser_toolbar_url_view",
        "org.mozilla.focus:id/display_url",
        "org.mozilla.klar:id/display_url",
        "com.opera.browser:id/url_field",
        "com.opera.mini.native:id/url_field",
        "com.opera.gx:id/url_field",
        "com.duckduckgo.mobile.android:id/omnibarTextInput",
        "com.mi.globalbrowser:id/url",
        "com.android.browser:id/url",
        "com.UCMobile.intl:id/url_bar",
        "com.yandex.browser:id/bro_omnibar_address_title_text",
        "com.ecosia.android:id/url_bar",
        "com.huawei.browser:id/url_bar",
        "com.heytap.browser:id/url_bar",
    )

    /** Packages whose screens can switch protection off. Watched during sessions. */
    val settingsLikePackages: Set<String> = setOf(
        "com.android.settings",
        "com.samsung.android.settings",
        "com.miui.securitycenter",
        "com.coloros.safecenter",
        "com.oplus.safecenter",
        "com.huawei.systemmanager",
        "com.vivo.permissionmanager",
        "com.iqoo.secure",
        "com.samsung.android.lool",
        "com.samsung.accessibility",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
        "com.samsung.android.sm.devicesecurity",
        "com.transsion.phonemaster",
    )

    /** Always allowed, even in whole-phone lock: the system shell, phone calls for emergencies, keyboards are added at runtime. */
    val alwaysAllowed: Set<String> = setOf(
        "android",
        "com.android.systemui",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.google.android.apps.safetyhub",
        "com.android.stk",
        "com.android.incallui",
        "com.samsung.android.incallui",
        "com.google.android.dialer.emergency",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
    )

    const val PLAY_STORE = "com.android.vending"
    const val SYSTEM_UI = "com.android.systemui"

    /**
     * Websites that belong to an app, for offering to forbid them along with it.
     * Looks up the app id, then matches the name or keyword against known sites (e.g. "Facebook" -> facebook.com, fb.com).
     */
    fun sitesFor(packageName: String?, name: String?): List<String> {
        val out = linkedSetOf<String>()
        packageName?.let { appSites[it]?.let(out::addAll) }
        val n = name?.lowercase()?.filter { it.isLetterOrDigit() }.orEmpty()
        if (n.length >= 3) {
            for (d in appSites.values.flatten()) {
                val brand = d.removePrefix("web.").removePrefix("open.").removePrefix("music.").substringBefore('.')
                if (brand.length >= 3 && (n.contains(brand) || brand.contains(n))) out += d
            }
        }
        // Brands whose short domains don't contain the name.
        if (out.any { it == "facebook.com" }) out += listOf("fb.com", "fb.watch")
        if (out.any { it == "twitter.com" }) out += "x.com"
        if (out.any { it == "youtube.com" }) out += "youtu.be"
        return out.toList()
    }

    /** Normalise a typed or shared web address into a bare domain like "instagram.com". */
    fun normaliseDomain(input: String): String? {
        var s = input.trim().lowercase()
        if (s.isEmpty()) return null
        if (!s.contains("://")) s = "https://$s"
        val host = try { Uri.parse(s).host } catch (_: Exception) { null } ?: return null
        val h = host.removePrefix("www.").removePrefix("m.").removePrefix("mobile.")
        return h.takeIf { it.contains('.') && it.length >= 4 && it.all { c -> c.isLetterOrDigit() || c == '.' || c == '-' } }
    }

    /** Prefixes that are the same site as the bare domain. */
    private val samePrefixes = listOf("www.", "m.", "mobile.")

    /** True if [host] is [domain] itself or its www, m or mobile version. Other subdomains don't count. */
    fun hostMatches(host: String, domain: String): Boolean {
        val h = host.lowercase().trimEnd('.')
        val d = domain.lowercase().trimEnd('.')
        return h == d || samePrefixes.any { h == it + d }
    }

    /** Endings that come in two parts, like example.co.uk or example.com.bd. */
    private val secondLevel = setOf("co", "com", "net", "org", "ac", "gov", "edu", "or", "ne", "go")

    /**
     * True if [host]'s own name is exactly [word]: "facebook" matches facebook.com, www.facebook.com,
     * m.facebook.com and facebook.co.uk, but not notfacebook.com, facebook.example.com or an address
     * that merely contains the word.
     */
    fun siteNameIs(host: String, word: String): Boolean {
        var h = host.lowercase().trimEnd('.')
        samePrefixes.firstOrNull { h.startsWith(it) }?.let { h = h.removePrefix(it) }
        val parts = h.split('.')
        val name = when {
            parts.size == 2 -> parts[0]
            parts.size == 3 && parts[1] in secondLevel && parts[2].length == 2 -> parts[0]
            else -> return false
        }
        return name.isNotEmpty() && name == word.lowercase().filter { it.isLetterOrDigit() || it == '-' }
    }

    /** Pull a host out of what an address bar shows ("instagram.com/reels", "https://m.youtube.com/..."). */
    fun hostFromAddressBar(text: String): String? {
        val t = text.trim().lowercase()
        if (t.isEmpty() || t.contains(' ')) return null
        val withScheme = if (t.contains("://")) t else "https://$t"
        val host = try { Uri.parse(withScheme).host } catch (_: Exception) { null } ?: return null
        return host.takeIf { it.contains('.') }
    }
}
