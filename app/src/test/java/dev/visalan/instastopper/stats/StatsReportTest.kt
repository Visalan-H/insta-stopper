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
    ) = StatsReport.forDay(date, zone, events, sessions, now)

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

    @Test fun dstDayIsTwentyThreeHoursLong() {
        val ny = ZoneId.of("America/New_York")
        val p = StatsReport.dayPeriod(LocalDate.of(2026, 3, 8), ny)
        assertEquals(23 * 60 * min, p.endMs - p.startMs)
    }
}
