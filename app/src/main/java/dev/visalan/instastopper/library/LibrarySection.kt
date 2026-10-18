package dev.visalan.instastopper.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.visalan.instastopper.ui.theme.primaryButtonColors
import dev.visalan.instastopper.reader.ReaderActivity
import kotlinx.coroutines.launch

/** Continue-reading card, book list and the add button. */
@Composable
fun LibrarySection() {
    val context = LocalContext.current
    val dao = remember { LibraryDatabase.get(context).dao() }
    val importer = remember { BookImporter(context, dao) }
    val scope = rememberCoroutineScope()
    val books by remember { dao.books() }.collectAsState(initial = emptyList())
    val last by remember { dao.lastOpenedFlow() }.collectAsState(initial = null)
    var pendingRemoval by remember { mutableStateOf<BookEntity?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch { importer.import(uris) }
    }
    val open = { book: BookEntity -> context.startActivity(ReaderActivity.intent(context, book.uri)) }

    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        val hero = last
        if (hero != null) {
            ContinueCard(hero) { open(hero) }
        } else if (books.isEmpty()) {
            EmptyState { picker.launch(arrayOf("application/pdf")) }
        }
        if (books.isNotEmpty()) {
            Column {
                Text(
                    "Your books",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                books.forEach { book -> BookRow(book, onOpen = { open(book) }, onLongPress = { pendingRemoval = book }) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
            OutlinedButton(
                onClick = { picker.launch(arrayOf("application/pdf")) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) { Text("Add book", style = MaterialTheme.typography.labelLarge) }
        }
    }

    pendingRemoval?.let { book ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text("Remove from library?") },
            text = { Text("${book.title} stays on your phone.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingRemoval = null
                    scope.launch {
                        dao.remove(book.uri)
                        importer.release(book.uri)
                    }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { pendingRemoval = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun EmptyState(onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Add a PDF to start reading.", style = MaterialTheme.typography.titleLarge)
        Text(
            "Pick the books you already have. Each one remembers its page.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onAdd,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = MaterialTheme.shapes.medium,
            colors = primaryButtonColors(),
        ) { Text("Add a PDF", style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
private fun ContinueCard(book: BookEntity, onClick: () -> Unit) {
    Card(
        onClick,
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Continue reading", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(book.title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(pageLabel(book.lastPage, book.pageCount), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Bar(progressFraction(book.lastPage, book.lastPageOffset, book.pageCount), 8.dp)
            Button(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = MaterialTheme.shapes.medium,
                colors = primaryButtonColors(),
            ) { Text("Continue", style = MaterialTheme.typography.labelLarge) }
        }
    }
}

@Composable
private fun Bar(fraction: Float, height: Dp) {
    LinearProgressIndicator(
        progress = { fraction },
        modifier = Modifier.fillMaxWidth().height(height),
        color = MaterialTheme.colorScheme.onSurface,
        trackColor = MaterialTheme.colorScheme.outline,
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookRow(book: BookEntity, onOpen: () -> Unit, onLongPress: () -> Unit) {
    Column(Modifier.fillMaxWidth().combinedClickable(onClick = onOpen, onLongClick = onLongPress)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Column(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(book.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${progressPercent(book.lastPage, book.lastPageOffset, book.pageCount)}%",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Bar(progressFraction(book.lastPage, book.lastPageOffset, book.pageCount), 3.dp)
        }
    }
}
