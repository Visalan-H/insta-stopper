package dev.visalan.instastopper.ui

import android.content.Context
import android.text.InputFilter
import android.text.InputType
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.widget.EditText
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.ui.text.font.FontWeight
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import dev.visalan.instastopper.ui.theme.PaletteInt
import dev.visalan.instastopper.ui.theme.primaryButtonColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.visalan.instastopper.engine.OffFlow
import dev.visalan.instastopper.engine.Protection
import dev.visalan.instastopper.engine.ProtectionSwitch
import dev.visalan.instastopper.persistence.GuardStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Protection status plus the off-switch flow. Leaving the screen cancels the flow. */
@Composable
fun ProtectionPanel() {
    val context = LocalContext.current
    val store = remember { GuardStore(context) }
    val stored by store.protection.collectAsState(initial = null)
    val loaded = stored ?: return
    ProtectionPanelContent(store, loaded)
}

@Composable
private fun ProtectionPanelContent(store: GuardStore, loaded: Protection) {
    val scope = rememberCoroutineScope()
    val clock = remember { { System.currentTimeMillis() } }
    val sw = remember(loaded) { ProtectionSwitch(clock, initial = loaded) }
    var flow by remember(sw) { mutableStateOf<OffFlow>(OffFlow.Idle) }
    var now by remember(sw) { mutableLongStateOf(clock()) }
    var wrong by remember(sw) { mutableStateOf(false) }

    fun refresh() {
        flow = sw.flow
        now = clock()
    }

    LaunchedEffect(sw) {
        while (true) {
            sw.tick()
            refresh()
            delay(250)
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, sw) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                sw.cancel()
                refresh()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    BackHandler(enabled = flow != OffFlow.Idle) {
        sw.cancel()
        wrong = false
        refresh()
    }

    fun persist() {
        val mode = sw.protection
        scope.launch { store.saveProtection(mode) }
    }

    val protection = sw.protection
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (flow == OffFlow.Idle) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(statusText(protection, now), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (protection == Protection.Active) {
                    TextButton(onClick = { sw.start(); refresh() }) { Text("Turn off") }
                } else {
                    TextButton(onClick = { sw.turnOn(); persist(); refresh() }) { Text("Turn on") }
                }
            }
        } else {
            Text(statusText(protection, now), style = MaterialTheme.typography.titleMedium)
        }
        when (val f = flow) {
            OffFlow.Idle -> Unit
            is OffFlow.Countdown -> {
                val left = ((f.endsAt - now + 999) / 1000).coerceAtLeast(0)
                Text("Wait $left seconds. Think about it.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedAction("Cancel") { sw.cancel(); refresh() }
            }
            is OffFlow.PhraseEntry -> {
                Text("Type this exactly:", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(f.phrase, style = MaterialTheme.typography.titleMedium)
                PasteBlockedField(onSubmit = { typed ->
                    wrong = !sw.submitPhrase(typed)
                    refresh()
                })
                if (wrong) Text("Not quite. Try again.", fontWeight = FontWeight.Bold)
            }
            OffFlow.Choice -> {
                PrimaryAction("Pause for 1 hour") { sw.choosePause(); persist(); refresh() }
                OutlinedAction("Off until I turn it on") { sw.chooseOff(); persist(); refresh() }
            }
        }
    }
}

private fun statusText(protection: Protection, now: Long): String = when (protection) {
    Protection.Active -> "Blocking Reels"
    Protection.Off -> "Protection is off"
    is Protection.Paused -> {
        val minutes = ((protection.until - now + 59_999) / 60_000).coerceAtLeast(1)
        "Paused, $minutes min left"
    }
}

@Composable
private fun PasteBlockedField(onSubmit: (String) -> Unit) {
    var field by remember { mutableStateOf<EditText?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx -> buildField(ctx).also { field = it } },
        )
        PrimaryAction("Submit") { onSubmit(field?.text?.toString().orEmpty()) }
    }
}

private fun buildField(context: Context) = EditText(context).apply {
    inputType = InputType.TYPE_CLASS_TEXT or
        InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
        InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
    setTextColor(PaletteInt.TEXT_PRIMARY)
    setHintTextColor(PaletteInt.TEXT_SECONDARY)
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
    val pad = (14 * resources.displayMetrics.density).toInt()
    setPadding(pad, pad, pad, pad)
    background = GradientDrawable().apply {
        setColor(PaletteInt.SURFACE)
        cornerRadius = 12 * resources.displayMetrics.density
        setStroke((1 * resources.displayMetrics.density).toInt(), PaletteInt.OUTLINE)
    }
    backgroundTintList = null
    highlightColor = PaletteInt.OUTLINE
    isLongClickable = false
    setTextIsSelectable(false)
    customSelectionActionModeCallback = NoActionMode
    customInsertionActionModeCallback = NoActionMode
    // Pasting and suggestion taps insert many characters in one change. Typing inserts one.
    filters = arrayOf(
        InputFilter { source, start, end, _, _, _ -> if (end - start > 1) "" else null },
    )
}

private object NoActionMode : ActionMode.Callback {
    override fun onCreateActionMode(mode: ActionMode?, menu: Menu?) = false
    override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?) = false
    override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?) = false
    override fun onDestroyActionMode(mode: ActionMode?) = Unit
}

@Composable
private fun PrimaryAction(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = MaterialTheme.shapes.medium,
        colors = primaryButtonColors(),
    ) { Text(label, style = MaterialTheme.typography.labelLarge) }
}

@Composable
private fun OutlinedAction(label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) { Text(label, style = MaterialTheme.typography.labelLarge) }
}
