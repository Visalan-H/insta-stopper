package dev.visalan.instastopper

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.visalan.instastopper.library.HomeReading
import dev.visalan.instastopper.library.LibraryScreen
import dev.visalan.instastopper.setup.SetupScreen
import dev.visalan.instastopper.setup.isAccessibilityEnabled
import dev.visalan.instastopper.stats.StatsScreen
import dev.visalan.instastopper.ui.ProtectionPanel
import dev.visalan.instastopper.ui.theme.Editorial
import dev.visalan.instastopper.ui.theme.InstaStopperTheme

private enum class Page { Home, Library, Stats, Setup }

class MainActivity : ComponentActivity() {
    private var resumeCount by mutableIntStateOf(0)
    private var page by mutableStateOf(Page.Home)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A recreate keeps the page the user was on. Only a fresh start follows the launch request.
        val saved = savedInstanceState?.getString(KEY_PAGE)
        if (saved != null) page = Page.valueOf(saved) else openLibraryIfAsked(intent)
        setContent {
            InstaStopperTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    BackHandler(enabled = page != Page.Home) { page = Page.Home }
                    Column(Modifier.systemBarsPadding()) {
                        when (page) {
                            Page.Home -> MainScreen(
                                resumeCount,
                                onOpenLibrary = { page = Page.Library },
                                onOpenStats = { page = Page.Stats },
                                onOpenSetup = { page = Page.Setup },
                            )
                            Page.Library -> LibraryScreen { page = Page.Home }
                            Page.Stats -> StatsScreen(resumeCount) { page = Page.Home }
                            Page.Setup -> SetupScreen(resumeCount) { page = Page.Home }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openLibraryIfAsked(intent)
    }

    /** Read book on the overlay lands on the Library, whatever page was open before. */
    private fun openLibraryIfAsked(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_LIBRARY, false) == true) page = Page.Library
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_PAGE, page.name)
    }

    override fun onResume() {
        super.onResume()
        resumeCount++
    }

    companion object {
        const val EXTRA_OPEN_LIBRARY = "open_library"
        private const val KEY_PAGE = "page"
    }
}

@Composable
private fun MainScreen(
    refreshKey: Int,
    onOpenLibrary: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenSetup: () -> Unit,
) {
    val context = LocalContext.current
    val enabled = remember(refreshKey) { isAccessibilityEnabled(context) }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(40.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Read Instead", Modifier.weight(1f), style = Editorial.Brand)
            TextButton(onClick = onOpenStats) { Text("Stats", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            TextButton(onClick = onOpenSetup) { Text("Setup", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (!enabled) {
            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(
                    Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 8.dp),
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
        HomeReading(onOpenLibrary)
        ProtectionPanel()
    }
}
