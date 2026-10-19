package dev.visalan.instastopper.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import dev.visalan.instastopper.ui.theme.Editorial
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private const val HOME_LIST_SIZE = 3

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

/** Main screen part: the book to continue, a few others, and the way into the Library. */
@Composable
fun HomeReading(onOpenLibrary: () -> Unit) {
    val context = LocalContext.current
    val dao = remember { LibraryDatabase.get(context).dao() }
    // Both arrive together, so the book to continue never pops in after the list.
    val loaded by remember { dao.books().combine(dao.lastOpenedFlow()) { all, last -> all to last } }
        .collectAsState(initial = null)
    val addBooks = rememberAddBooks()
    val (all, hero) = loaded ?: return
    val open = { book: BookEntity -> context.startActivity(ReaderActivity.intent(context, book.uri)) }

    Column(verticalArrangement = Arrangement.spacedBy(40.dp)) {
        if (hero != null) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionLabel("Continue reading")
                Text(
                    hero.title,
                    Modifier.clickable { open(hero) },
                    style = Editorial.Heading,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Progress(hero)
                TextLink("Continue  →") { open(hero) }
            }
        } else if (all.isEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Add a book to start reading.", style = Editorial.Heading)
                Text(
                    "Pick PDFs you already have. Each one remembers its page.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextLink("+  Add a PDF", addBooks)
            }
        }

        if (all.isNotEmpty()) {
            val others = all.filter { it.uri != hero?.uri }
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("Library", Modifier.weight(1f))
                    TextButton(onClick = onOpenLibrary) {
                        Text("See all  →", style = Editorial.Link, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                others.take(HOME_LIST_SIZE).forEach { book ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 0.5.dp)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { open(book) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(book.title, Modifier.weight(1f), style = Editorial.Title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${progressPercent(book.lastPage, book.lastPageOffset, book.pageCount)}%",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 0.5.dp)
                TextLink("+  Add book", addBooks)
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
    val loaded by remember { dao.books() }.collectAsState(initial = null)
    val addBooks = rememberAddBooks()
    // Nothing until the first read, so an empty list never flashes "No books yet".
    val books = loaded ?: return
    var renaming by remember { mutableStateOf<BookEntity?>(null) }
    var removing by remember { mutableStateOf<BookEntity?>(null) }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Library", Modifier.weight(1f), style = Editorial.Heading)
            TextButton(onClick = onBack) { Text("Back", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Column {
            if (books.isEmpty()) {
                Text("No books yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            books.forEach { book ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 0.5.dp)
                BookRow(
                    book,
                    onOpen = { context.startActivity(ReaderActivity.intent(context, book.uri)) },
                    onRename = { renaming = book },
                    onRemove = { removing = book },
                )
            }
            if (books.isNotEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 0.5.dp)
            TextLink("+  Add book", addBooks)
        }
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
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier, style = Editorial.Label, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A quiet action: text with no fill, 48 dp tall for the thumb. */
@Composable
private fun TextLink(text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = Editorial.Link)
    }
}

@Composable
private fun Progress(book: BookEntity) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "${pageLabel(book.lastPage, book.pageCount)}  ·  ${progressPercent(book.lastPage, book.lastPageOffset, book.pageCount)}%",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Bar(progressFraction(book.lastPage, book.lastPageOffset, book.pageCount), 2.dp)
    }
}

@Composable
private fun Bar(fraction: Float, height: Dp, modifier: Modifier = Modifier.fillMaxWidth()) {
    LinearProgressIndicator(
        progress = { fraction },
        modifier = modifier.height(height),
        color = MaterialTheme.colorScheme.onSurface,
        trackColor = MaterialTheme.colorScheme.outline,
        strokeCap = StrokeCap.Butt,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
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
private fun BookRow(book: BookEntity, onOpen: () -> Unit, onRename: () -> Unit, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.Top) {
        Column(
            Modifier.weight(1f).clickable(onClick = onOpen),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(book.title, style = Editorial.Title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Progress(book)
        }
        // Small and level with the title, so the icons sit beside the book rather than on top of it.
        IconButton(onClick = onRename, Modifier.padding(start = 8.dp).size(40.dp)) {
            Icon(
                Icons.Outlined.Edit,
                contentDescription = "Rename ${book.title}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(onClick = onRemove, Modifier.size(40.dp)) {
            Icon(
                Icons.Outlined.Delete,
                contentDescription = "Remove ${book.title}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
