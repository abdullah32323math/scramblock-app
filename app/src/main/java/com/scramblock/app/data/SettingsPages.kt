package com.scramblock.app.data

import android.content.Context

/**
 * Settings pages that can be forbidden. A page is recognised by its title, in the phone's own
 * language (read from the Settings app) and in English. Pages needed for emergency calls are never offered.
 */
object SettingsPages {

    class Preset(
        val id: String,
        val title: String,
        val english: List<String>,
        val resNames: List<String>,
        /** Shown before forbidding, when the page matters for managing the phone. */
        val warning: String? = null,
    )

    private const val NETWORK_WARNING =
        "You won't be able to change these connections from Settings. The quick settings toggles still work."

    val presets: List<Preset> = listOf(
        Preset("accessibility", "Accessibility", listOf("accessibility"), listOf("accessibility_settings")),
        Preset("network", "Network & internet / Connections",
            listOf("network and internet", "network & internet", "connections", "internet", "network"),
            listOf("network_dashboard_title"), NETWORK_WARNING),
        Preset("wifi", "Wi-Fi", listOf("wi-fi", "wifi", "wlan"), listOf("wifi_settings", "wifi_settings_title"), NETWORK_WARNING),
        Preset("mobile", "Mobile network & SIMs",
            listOf("mobile network", "mobile networks", "sims", "sim manager", "sim card manager", "mobile data", "data usage"),
            listOf("network_settings_title", "data_usage_summary_title"), NETWORK_WARNING),
        Preset("airplane", "Airplane mode", listOf("airplane mode", "flight mode", "aeroplane mode"), listOf("airplane_mode"),
            "Airplane mode in quick settings still works."),
        Preset("vpn", "VPN", listOf("vpn"), listOf("vpn_settings_title", "vpn_settings_name")),
        Preset("bluetooth", "Bluetooth", listOf("bluetooth"), listOf("bluetooth_settings", "bluetooth_settings_title"), NETWORK_WARNING),
        Preset("hotspot", "Hotspot & tethering",
            listOf("hotspot and tethering", "hotspot & tethering", "mobile hotspot and tethering", "tethering", "hotspot"),
            listOf("tether_settings_title_all")),
        Preset("apps", "Apps", listOf("apps", "applications", "all apps", "see all apps", "app management"),
            listOf("apps_dashboard_title", "applications_settings"),
            "You won't be able to open any app's info page, clear an app's data or change its permissions from Settings."),
        Preset("accounts", "Accounts",
            listOf("accounts", "passwords and accounts", "passwords & accounts", "accounts and backup", "passwords, passkeys and accounts"),
            listOf("account_dashboard_title")),
        Preset("location", "Location", listOf("location"), listOf("location_settings_title")),
        Preset("datetime", "Date & time", listOf("date and time", "date & time"), listOf("date_and_time")),
        Preset("developer", "Developer options", listOf("developer options"), listOf("development_settings_title")),
        Preset("reset", "Reset options", listOf("reset options", "reset"), listOf("reset_dashboard_title"),
            "This also closes factory reset in Settings. The recovery menu still works."),
    )

    fun preset(id: String?): Preset? = presets.firstOrNull { it.id == id }

    /** Words that may never be forbidden, so emergency calls and safety features stay reachable. */
    private val protectedWords = listOf("emergency", "sos", "safety")

    fun isProtectedKeyword(k: String): Boolean = protectedWords.any { normalise(k).contains(it) }

    fun normalise(s: String): String =
        s.lowercase().replace("&", "and").replace(Regex("\\s+"), " ").trim()

    /** Page titles for each preset, in the phone's language plus English, normalised. */
    fun loadTitles(context: Context): Map<String, Set<String>> {
        val out = HashMap<String, Set<String>>()
        for (p in presets) {
            val titles = HashSet<String>()
            p.english.forEach { titles += normalise(it) }
            for (pkg in listOf("com.android.settings", "com.samsung.android.settings")) {
                try {
                    val res = context.packageManager.getResourcesForApplication(pkg)
                    for (n in p.resNames) {
                        val id = res.getIdentifier(n, "string", pkg)
                        if (id != 0) res.getString(id).takeIf { it.length in 2..40 }?.let { titles += normalise(it) }
                    }
                } catch (_: Exception) {}
            }
            out[p.id] = titles
        }
        return out
    }
}
