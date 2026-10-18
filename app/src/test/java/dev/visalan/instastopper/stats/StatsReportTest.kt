package dev.visalan.instastopper.stats

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class StatsReportTest {
    private val utc = ZoneOffset.UTC
    private val day = LocalDate.of(2026, 3, 10)
    private val midnight = day.atStartOfDay(utc).toInstant().toEpochMilli()
    private val min = 60_000L

    private fun report(
        events: List<StatEventRecord> = emptyList(),
        sessions: List<ReelSessionRecord> = emptyList(),
        zone: ZoneId = utc,
        date: LocalDate = day,
        now: Long = midnight + 24 * 60 * min,
        reading: List<ReelSessionRecord> = emptyList(),
    ) = StatsReport.forDay(date, zone, events, sessions, now, reading)

    @Test fun emptyDayIsZero() {
        assertEquals(DayStats(0, 0, 0, 0), report())
    }

    @Test fun countsEachKindInsideTheDay() {
        val events = listOf(
            StatEventRecord(StatKind.BLOCKED, midnight + 1),
            StatEventRecord(StatKind.BLOCKED, midnight + 2),
            StatEventRecord(StatKind.LEFT, midnight + 3),
            StatEventRecord(StatKind.TYPED_PAST, midnight + 4),
            StatEventRecord(StatKind.BLOCKED, midnight - 1),
            StatEventRecord(StatKind.LEFT, midnight + 24 * 60 * min),
        )
        assertEquals(DayStats(0, 2, 1, 1), report(events))
    }

    @Test fun countsReadInstead() {
        val events = listOf(
            StatEventRecord(StatKind.READ_INSTEAD, midnight + 1),
            StatEventRecord(StatKind.READ_INSTEAD, midnight + 2),
            StatEventRecord(StatKind.READ_INSTEAD, midnight - 1),
        )
        assertEquals(DayStats(0, 0, 0, 0, readInstead = 2), report(events))
    }

    @Test fun readingMinutesClipToTheDayAndKeepOpenSessionsRunning() {
        val reading = listOf(
            ReelSessionRecord(midnight - 10 * min, midnight + 4 * min),
            ReelSessionRecord(midnight + 100 * min, null),
        )
        val r = report(reading = reading, now = midnight + 110 * min)
        assertEquals(14, r.readingMinutes)
        assertEquals(0, r.reelMinutes)
    }

    @Test fun weekTotalsIncludeReading() {
        val reading = listOf(ReelSessionRecord(midnight + 5 * min, midnight + 12 * min))
        val r = StatsReport.weekBuckets(day, utc, emptyList(), emptyList(), midnight + 7 * 24 * 60 * min, reading)
        assertEquals(7, r.totals.readingMinutes)
        assertEquals(7, r.days[1].second.readingMinutes)
    }

    @Test fun sumsSessionMinutes() {
        val sessions = listOf(
            ReelSessionRecord(midnight + 10 * min, midnight + 15 * min),
            ReelSessionRecord(midnight + 60 * min, midnight + 62 * min),
        )
        assertEquals(7, report(sessions = sessions).reelMinutes)
    }

    @Test fun sessionCrossingMidnightCountsOnlyItsPartInTheDay() {
        val s = listOf(ReelSessionRecord(midnight - 10 * min, midnight + 4 * min))
        assertEquals(4, report(sessions = s).reelMinutes)
        assertEquals(10, report(sessions = s, date = day.minusDays(1)).reelMinutes)
    }

    @Test fun sessionEndingAfterTheDayIsClipped() {
        val end = midnight + 24 * 60 * min
        val s = listOf(ReelSessionRecord(end - 3 * min, end + 50 * min))
        assertEquals(3, report(sessions = s).reelMinutes)
    }

    @Test fun openSessionCountsUpToNow() {
        val s = listOf(ReelSessionRecord(midnight + 100 * min, null))
        assertEquals(20, report(sessions = s, now = midnight + 120 * min).reelMinutes)
    }

    @Test fun zeroLengthSessionCountsNothing() {
        val s = listOf(ReelSessionRecord(midnight + 5 * min, midnight + 5 * min))
        assertEquals(0, report(sessions = s).reelMinutes)
    }

    @Test fun sessionOnAnotherDayIsIgnored() {
        val s = listOf(ReelSessionRecord(midnight - 2000 * min, midnight - 1990 * min))
        assertEquals(0, report(sessions = s).reelMinutes)
    }

    @Test fun nonUtcZoneUsesLocalMidnight() {
        val kolkata = ZoneId.of("Asia/Kolkata") // UTC+5:30
        val localMidnight = day.atStartOfDay(kolkata).toInstant().toEpochMilli()
        assertEquals(midnight - 330 * min, localMidnight)
        val events = listOf(
            StatEventRecord(StatKind.BLOCKED, localMidnight - 1), // previous local day
            StatEventRecord(StatKind.BLOCKED, localMidnight),
        )
        val s = listOf(ReelSessionRecord(localMidnight - 6 * min, localMidnight + 9 * min))
        assertEquals(DayStats(9, 1, 0, 0), report(events, s, zone = kolkata))
    }

    @Test fun weekRunsMondayToSunday() {
        // 2026-03-10 is a Tuesday
        val p = StatsReport.weekPeriod(day, utc)
        assertEquals(LocalDate.of(2026, 3, 9).atStartOfDay(utc).toInstant().toEpochMilli(), p.startMs)
        assertEquals(7 * 24 * 60 * min, p.endMs - p.startMs)
        val sunday = StatsReport.weekPeriod(LocalDate.of(2026, 3, 15), utc)
        assertEquals(p, sunday)
    }

    @Test fun weekBucketsHaveSevenDaysStartingMonday() {
        val monday = midnight - 24 * 60 * min
        val s = listOf(
            ReelSessionRecord(monday + 5 * min, monday + 8 * min),
            ReelSessionRecord(midnight + 10 * min, midnight + 20 * min),
        )
        val e = listOf(StatEventRecord(StatKind.BLOCKED, midnight + 1))
        val r = StatsReport.weekBuckets(day, utc, e, s, now = midnight + 7 * 24 * 60 * min)
        assertEquals(7, r.days.size)
        assertEquals(LocalDate.of(2026, 3, 9), r.days.first().first)
        assertEquals(LocalDate.of(2026, 3, 15), r.days.last().first)
        assertEquals(3, r.days[0].second.reelMinutes)
        assertEquals(10, r.days[1].second.reelMinutes)
        assertEquals(DayStats(13, 1, 0, 0), r.totals)
    }

    @Test fun sessionCrossingMidnightSplitsAcrossBuckets() {
        val s = listOf(ReelSessionRecord(midnight - 10 * min, midnight + 4 * min))
        val r = StatsReport.weekBuckets(day, utc, emptyList(), s, now = midnight + 24 * 60 * min)
        assertEquals(10, r.days[0].second.reelMinutes)
        assertEquals(4, r.days[1].second.reelMinutes)
        assertEquals(14, r.totals.reelMinutes)
    }

    @Test fun monthBucketsMatchMonthLength() {
        assertEquals(31, StatsReport.monthBuckets(day, utc, emptyList(), emptyList(), 0).days.size)
        assertEquals(28, StatsReport.monthBuckets(LocalDate.of(2026, 2, 14), utc, emptyList(), emptyList(), 0).days.size)
        assertEquals(29, StatsReport.monthBuckets(LocalDate.of(2028, 2, 1), utc, emptyList(), emptyList(), 0).days.size)
        val feb = StatsReport.monthPeriod(LocalDate.of(2026, 2, 14), utc)
        assertEquals(28 * 24 * 60 * min, feb.endMs - feb.startMs)
    }

    @Test fun monthBucketsPutSessionOnItsDay() {
        val s = listOf(ReelSessionRecord(midnight + 10 * min, midnight + 25 * min))
        val r = StatsReport.monthBuckets(day, utc, emptyList(), s, now = midnight + 30 * 24 * 60 * min)
        assertEquals(LocalDate.of(2026, 3, 1), r.days.first().first)
        assertEquals(15, r.days[9].second.reelMinutes)
        assertEquals(15, r.totals.reelMinutes)
    }

    @Test fun weekBucketsUseLocalDaysInNonUtcZone() {
        val kolkata = ZoneId.of("Asia/Kolkata")
        val localMidnight = day.atStartOfDay(kolkata).toInstant().toEpochMilli()
        val s = listOf(ReelSessionRecord(localMidnight - 6 * min, localMidnight + 9 * min))
        val r = StatsReport.weekBuckets(day, kolkata, emptyList(), s, now = localMidnight + 7 * 24 * 60 * min)
        assertEquals(6, r.days[0].second.reelMinutes)
        assertEquals(9, r.days[1].second.reelMinutes)
    }

    @Test fun dstDayIsTwentyThreeHoursLong() {
        val ny = ZoneId.of("America/New_York")
        val p = StatsReport.dayPeriod(LocalDate.of(2026, 3, 8), ny)
        assertEquals(23 * 60 * min, p.endMs - p.startMs)
    }
}
