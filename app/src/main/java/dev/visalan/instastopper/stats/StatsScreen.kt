package dev.visalan.instastopper.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.ZoneId

/** Today's stats as a live Flow. Re-emits whenever a record changes. */
fun todayStatsFlow(dao: StatsDao, zone: ZoneId = ZoneId.systemDefault()): Flow<DayStats> {
    val today = LocalDate.now(zone)
    val period = StatsReport.dayPeriod(today, zone)
    return combine(
        dao.eventsBetween(period.startMs, period.endMs),
        dao.sessionsOverlapping(period.startMs, period.endMs),
    ) { events, sessions ->
        StatsReport.forPeriod(
            period,
            events.map { StatEventRecord(StatKind.valueOf(it.kind), it.at) },
            sessions.map { ReelSessionRecord(it.startAt, it.endAt) },
            now = System.currentTimeMillis(),
        )
    }
}

@Composable
fun StatsScreen(refreshKey: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val flow = remember(refreshKey) { todayStatsFlow(StatsDatabase.get(context).dao()) }
    val stats by flow.collectAsState(initial = DayStats(0, 0, 0, 0))
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Stats", style = MaterialTheme.typography.headlineMedium)
        Text("Today", style = MaterialTheme.typography.titleMedium)
        Text("${stats.reelMinutes} min", style = MaterialTheme.typography.displayLarge)
        Text("in Reels")
        Counter("Blocked", stats.blocked)
        Counter("Left", stats.left)
        Counter("Typed past", stats.typedPast)
        Button(onClick = onBack) { Text("Back") }
    }
}

@Composable
private fun Counter(label: String, value: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Text(value.toString(), style = MaterialTheme.typography.titleMedium)
    }
}
