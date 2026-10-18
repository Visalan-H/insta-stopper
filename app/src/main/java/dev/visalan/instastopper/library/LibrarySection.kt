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
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        last?.let { ContinueCard(it) { open(it) } }
        if (books.isEmpty()) {
            Text(
                "Add a PDF to start reading.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column {
                Text("Books", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                books.forEach { book -> BookRow(book, onOpen = { open(book) }, onLongPress = { pendingRemoval = book }) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }
        OutlinedButton(onClick = { picker.launch(arrayOf("application/pdf")) }, Modifier.fillMaxWidth()) {
            Text("Add book")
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
private fun ContinueCard(book: BookEntity, onClick: () -> Unit) {
    Card(
        onClick,
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Continue reading", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(book.title, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(pageLabel(book.lastPage, book.pageCount), style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(
                progress = { progressFraction(book.lastPage, book.lastPageOffset, book.pageCount) },
                Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.onSurface,
                trackColor = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookRow(book: BookEntity, onOpen: () -> Unit, onLongPress: () -> Unit) {
    Column(Modifier.fillMaxWidth().combinedClickable(onClick = onOpen, onLongClick = onLongPress)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(book.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${progressPercent(book.lastPage, book.lastPageOffset, book.pageCount)}%",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
