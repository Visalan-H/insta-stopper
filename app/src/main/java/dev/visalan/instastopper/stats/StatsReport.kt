package dev.visalan.instastopper.stats

import java.time.LocalDate
import java.time.ZoneId

data class StatEventRecord(val kind: StatKind, val at: Long)

/** [endAt] is null while the session is still open. */
data class ReelSessionRecord(val startAt: Long, val endAt: Long?)

data class DayStats(val reelMinutes: Long, val blocked: Int, val left: Int, val typedPast: Int)

/** A half-open span of epoch milliseconds, [startMs, endMs). Week and month buckets are just wider spans. */
data class StatsPeriod(val startMs: Long, val endMs: Long)

object StatsReport {
    /** Local midnight to the next local midnight. Handles 23 and 25 hour days. */
    fun dayPeriod(date: LocalDate, zone: ZoneId): StatsPeriod = StatsPeriod(
        date.atStartOfDay(zone).toInstant().toEpochMilli(),
        date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
    )

    /** Sessions are clipped to the period. Open sessions run up to [now]. Minutes round down. */
    fun forPeriod(
        period: StatsPeriod,
        events: List<StatEventRecord>,
        sessions: List<ReelSessionRecord>,
        now: Long,
    ): DayStats {
        val inPeriod = events.filter { it.at >= period.startMs && it.at < period.endMs }
        val reelMs = sessions.sumOf { s ->
            val from = maxOf(s.startAt, period.startMs)
            val to = minOf(s.endAt ?: now, period.endMs)
            maxOf(0L, to - from)
        }
        return DayStats(
            reelMinutes = reelMs / 60_000,
            blocked = inPeriod.count { it.kind == StatKind.BLOCKED },
            left = inPeriod.count { it.kind == StatKind.LEFT },
            typedPast = inPeriod.count { it.kind == StatKind.TYPED_PAST },
        )
    }

    fun forDay(
        date: LocalDate,
        zone: ZoneId,
        events: List<StatEventRecord>,
        sessions: List<ReelSessionRecord>,
        now: Long,
    ): DayStats = forPeriod(dayPeriod(date, zone), events, sessions, now)
}
