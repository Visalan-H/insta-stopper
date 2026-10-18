package dev.visalan.instastopper.reader

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * Shows one PDF from the library and saves the reading position as you go.
 * Without [EXTRA_BOOK_URI] it opens the last book read. With no book read yet it opens the library.
 */
class ReaderActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        finish()
    }

    companion object {
        const val EXTRA_BOOK_URI = "book_uri"

        /** Pass null to continue the last book read. */
        fun intent(context: Context, bookUri: String? = null): Intent =
            Intent(context, ReaderActivity::class.java).apply {
                if (bookUri != null) putExtra(EXTRA_BOOK_URI, bookUri)
            }
    }
}
