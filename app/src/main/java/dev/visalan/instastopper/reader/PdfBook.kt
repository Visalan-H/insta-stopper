package dev.visalan.instastopper.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * An open PDF. PdfRenderer is not thread safe and shows one page at a time,
 * so every call runs on [dispatcher], which must be a single thread.
 */
class PdfBook private constructor(
    private val descriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    private val dispatcher: CoroutineDispatcher,
    /** Page sizes in PDF points, read once at open. */
    val pageSizes: List<Pair<Int, Int>>,
) {
    private var closed = false
    private val cache = object : LruCache<Int, Bitmap>(ReaderMath.cacheBudgetBytes(Runtime.getRuntime().maxMemory())) {
        override fun sizeOf(key: Int, value: Bitmap) = value.byteCount
    }

    val pageCount: Int get() = pageSizes.size

    fun cached(page: Int): Bitmap? = synchronized(cache) { cache.get(page) }

    /** The width [page] really renders at for [widthPx]. Narrower only for a huge page. */
    fun fitWidth(page: Int, widthPx: Int): Int {
        val (w, h) = pageSizes[page]
        return ReaderMath.fitWidth(w, h, widthPx)
    }

    /** Renders [page] about [requestedPx] wide on a white fill. Returns null if the book was closed. */
    suspend fun render(page: Int, requestedPx: Int): Bitmap? {
        val widthPx = fitWidth(page, requestedPx)
        cached(page)?.let { if (it.width == widthPx) return it }
        return withContext(dispatcher) {
            if (closed) return@withContext null
            try {
                val (w, h) = pageSizes[page]
                val bitmap = Bitmap.createBitmap(widthPx, ReaderMath.pageHeightPx(w, h, widthPx), Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                renderer.openPage(page).use { it.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
                synchronized(cache) { cache.put(page, bitmap) }
                bitmap
            } catch (e: Exception) {
                null
            }
        }
    }

    /** Queues the close on the render thread, after any render already running. */
    fun close(executor: java.util.concurrent.Executor) {
        executor.execute {
            closed = true
            runCatching { renderer.close() }
            runCatching { descriptor.close() }
        }
        synchronized(cache) { cache.evictAll() }
    }

    companion object {
        /** Opens [uri] on [dispatcher]. Throws if the file is gone, unreadable or not a PDF. */
        suspend fun open(context: Context, uri: Uri, dispatcher: CoroutineDispatcher): PdfBook =
            withContext(dispatcher) {
                val fd = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw java.io.FileNotFoundException(uri.toString())
                try {
                    val renderer = PdfRenderer(fd)
                    val sizes = List(renderer.pageCount) { i ->
                        renderer.openPage(i).use { it.width to it.height }
                    }
                    PdfBook(fd, renderer, dispatcher, sizes)
                } catch (e: Exception) {
                    runCatching { fd.close() }
                    throw e
                }
            }
    }
}
