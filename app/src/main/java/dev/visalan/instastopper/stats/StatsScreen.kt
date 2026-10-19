package dev.visalan.instastopper.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.visalan.instastopper.library.LibraryDao
import dev.visalan.instastopper.library.LibraryDatabase
import dev.visalan.instastopper.ui.theme.Editorial
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

enum class StatsMode { DAY, WEEK, MONTH }

private fun firstDayOf(mode: StatsMode, anchor: LocalDate): LocalDate = when (mode) {
    StatsMode.DAY -> anchor
    StatsMode.WEEK -> anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    StatsMode.MONTH -> anchor.withDayOfMonth(1)
}

private fun step(mode: StatsMode, anchor: LocalDate, by: Long): LocalDate = when (mode) {
    StatsMode.DAY -> anchor.plusDays(by)
    StatsMode.WEEK -> anchor.plusWeeks(by)
    StatsMode.MONTH -> anchor.plusMonths(by)
}

private fun dayCountOf(mode: StatsMode, anchor: LocalDate): Int = when (mode) {
    StatsMode.DAY -> 1
    StatsMode.WEEK -> 7
    StatsMode.MONTH -> anchor.lengthOfMonth()
}

/** Emits now and then every minute, so an open session keeps ticking up. */
private fun minuteTicker(): Flow<Long> = flow {
    while (true) {
        emit(System.currentTimeMillis())
        delay(60_000)
    }
}

/** Per-day stats for the period holding [anchor]. Re-emits when records change and every minute. */
fun periodStatsFlow(
    dao: StatsDao,
    mode: StatsMode,
    anchor: LocalDate,
    zone: ZoneId = ZoneId.systemDefault(),
    libraryDao: LibraryDao? = null,
): Flow<PeriodReport> {
    val first = firstDayOf(mode, anchor)
    val count = dayCountOf(mode, anchor)
    val fromMs = StatsReport.dayPeriod(first, zone).startMs
    val toMs = StatsReport.dayPeriod(first.plusDays(count.toLong() - 1), zone).endMs
    return combine(
        dao.eventsBetween(fromMs, toMs),
        dao.sessionsOverlapping(fromMs, toMs),
        libraryDao?.readingSessionsOverlapping(fromMs, toMs) ?: flowOf(emptyList()),
        minuteTicker(),
    ) { events, sessions, reading, now ->
        StatsReport.buckets(
            first, count, zone,
            events.map { StatEventRecord(StatKind.valueOf(it.kind), it.at) },
            // An open session ends at its last heartbeat, so a killed service cannot inflate minutes.
            sessions.map { ReelSessionRecord(it.startAt, it.endAt ?: it.lastSeenAt) },
            now,
            reading.map { ReelSessionRecord(it.startAt, it.endAt ?: it.lastSeenAt) },
        )
    }
}

@Composable
fun StatsScreen(refreshKey: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val zone = remember { ZoneId.systemDefault() }
    val today = LocalDate.now(zone)
    var mode by remember { mutableStateOf(StatsMode.DAY) }
    var anchor by remember { mutableStateOf(today) }
    val flow = remember(refreshKey, mode, anchor) {
        periodStatsFlow(
            StatsDatabase.get(context).dao(), mode, anchor, zone, LibraryDatabase.get(context).dao(),
        )
    }
    val report by flow.collectAsState(initial = null)
    val first = firstDayOf(mode, anchor)
    val last = first.plusDays(dayCountOf(mode, anchor).toLong() - 1)
    val isCurrent = !last.isBefore(today)

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Stats", Modifier.weight(1f), style = Editorial.Heading)
            TextButton(onClick = onBack) { Text("Back", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        TabRow(
            selectedTabIndex = mode.ordinal,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            indicator = { positions ->
                TabRowDefaults.SecondaryIndicator(
                    Modifier.tabIndicatorOffset(positions[mode.ordinal]),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outline) },
        ) {
            StatsMode.entries.forEach { m ->
                Tab(
                    selected = m == mode,
                    onClick = { mode = m; anchor = today },
                    selectedContentColor = MaterialTheme.colorScheme.onSurface,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    text = { Text(m.name.lowercase().replaceFirstChar { it.uppercase() }) },
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { anchor = step(mode, anchor, -1) }) { Text("<") }
            Text(periodTitle(mode, first, last, today), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { anchor = step(mode, anchor, 1) }, enabled = !isCurrent) { Text(">") }
        }
        val totals = report?.totals ?: DayStats(0, 0, 0, 0)
        Text("${totals.reelMinutes} min", style = MaterialTheme.typography.displayLarge)
        Text("in Reels", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Counter("Reading minutes", totals.readingMinutes.toInt())
        BarChart(report?.days.orEmpty(), mode)
        Counter("Blocked", totals.blocked)
        Counter("Left", totals.left)
        Counter("Typed past", totals.typedPast)
        Counter("Read instead", totals.readInstead)
    }
}

private val titleFormat = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

private fun periodTitle(mode: StatsMode, first: LocalDate, last: LocalDate, today: LocalDate): String = when (mode) {
    StatsMode.DAY -> if (first == today) "Today" else first.format(titleFormat)
    StatsMode.WEEK -> "${first.format(titleFormat)} - ${last.format(titleFormat)}"
    StatsMode.MONTH -> first.format(monthFormat)
}

@Composable
private fun BarChart(days: List<Pair<LocalDate, DayStats>>, mode: StatsMode) {
    if (days.isEmpty()) return
    val max = maxOf(1L, days.maxOf { it.second.reelMinutes })
    val barColor = MaterialTheme.colorScheme.onSurface
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val gap = if (mode == StatsMode.MONTH) 2.dp else 6.dp
    Column(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(12.dp))) {
            val gapPx = gap.toPx()
            drawRoundRect(trackColor, cornerRadius = CornerRadius(12.dp.toPx()))
            val barW = (size.width - gapPx * (days.size - 1)) / days.size
            days.forEachIndexed { i, (_, stats) ->
                val h = size.height * stats.reelMinutes / max
                drawRect(
                    color = barColor,
                    topLeft = Offset(i * (barW + gapPx), size.height - maxOf(h, 1f)),
                    size = Size(barW, maxOf(h, 1f)),
                )
            }
        }
        if (mode != StatsMode.DAY) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                days.forEach { (date, _) ->
                    val label = when (mode) {
                        StatsMode.WEEK -> date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
                        else -> if (date.dayOfMonth == 1 || date.dayOfMonth % 5 == 0) date.dayOfMonth.toString() else ""
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            softWrap = false,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Counter(label: String, value: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value.toString(), style = MaterialTheme.typography.titleMedium)
    }
}
