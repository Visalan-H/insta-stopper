package dev.visalan.instastopper.library

import android.content.Context
import android.content.Intent
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Adds picked PDFs to the library. Files that can't be opened are skipped with a toast. */
class BookImporter(private val context: Context, private val dao: LibraryDao) {
    suspend fun import(uris: List<Uri>) {
        for (uri in uris) {
            val name = withContext(Dispatchers.IO) { displayName(uri) }
            val title = cleanTitle(titleFromFileName(name))
            val pages = withContext(Dispatchers.IO) { pageCount(uri) }
            if (pages == null || pages <= 0) {
                Toast.makeText(context, "Couldn't open $title", Toast.LENGTH_SHORT).show()
                continue
            }
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
                Toast.makeText(context, "Couldn't open $title", Toast.LENGTH_SHORT).show()
                continue
            }
            dao.add(BookEntity(uri = uri.toString(), title = title, pageCount = pages, addedAt = System.currentTimeMillis()))
        }
    }

    /** Drops the grant for a removed book. The file itself stays on the phone. */
    fun release(uri: String) {
        try {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
        }
    }

    private fun displayName(uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }

    private fun pageCount(uri: Uri): Int? = try {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { fd ->
            PdfRenderer(fd).use { it.pageCount }
        }
    } catch (_: Exception) {
        null
    }
}
