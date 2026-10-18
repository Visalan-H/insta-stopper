package dev.visalan.instastopper

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import dev.visalan.instastopper.stats.StatsDatabase
import dev.visalan.instastopper.stats.StatsMode
import dev.visalan.instastopper.stats.periodStatsFlow
import java.time.LocalDate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.visalan.instastopper.library.LibrarySection
import dev.visalan.instastopper.setup.SetupScreen
import dev.visalan.instastopper.setup.isAccessibilityEnabled
import dev.visalan.instastopper.stats.StatsScreen
import dev.visalan.instastopper.ui.ProtectionPanel
import dev.visalan.instastopper.ui.theme.InstaStopperTheme

class MainActivity : ComponentActivity() {
    private var resumeCount by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            InstaStopperTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    var showSetup by remember { mutableStateOf(false) }
                    var showStats by remember { mutableStateOf(false) }
                    BackHandler(enabled = showSetup) { showSetup = false }
                    BackHandler(enabled = showStats) { showStats = false }
                    Column(Modifier.systemBarsPadding()) {
                        if (showStats) {
                            StatsScreen(resumeCount) { showStats = false }
                        } else if (showSetup) {
                            SetupScreen(resumeCount) { showSetup = false }
                        } else {
                            MainScreen(resumeCount, onOpenStats = { showStats = true }) { showSetup = true }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeCount++
    }
}

@Composable
private fun MainScreen(refreshKey: Int, onOpenStats: () -> Unit, onOpenSetup: () -> Unit) {
    val context = LocalContext.current
    val enabled = remember(refreshKey) { isAccessibilityEnabled(context) }
    val todayFlow = remember(refreshKey) {
        periodStatsFlow(StatsDatabase.get(context).dao(), StatsMode.DAY, LocalDate.now())
    }
    val today by todayFlow.collectAsState(initial = null)
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        LibrarySection()
        ProtectionPanel()
        today?.let {
            Text(
                "Reels today: ${it.totals.reelMinutes} min",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!enabled) {
            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(
                    Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Accessibility is off. Reels are not being watched.",
                        Modifier.weight(1f),
                        fontWeight = FontWeight.Medium,
                    )
                    TextButton(onClick = onOpenSetup) { Text("Fix") }
                }
            }
        }
        Column {
            LinkRow("Stats", onOpenStats)
            LinkRow("Setup", onOpenSetup)
        }
    }
}

@Composable
private fun LinkRow(label: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label)
            Text(">", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
