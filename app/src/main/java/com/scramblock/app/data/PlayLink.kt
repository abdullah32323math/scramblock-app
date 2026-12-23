package com.scramblock.app.data

import android.net.Uri

/** Reads app ids out of Play Store links people share or paste. */
object PlayLink {
    data class Parsed(val packageName: String, val label: String?)

    private val packageRegex = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

    fun isPackageName(s: String) = packageRegex.matches(s)

    /**
     * Accepts text like "Check out PUBG MOBILE https://play.google.com/store/apps/details?id=com.tencent.ig"
     * or "market://details?id=com.tencent.ig".
     */
    fun parse(text: String): Parsed? {
        val urlMatch = Regex("(https?://play\\.google\\.com/[^\\s]+|market://[^\\s]+)").find(text)
        val id = urlMatch?.value?.let { raw ->
            try { Uri.parse(raw).getQueryParameter("id") } catch (_: Exception) { null }
        } ?: Regex("[?&]id=([a-zA-Z0-9_.]+)").find(text)?.groupValues?.get(1)
        if (id == null || !isPackageName(id)) return null
        val label = urlMatch?.let { text.substring(0, it.range.first) }
            ?.replace(Regex("(?i)check out|on google play|get it on google play|:|-+$"), " ")
            ?.replace('"', ' ')?.replace('“', ' ')?.replace('”', ' ')
            ?.trim()?.takeIf { it.length in 2..60 }
        return Parsed(id, label)
    }
}
