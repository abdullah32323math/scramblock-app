package com.scramblock.app.guard

import android.content.Context
import com.scramblock.app.admin.Owner
import com.scramblock.app.data.AppState
import com.scramblock.app.data.Catalog
import com.scramblock.app.data.Schedule
import com.scramblock.app.data.Session
import com.scramblock.app.data.SessionMode
import com.scramblock.app.data.Store
import com.scramblock.app.data.TrustedClock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Starts, ends and checks sessions. Called by the guard service, the accessibility service and the screens. */
object Engine {

    const val MIN_SESSION_MS = 5L * 60 * 1000
    const val MAX_SESSION_MS = 7L * 24 * 3600 * 1000

    fun startSession(
        context: Context,
        durationMs: Long,
        mode: SessionMode,
        scheduleId: String? = null,
    ): Session {
        val now = TrustedClock.now()
        val length = durationMs.coerceIn(MIN_SESSION_MS, MAX_SESSION_MS)
        val st = Store.update { s ->
            val existing = s.session?.takeIf { now < it.endAt }
            if (existing != null) {
                // Never shorten a running commitment, only extend it.
                s.copy(session = existing.copy(endAt = maxOf(existing.endAt, now + length)))
            } else {
                s.copy(session = buildSession(s, now, now + length, mode, scheduleId))
            }
        }
        val session = st.session!!
        GuardService.start(context)
        return session
    }

    private fun buildSession(s: AppState, start: Long, end: Long, mode: SessionMode, scheduleId: String?): Session {
        val mappedSites = s.blockedApps.flatMap { Catalog.appSites[it].orEmpty() }
        return Session(
            id = Store.newId(),
            mode = mode,
            startAt = start,
            endAt = end,
            blocked = s.blockedApps,
            allowed = s.allowedApps,
            sites = s.sites + mappedSites,
            blockPlayStore = s.settings.blockPlayStoreInSession,
            scheduleId = scheduleId,
        )
    }

    /** Add apps or sites to a running session. Loosening is never possible mid-session. */
    fun strengthen(addApps: Set<String> = emptySet(), addSites: Set<String> = emptySet()) {
        Store.update { s ->
            val cur = s.session ?: return@update s
            val mapped = addApps.flatMap { Catalog.appSites[it].orEmpty() }
            s.copy(session = cur.copy(blocked = cur.blocked + addApps, sites = cur.sites + addSites + mapped))
        }
    }

    /** Called often. Ends finished sessions and starts scheduled ones. */
    fun tick(context: Context) {
        val now = TrustedClock.now()
        val st = Store.current
        val session = st.session
        if (session != null && now >= session.endAt) {
            complete(context, session)
        }
        if (Store.activeSession(now) == null) {
            for (sch in st.schedules) {
                if (!sch.enabled || sch.days.isEmpty()) continue
                val occ = activeOccurrence(sch, now) ?: continue
                val suppressedUntil = st.suppressed[sch.id] ?: 0L
                if (now < suppressedUntil) continue
                startSession(context, occ.second - now, sch.mode, sch.id)
                break
            }
        }
    }

    /** Returns (start, end) of the schedule's window that contains [now], if any. */
    fun activeOccurrence(sch: Schedule, now: Long, zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long>? {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        for (startDay in listOf(today, today.minusDays(1))) {
            if (startDay.dayOfWeek.value !in sch.days) continue
            val start = startDay.atStartOfDay(zone).plusMinutes(sch.startMinute.toLong())
            var lengthMin = (sch.endMinute - sch.startMinute).toLong()
            if (lengthMin <= 0) lengthMin += 24 * 60
            val end = start.plusMinutes(lengthMin)
            val s = start.toInstant().toEpochMilli()
            val e = end.toInstant().toEpochMilli()
            if (now in s until e) return s to e
        }
        return null
    }

    /** The next time this schedule starts, for display. */
    fun nextStart(sch: Schedule, now: Long, zone: ZoneId = ZoneId.systemDefault()): ZonedDateTime? {
        if (sch.days.isEmpty()) return null
        val base = Instant.ofEpochMilli(now).atZone(zone)
        for (i in 0..7) {
            val day = base.toLocalDate().plusDays(i.toLong())
            if (day.dayOfWeek.value !in sch.days) continue
            val start = day.atStartOfDay(zone).plusMinutes(sch.startMinute.toLong())
            if (start.toInstant().toEpochMilli() > now) return start
        }
        return null
    }

    private fun complete(context: Context, session: Session) {
        val now = TrustedClock.now()
        Store.update { s ->
            if (s.session?.id != session.id) return@update s
            val day = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
            val st = s.stats
            val streak = when (st.lastStreakDay) {
                day -> st.streak
                day - 1 -> st.streak + 1
                else -> 1
            }
            s.copy(
                session = null,
                stats = st.copy(
                    completed = st.completed + 1,
                    focusMinutes = st.focusMinutes + session.durationMs / 60_000,
                    focusByDay = st.addToDay(st.focusByDay, day, session.durationMs / 60_000),
                    streak = streak,
                    bestStreak = maxOf(st.bestStreak, streak),
                    lastStreakDay = day,
                ),
                emergencyLog = s.emergencyLog.filter { it > now - 8L * 24 * 3600 * 1000 },
            )
        }
        Owner.retireOwnerMode(context)
        Notifications.sessionComplete(context, session)
    }

    /**
     * Ends the running session early.
     * @param emergency true for one of the 2 weekly emergency unlocks, false for the full puzzle.
     */
    fun breakSession(context: Context, emergency: Boolean) {
        val now = TrustedClock.now()
        Store.update { s ->
            val cur = s.session ?: return@update s
            val st = s.stats
            val focused = ((now - cur.startAt).coerceAtLeast(0)) / 60_000
            val byDay = st.addToDay(st.focusByDay, LocalDate.now(ZoneId.systemDefault()).toEpochDay(), focused)
            s.copy(
                session = null,
                stats = if (emergency) st.copy(emergencies = st.emergencies + 1, focusMinutes = st.focusMinutes + focused, focusByDay = byDay)
                else st.copy(broken = st.broken + 1, streak = 0, focusMinutes = st.focusMinutes + focused, focusByDay = byDay),
                emergencyLog = if (emergency) s.emergencyLog + now else s.emergencyLog,
                suppressed = if (cur.scheduleId != null) s.suppressed + (cur.scheduleId to cur.endAt) else s.suppressed,
            )
        }
        Owner.retireOwnerMode(context)
    }

    /**
     * Protection was switched off during a session (a permission pulled or device admin turned off).
     * That counts as breaking the commitment, once per session. The session itself keeps its end time,
     * and blocking resumes as soon as protection is back.
     */
    fun countTamper() {
        val session = Store.activeSession() ?: return
        Store.update { s ->
            if (s.tamperCountedFor == session.id) s
            else s.copy(tamperCountedFor = session.id, stats = s.stats.copy(broken = s.stats.broken + 1, streak = 0))
        }
    }

    fun countBlockedAttempt() {
        val day = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
        Store.update { s ->
            val st = s.stats
            s.copy(stats = st.copy(blockedAttempts = st.blockedAttempts + 1, blockedByDay = st.addToDay(st.blockedByDay, day, 1)))
        }
    }
}
