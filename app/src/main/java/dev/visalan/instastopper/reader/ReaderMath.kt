package dev.visalan.instastopper.reader

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Pure reader helpers. No Android types, so JVM tests cover them. */
object ReaderMath {
    /** Height of a page scaled to [widthPx], keeping its aspect ratio. */
    fun pageHeightPx(pageWidth: Int, pageHeight: Int, widthPx: Int): Int {
        if (pageWidth <= 0 || pageHeight <= 0 || widthPx <= 0) return max(1, widthPx)
        return max(1, (widthPx.toLong() * pageHeight / pageWidth.toDouble()).roundToInt())
    }

    /** How far down a page the viewport top is, from 0 to 1. */
    fun offsetFraction(offsetPx: Int, heightPx: Int): Float {
        if (heightPx <= 0) return 0f
        return (offsetPx.toFloat() / heightPx).coerceIn(0f, 1f)
    }

    /** Scroll offset in pixels inside a page for a saved fraction. */
    fun offsetPx(fraction: Float, heightPx: Int): Int {
        if (heightPx <= 0) return 0
        return (fraction.coerceIn(0f, 1f) * heightPx).toInt().coerceAtMost(heightPx - 1)
    }

    /** Keeps a saved page index inside the document. */
    fun clampPage(page: Int, pageCount: Int): Int =
        if (pageCount <= 0) 0 else min(max(page, 0), pageCount - 1)

    /** Slider position to a page index. Rounds to the nearest page and stays inside the book. */
    fun sliderToPage(value: Float, pageCount: Int): Int = clampPage(value.roundToInt(), pageCount)

    /** One-based label such as "12 / 300". */
    fun pageLabel(page: Int, pageCount: Int): String =
        "${clampPage(page, pageCount) + 1} / $pageCount"

    /** Pages render at twice the width once zoomed past 1.5x, so text stays sharp. Higher costs too much memory. */
    fun renderScale(zoom: Float): Int = if (zoom >= 1.5f) 2 else 1

    /** Render width for a page, capped so one zoomed bitmap stays near 16 MB. */
    fun renderWidth(widthPx: Int, zoom: Float, capPx: Int = 2048): Int =
        min(widthPx * renderScale(zoom), max(widthPx, capPx))

    /**
     * Narrows [widthPx] for an unusually tall or large page, so its bitmap stays under [maxPixels]
     * and no side passes [maxSidePx], the texture limit on many phones. Normal pages come back unchanged.
     */
    fun fitWidth(
        pageWidth: Int,
        pageHeight: Int,
        widthPx: Int,
        maxPixels: Long = 2048L * 3072,
        maxSidePx: Int = 4096,
    ): Int {
        if (pageWidth <= 0 || pageHeight <= 0 || widthPx <= 0) return max(1, widthPx)
        val height = pageHeightPx(pageWidth, pageHeight, widthPx).toDouble()
        val byArea = widthPx * sqrt(maxPixels / (widthPx * height))
        val bySide = widthPx * maxSidePx / height
        return max(1, minOf(widthPx.toDouble(), byArea, bySide, maxSidePx.toDouble()).toInt())
    }

    /** Bitmap cache gets about an eighth of the heap. */
    fun cacheBudgetBytes(maxMemory: Long): Int = (maxMemory / 8).coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
}

/** The screen stays on for three minutes after the last scroll or tap. */
object ScreenOnPolicy {
    const val IDLE_LIMIT_MS = 3 * 60 * 1000L

    fun remainingMs(nowMs: Long, lastInteractionMs: Long): Long =
        max(0L, IDLE_LIMIT_MS - (nowMs - lastInteractionMs))

    fun shouldKeepOn(nowMs: Long, lastInteractionMs: Long): Boolean =
        remainingMs(nowMs, lastInteractionMs) > 0L
}
