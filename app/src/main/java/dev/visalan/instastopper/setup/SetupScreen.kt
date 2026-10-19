package dev.visalan.instastopper.setup

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.visalan.instastopper.ui.theme.Editorial

private class Step(
    val title: String,
    val body: String,
    val button: String,
    val state: StepState,
    val open: (Context) -> Unit,
)

/** [refreshKey] changes on every resume so statuses recompute. */
@Composable
fun SetupScreen(refreshKey: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val steps = remember(refreshKey) {
        listOf(
            Step(
                "1. Accessibility service",
                "Open Accessibility, pick Read Instead, and turn it on.",
                "Open Accessibility settings",
                toStepState(isAccessibilityEnabled(context)),
                ::openAccessibilitySettings,
            ),
            Step(
                "2. Restricted settings",
                "Android 13 and later blocks accessibility for sideloaded apps. " +
                    "Open App info, tap the ⋮ menu at the top right, then tap " +
                    "\"Allow restricted settings\". If the menu item is missing, " +
                    "try to enable the service once, then come back here.",
                "Open App info",
                StepState.CheckManually,
                ::openAppInfo,
            ),
            Step(
                "3. Autostart (Xiaomi)",
                "Find Read Instead in the Autostart list and switch it on. " +
                    "If the list does not open, go to App info, then Autostart.",
                "Open Autostart",
                StepState.CheckManually,
                ::openAutostart,
            ),
            Step(
                "4. Pop-up windows (Xiaomi)",
                "Lets Read book open your book from Instagram. Switch on " +
                    "\"Display pop-up windows while running in the background\".",
                "Open permissions",
                StepState.CheckManually,
                ::openBackgroundPopups,
            ),
            Step(
                "5. Battery",
                "Allow the app to ignore battery optimization. On Xiaomi, also open " +
                    "App info, then Battery saver, and choose \"No restrictions\".",
                "Open battery settings",
                toStepState(isBatteryUnrestricted(context)),
                ::openBatterySettings,
            ),
        )
    }

    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Setup", Modifier.weight(1f), style = Editorial.Heading)
            TextButton(onClick = onBack) { Text("Back", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        for (step in steps) {
            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(step.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        val done = step.state == StepState.Done
                        Text(
                            when (step.state) {
                                StepState.Done -> "Done"
                                StepState.NotDone -> "To do"
                                StepState.CheckManually -> "Check"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (done) FontWeight.Normal else FontWeight.Bold,
                            color = if (done) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                    Text(
                        step.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { step.open(context) },
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) { Text(step.button) }
                }
            }
        }
    }
}
