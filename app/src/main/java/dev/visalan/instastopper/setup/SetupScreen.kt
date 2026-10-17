package dev.visalan.instastopper.setup

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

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
                "1. Enable the Accessibility Service",
                "Open Accessibility, pick Insta Stopper, and turn it on.",
                "Open Accessibility settings",
                toStepState(isAccessibilityEnabled(context)),
                ::openAccessibilitySettings,
            ),
            Step(
                "2. Allow restricted settings",
                "Android 13 and later blocks accessibility for sideloaded apps. " +
                    "Open App info, tap the ⋮ menu at the top right, then tap " +
                    "\"Allow restricted settings\". If the menu item is missing, " +
                    "try to enable the service once, then come back here.",
                "Open App info",
                StepState.CheckManually,
                ::openAppInfo,
            ),
            Step(
                "3. Turn on Autostart (Xiaomi)",
                "Find Insta Stopper in the Autostart list and switch it on. " +
                    "If the list does not open, go to App info, then Autostart.",
                "Open Autostart",
                StepState.CheckManually,
                ::openAutostart,
            ),
            Step(
                "4. Set battery to No restrictions",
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Setup", style = MaterialTheme.typography.headlineMedium)
        for (step in steps) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(step.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        when (step.state) {
                            StepState.Done -> "Done"
                            StepState.NotDone -> "Not done"
                            StepState.CheckManually -> "Check manually"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = when (step.state) {
                            StepState.Done -> MaterialTheme.colorScheme.primary
                            StepState.NotDone -> MaterialTheme.colorScheme.error
                            StepState.CheckManually -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(step.body, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { step.open(context) }) { Text(step.button) }
                }
            }
        }
        OutlinedButton(onClick = onBack) { Text("Back") }
    }
}
