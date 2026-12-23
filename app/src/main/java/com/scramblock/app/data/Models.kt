package com.scramblock.app.data

import org.json.JSONArray
import org.json.JSONObject

enum class SessionMode { APPS, PHONE }

/** A running commitment. Times are "trusted" milliseconds from [TrustedClock]. */
data class Session(
    val id: String,
    val mode: SessionMode,
    val startAt: Long,
    val endAt: Long,
    val blocked: Set<String>,
    val allowed: Set<String>,
    val sites: Set<String>,
    val blockPlayStore: Boolean,
    val scheduleId: String? = null,
) {
    val durationMs: Long get() = endAt - startAt

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("mode", mode.name).put("startAt", startAt).put("endAt", endAt)
        .put("blocked", blocked.toJsonArray()).put("allowed", allowed.toJsonArray())
        .put("sites", sites.toJsonArray()).put("blockPlayStore", blockPlayStore)
        .put("scheduleId", scheduleId ?: JSONObject.NULL)

    companion object {
        fun fromJson(o: JSONObject) = Session(
            id = o.getString("id"),
            mode = SessionMode.valueOf(o.optString("mode", "APPS")),
            startAt = o.getLong("startAt"),
            endAt = o.getLong("endAt"),
            blocked = o.optJSONArray("blocked").toStringSet(),
            allowed = o.optJSONArray("allowed").toStringSet(),
            sites = o.optJSONArray("sites").toStringSet(),
            blockPlayStore = o.optBoolean("blockPlayStore"),
            scheduleId = if (o.isNull("scheduleId")) null else o.optString("scheduleId"),
        )
    }
}

/**
 * A website forbidden at all times: a domain (with its www, m and mobile versions, no other subdomains),
 * or a word that is the site's whole name (see [Catalog.siteNameIs]).
 */
data class SiteBlock(
    val id: String,
    val domain: String?,
    val keyword: String?,
    val addedAt: Long,
) {
    val title: String get() = domain ?: keyword ?: "Unknown site"

    /** [host] is the address bar's host. [full] (its whole text) is no longer used: a word must be the site's name. */
    @Suppress("UNUSED_PARAMETER")
    fun matches(host: String, full: String): Boolean =
        (domain != null && Catalog.hostMatches(host, domain)) ||
            (keyword != null && keyword.length >= 3 && Catalog.siteNameIs(host, keyword))

    fun toJson(): JSONObject = JSONObject().put("id", id)
        .put("domain", domain ?: JSONObject.NULL)
        .put("keyword", keyword ?: JSONObject.NULL)
        .put("addedAt", addedAt)

    companion object {
        fun fromJson(o: JSONObject) = SiteBlock(
            id = o.getString("id"),
            domain = o.optNullableString("domain"),
            keyword = o.optNullableString("keyword"),
            addedAt = o.optLong("addedAt"),
        )
    }
}

/** A Settings page forbidden at all times: one of [SettingsPages.presets], or any page whose title contains a word. */
data class SettingsBlock(
    val id: String,
    val preset: String?,
    val keyword: String?,
    val addedAt: Long,
) {
    val title: String get() = SettingsPages.preset(preset)?.title ?: keyword?.let { "Pages titled \"$it\"" } ?: "Unknown page"

    fun toJson(): JSONObject = JSONObject().put("id", id)
        .put("preset", preset ?: JSONObject.NULL)
        .put("keyword", keyword ?: JSONObject.NULL)
        .put("addedAt", addedAt)

    companion object {
        fun fromJson(o: JSONObject) = SettingsBlock(
            id = o.getString("id"),
            preset = o.optNullableString("preset"),
            keyword = o.optNullableString("keyword"),
            addedAt = o.optLong("addedAt"),
        )
    }
}

/**
 * An app that must never be used. A link or app id matches that exact package only. A typed name matches
 * only an app whose displayed name is that name (capitals, spaces and punctuation ignored), never its package.
 */
data class InstallBlock(
    val id: String,
    val packageName: String?,
    val keyword: String?,
    val label: String?,
    val addedAt: Long,
) {
    val title: String get() = label ?: packageName ?: keyword ?: "Unknown app"

    fun toJson(): JSONObject = JSONObject().put("id", id)
        .put("packageName", packageName ?: JSONObject.NULL)
        .put("keyword", keyword ?: JSONObject.NULL)
        .put("label", label ?: JSONObject.NULL)
        .put("addedAt", addedAt)

    companion object {
        fun fromJson(o: JSONObject) = InstallBlock(
            id = o.getString("id"),
            packageName = o.optNullableString("packageName"),
            keyword = o.optNullableString("keyword"),
            label = o.optNullableString("label"),
            addedAt = o.optLong("addedAt"),
        )
    }
}

/** A repeating session window, e.g. every night 23:00 to 07:00. Days use java.time DayOfWeek values 1 (Mon) to 7 (Sun). */
data class Schedule(
    val id: String,
    val name: String,
    val days: Set<Int>,
    val startMinute: Int,
    val endMinute: Int,
    val mode: SessionMode,
    val enabled: Boolean,
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name)
        .put("days", JSONArray(days.toList())).put("startMinute", startMinute)
        .put("endMinute", endMinute).put("mode", mode.name).put("enabled", enabled)

    companion object {
        fun fromJson(o: JSONObject): Schedule {
            val arr = o.optJSONArray("days") ?: JSONArray()
            return Schedule(
                id = o.getString("id"),
                name = o.optString("name", "Schedule"),
                days = (0 until arr.length()).map { arr.getInt(it) }.toSet(),
                startMinute = o.optInt("startMinute"),
                endMinute = o.optInt("endMinute"),
                mode = SessionMode.valueOf(o.optString("mode", "APPS")),
                enabled = o.optBoolean("enabled", true),
            )
        }
    }
}

data class Stats(
    val completed: Int = 0,
    val broken: Int = 0,
    val emergencies: Int = 0,
    val focusMinutes: Long = 0,
    val blockedAttempts: Long = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val lastStreakDay: Long = -1,
    /** Focused minutes per local day (epoch day), last [DAYS_KEPT] days only. */
    val focusByDay: Map<Long, Long> = emptyMap(),
    /** Blocked attempts per local day (epoch day), last [DAYS_KEPT] days only. */
    val blockedByDay: Map<Long, Long> = emptyMap(),
) {
    fun toJson(): JSONObject = JSONObject().put("completed", completed).put("broken", broken)
        .put("emergencies", emergencies).put("focusMinutes", focusMinutes)
        .put("blockedAttempts", blockedAttempts).put("streak", streak)
        .put("bestStreak", bestStreak).put("lastStreakDay", lastStreakDay)
        .put("focusByDay", focusByDay.toDayJson()).put("blockedByDay", blockedByDay.toDayJson())

    /** Adds [amount] to [day] in one of the per-day maps and drops days older than [DAYS_KEPT]. */
    fun addToDay(map: Map<Long, Long>, day: Long, amount: Long): Map<Long, Long> =
        (map + (day to (map[day] ?: 0L) + amount)).filterKeys { it > day - DAYS_KEPT }

    companion object {
        fun fromJson(o: JSONObject?) = if (o == null) Stats() else Stats(
            completed = o.optInt("completed"), broken = o.optInt("broken"),
            emergencies = o.optInt("emergencies"), focusMinutes = o.optLong("focusMinutes"),
            blockedAttempts = o.optLong("blockedAttempts"), streak = o.optInt("streak"),
            bestStreak = o.optInt("bestStreak"), lastStreakDay = o.optLong("lastStreakDay", -1),
            focusByDay = o.optJSONObject("focusByDay").toDayMap(),
            blockedByDay = o.optJSONObject("blockedByDay").toDayMap(),
        )

        const val DAYS_KEPT = 14L
    }
}

private fun Map<Long, Long>.toDayJson(): JSONObject = JSONObject().also { o -> forEach { (k, v) -> o.put(k.toString(), v) } }

private fun JSONObject?.toDayMap(): Map<Long, Long> {
    if (this == null) return emptyMap()
    val out = HashMap<Long, Long>()
    for (k in keys()) k.toLongOrNull()?.let { out[it] = optLong(k) }
    return out
}

data class Settings(
    val blockPlayStoreInSession: Boolean = false,
    val blockDeveloperOptions: Boolean = false,
    val blockFactoryResetPage: Boolean = false,
    val defaultMode: SessionMode = SessionMode.APPS,
    /** Old option (no longer shown): cover the whole Settings app during sessions. Kept so saved data still loads. */
    val lockWholeSettings: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().put("blockPlayStoreInSession", blockPlayStoreInSession)
        .put("blockDeveloperOptions", blockDeveloperOptions)
        .put("blockFactoryResetPage", blockFactoryResetPage)
        .put("defaultMode", defaultMode.name)
        .put("lockWholeSettings", lockWholeSettings)

    companion object {
        fun fromJson(o: JSONObject?) = if (o == null) Settings() else Settings(
            blockPlayStoreInSession = o.optBoolean("blockPlayStoreInSession", false),
            blockDeveloperOptions = o.optBoolean("blockDeveloperOptions", false),
            blockFactoryResetPage = o.optBoolean("blockFactoryResetPage", false),
            defaultMode = SessionMode.valueOf(o.optString("defaultMode", "APPS")),
            lockWholeSettings = o.optBoolean("lockWholeSettings", false),
        )
    }
}

/** Everything the app remembers, saved as one JSON document. */
data class AppState(
    val setupDone: Boolean = false,
    val blockedApps: Set<String> = emptySet(),
    val allowedApps: Set<String> = emptySet(),
    val sites: Set<String> = emptySet(),
    val installBlocks: List<InstallBlock> = emptyList(),
    val schedules: List<Schedule> = emptyList(),
    val session: Session? = null,
    val settings: Settings = Settings(),
    val stats: Stats = Stats(),
    /** Trusted times of emergency session unlocks (2 allowed per rolling 7 days). */
    val emergencyLog: List<Long> = emptyList(),
    /** Trusted times of emergency install-block removals (1 allowed per rolling 30 days). */
    val installEmergencyLog: List<Long> = emptyList(),
    /** Schedule id -> start of an occurrence the user broke, so it does not restart straight away. */
    val suppressed: Map<String, Long> = emptyMap(),
    /** Packages suspended by the old device owner mode, so the clean-up can release them. */
    val suspendedByUs: Set<String> = emptySet(),
    /** Trusted times of easy password resets (2 allowed per rolling 30 days). */
    val easyResetLog: List<Long> = emptyList(),
    /** Trusted time the long password reset's 30 minute wait began, or null when none is running. */
    val resetWaitStart: Long? = null,
    /** When the hard uninstall wait started (trusted ms), or null. */
    val hardUninstallStart: Long? = null,
    /** Hard uninstall steps finished after the wait: 1 = breathing, 2 = first paragraph. */
    val hardUninstallDone: Int = 0,
    /** Websites forbidden at all times. */
    val siteBlocks: List<SiteBlock> = emptyList(),
    /** Trusted times of emergency removals of a forbidden website (1 allowed per rolling 30 days). */
    val siteEmergencyLog: List<Long> = emptyList(),
    /** Settings pages forbidden at all times. */
    val settingsBlocks: List<SettingsBlock> = emptyList(),
    /** Trusted times of emergency removals of a forbidden Settings page (1 allowed per rolling 30 days). */
    val settingsEmergencyLog: List<Long> = emptyList(),
    /** Id of the session already counted as broken because protection was switched off, so it counts once. */
    val tamperCountedFor: String? = null,
) {
    /** Blocks that last beyond a session: forbidden installs and forbidden websites. */
    val hasLongTermBlocks: Boolean get() = installBlocks.isNotEmpty() || siteBlocks.isNotEmpty() || settingsBlocks.isNotEmpty()
    fun toJson(): JSONObject {
        val sup = JSONObject(); suppressed.forEach { (k, v) -> sup.put(k, v) }
        return JSONObject()
            .put("setupDone", setupDone)
            .put("blockedApps", blockedApps.toJsonArray())
            .put("allowedApps", allowedApps.toJsonArray())
            .put("sites", sites.toJsonArray())
            .put("installBlocks", JSONArray(installBlocks.map { it.toJson() }))
            .put("schedules", JSONArray(schedules.map { it.toJson() }))
            .put("session", session?.toJson() ?: JSONObject.NULL)
            .put("settings", settings.toJson())
            .put("stats", stats.toJson())
            .put("emergencyLog", JSONArray(emergencyLog))
            .put("installEmergencyLog", JSONArray(installEmergencyLog))
            .put("suppressed", sup)
            .put("suspendedByUs", suspendedByUs.toJsonArray())
            .put("easyResetLog", JSONArray(easyResetLog))
            .put("resetWaitStart", resetWaitStart ?: JSONObject.NULL)
            .put("hardUninstallStart", hardUninstallStart ?: JSONObject.NULL)
            .put("hardUninstallDone", hardUninstallDone)
            .put("siteBlocks", JSONArray(siteBlocks.map { it.toJson() }))
            .put("siteEmergencyLog", JSONArray(siteEmergencyLog))
            .put("tamperCountedFor", tamperCountedFor ?: JSONObject.NULL)
            .put("settingsBlocks", JSONArray(settingsBlocks.map { it.toJson() }))
            .put("settingsEmergencyLog", JSONArray(settingsEmergencyLog))
    }

    companion object {
        fun fromJson(o: JSONObject): AppState {
            val sup = o.optJSONObject("suppressed")
            val supMap = mutableMapOf<String, Long>()
            sup?.keys()?.forEach { k -> supMap[k] = sup.optLong(k) }
            return AppState(
                setupDone = o.optBoolean("setupDone"),
                blockedApps = o.optJSONArray("blockedApps").toStringSet(),
                allowedApps = o.optJSONArray("allowedApps").toStringSet(),
                sites = o.optJSONArray("sites").toStringSet(),
                installBlocks = o.optJSONArray("installBlocks").mapObjects { InstallBlock.fromJson(it) },
                schedules = o.optJSONArray("schedules").mapObjects { Schedule.fromJson(it) },
                session = o.optJSONObject("session")?.let { Session.fromJson(it) },
                settings = Settings.fromJson(o.optJSONObject("settings")),
                stats = Stats.fromJson(o.optJSONObject("stats")),
                emergencyLog = o.optJSONArray("emergencyLog").toLongList(),
                installEmergencyLog = o.optJSONArray("installEmergencyLog").toLongList(),
                suppressed = supMap,
                suspendedByUs = o.optJSONArray("suspendedByUs").toStringSet(),
                easyResetLog = o.optJSONArray("easyResetLog").toLongList(),
                resetWaitStart = if (o.has("resetWaitStart") && !o.isNull("resetWaitStart")) o.optLong("resetWaitStart") else null,
                hardUninstallStart = if (o.has("hardUninstallStart") && !o.isNull("hardUninstallStart")) o.optLong("hardUninstallStart") else null,
                hardUninstallDone = o.optInt("hardUninstallDone", 0),
                siteBlocks = o.optJSONArray("siteBlocks").mapObjects { SiteBlock.fromJson(it) },
                siteEmergencyLog = o.optJSONArray("siteEmergencyLog").toLongList(),
                tamperCountedFor = o.optNullableString("tamperCountedFor"),
                settingsBlocks = o.optJSONArray("settingsBlocks").mapObjects { SettingsBlock.fromJson(it) },
                settingsEmergencyLog = o.optJSONArray("settingsEmergencyLog").toLongList(),
            )
        }
    }
}

internal fun Set<String>.toJsonArray(): JSONArray = JSONArray(this.toList())

internal fun JSONArray?.toStringSet(): Set<String> {
    if (this == null) return emptySet()
    return (0 until length()).map { getString(it) }.toSet()
}

internal fun JSONArray?.toLongList(): List<Long> {
    if (this == null) return emptyList()
    return (0 until length()).map { getLong(it) }
}

internal fun <T> JSONArray?.mapObjects(f: (JSONObject) -> T): List<T> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { i -> optJSONObject(i)?.let(f) }
}

internal fun JSONObject.optNullableString(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
