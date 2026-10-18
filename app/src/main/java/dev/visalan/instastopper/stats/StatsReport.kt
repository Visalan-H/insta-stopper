package dev.visalan.instastopper.stats

import java.time.LocalDate
import java.time.ZoneId

data class StatEventRecord(val kind: StatKind, val at: Long)

/** [endAt] is null while the session is still open. */
data class ReelSessionRecord(val startAt: Long, val endAt: Long?)

data class DayStats(val reelMinutes: Long, val blocked: Int, val left: Int, val typedPast: Int)

data class PeriodReport(val days: List<Pair<LocalDate, DayStats>>, val totals: DayStats)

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

    /** Monday to Sunday week containing [date]. */
    fun weekPeriod(date: LocalDate, zone: ZoneId): StatsPeriod {
        val monday = date.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        return spanOf(monday, monday.plusDays(7), zone)
    }

    /** First to last day of the month containing [date]. */
    fun monthPeriod(date: LocalDate, zone: ZoneId): StatsPeriod {
        val first = date.withDayOfMonth(1)
        return spanOf(first, first.plusMonths(1), zone)
    }

    private fun spanOf(from: LocalDate, toExclusive: LocalDate, zone: ZoneId) = StatsPeriod(
        from.atStartOfDay(zone).toInstant().toEpochMilli(),
        toExclusive.atStartOfDay(zone).toInstant().toEpochMilli(),
    )

    /**
     * One [DayStats] per local day from [firstDay] for [dayCount] days, plus totals for the whole span.
     * Totals are computed on the whole span, so they can differ by a minute or two from the sum of
     * the rounded-down day buckets.
     */
    fun buckets(
        firstDay: LocalDate,
        dayCount: Int,
        zone: ZoneId,
        events: List<StatEventRecord>,
        sessions: List<ReelSessionRecord>,
        now: Long,
    ): PeriodReport {
        val days = (0 until dayCount).map { firstDay.plusDays(it.toLong()) }
        val perDay = days.map { it to forDay(it, zone, events, sessions, now) }
        val whole = spanOf(firstDay, firstDay.plusDays(dayCount.toLong()), zone)
        return PeriodReport(perDay, forPeriod(whole, events, sessions, now))
    }

    fun weekBuckets(
        date: LocalDate,
        zone: ZoneId,
        events: List<StatEventRecord>,
        sessions: List<ReelSessionRecord>,
        now: Long,
    ): PeriodReport {
        val monday = date.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        return buckets(monday, 7, zone, events, sessions, now)
    }

    fun monthBuckets(
        date: LocalDate,
        zone: ZoneId,
        events: List<StatEventRecord>,
        sessions: List<ReelSessionRecord>,
        now: Long,
    ): PeriodReport = buckets(date.withDayOfMonth(1), date.lengthOfMonth(), zone, events, sessions, now)

    fun forDay(
        date: LocalDate,
        zone: ZoneId,
        events: List<StatEventRecord>,
        sessions: List<ReelSessionRecord>,
        now: Long,
    ): DayStats = forPeriod(dayPeriod(date, zone), events, sessions, now)
}
