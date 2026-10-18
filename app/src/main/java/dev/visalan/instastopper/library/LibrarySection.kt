package dev.visalan.instastopper.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.visalan.instastopper.reader.ReaderActivity
import dev.visalan.instastopper.ui.theme.primaryButtonColors
import kotlinx.coroutines.launch

/** Opens the system picker for PDFs and adds whatever the user picks. */
@Composable
private fun rememberAddBooks(): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val importer = remember { BookImporter(context, LibraryDatabase.get(context).dao()) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch { importer.import(uris) }
    }
    return { picker.launch(arrayOf("application/pdf")) }
}

/** Main screen part: the book to continue, or a first-run prompt, and the way into the Library. */
@Composable
fun HomeReading(onOpenLibrary: () -> Unit) {
    val context = LocalContext.current
    val dao = remember { LibraryDatabase.get(context).dao() }
    val books by remember { dao.books() }.collectAsState(initial = null)
    val last by remember { dao.lastOpenedFlow() }.collectAsState(initial = null)
    val addBooks = rememberAddBooks()
    val all = books ?: return

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val hero = last
        when {
            hero != null -> ContinueCard(hero) { context.startActivity(ReaderActivity.intent(context, hero.uri)) }
            all.isEmpty() -> EmptyState(addBooks)
        }
        if (all.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onOpenLibrary),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Library", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (all.size == 1) "1 book" else "${all.size} books",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("  >", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Full Library page: every book with open, rename and remove, plus adding more. */
@Composable
fun LibraryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val dao = remember { LibraryDatabase.get(context).dao() }
    val importer = remember { BookImporter(context, dao) }
    val scope = rememberCoroutineScope()
    val books by remember { dao.books() }.collectAsState(initial = emptyList())
    val addBooks = rememberAddBooks()
    var renaming by remember { mutableStateOf<BookEntity?>(null) }
    var removing by remember { mutableStateOf<BookEntity?>(null) }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Library", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onBack) { Text("Back", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (books.isEmpty()) {
            Text("No books yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Column {
                books.forEach { book ->
                    BookRow(
                        book,
                        onOpen = { context.startActivity(ReaderActivity.intent(context, book.uri)) },
                        onRename = { renaming = book },
                        onRemove = { removing = book },
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }
        Button(
            onClick = addBooks,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = MaterialTheme.shapes.medium,
            colors = primaryButtonColors(),
        ) { Text("Add book", style = MaterialTheme.typography.labelLarge) }
    }

    renaming?.let { book ->
        RenameDialog(
            current = book.title,
            onDismiss = { renaming = null },
            onSave = { title ->
                renaming = null
                scope.launch { dao.rename(book.uri, title) }
            },
        )
    }
    removing?.let { book ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove from library?") },
            text = { Text("${book.title} stays on your phone.") },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    scope.launch {
                        dao.remove(book.uri)
                        importer.release(book.uri)
                    }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    val trimmed = text.trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    cursorColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(trimmed) }, enabled = trimmed.isNotEmpty()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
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
private fun Bar(fraction: Float, height: Dp, modifier: Modifier = Modifier.fillMaxWidth()) {
    LinearProgressIndicator(
        progress = { fraction },
        modifier = modifier.height(height),
        color = MaterialTheme.colorScheme.onSurface,
        trackColor = MaterialTheme.colorScheme.outline,
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

@Composable
private fun BookRow(book: BookEntity, onOpen: () -> Unit, onRename: () -> Unit, onRemove: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.weight(1f).clickable(onClick = onOpen).padding(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(book.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Bar(progressFraction(book.lastPage, book.lastPageOffset, book.pageCount), 3.dp, Modifier.weight(1f))
                    Text(
                        "${progressPercent(book.lastPage, book.lastPageOffset, book.pageCount)}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onRename) {
                Icon(Icons.Outlined.Edit, contentDescription = "Rename ${book.title}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Outlined.Delete, contentDescription = "Remove ${book.title}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
