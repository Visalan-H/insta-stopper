package dev.visalan.instastopper.library

/** Book title from a file name: drops a trailing ".pdf" in any case. */
fun titleFromFileName(name: String?): String {
    val trimmed = name?.trim().orEmpty()
    val title = if (trimmed.endsWith(".pdf", ignoreCase = true)) trimmed.dropLast(4).trim() else trimmed
    return title.ifEmpty { "Untitled" }
}

/** Whole-number reading progress, 0 to 100, from a zero-based page and a 0..1 offset into it. */
fun progressPercent(page: Int, offset: Float, pageCount: Int): Int {
    if (pageCount <= 0) return 0
    val done = page.coerceIn(0, pageCount - 1) + offset.coerceIn(0f, 1f).toDouble()
    return (done / pageCount * 100).toInt().coerceIn(0, 100)
}

/** Progress as a 0..1 fraction for a bar. */
fun progressFraction(page: Int, offset: Float, pageCount: Int): Float =
    progressPercent(page, offset, pageCount) / 100f

/** "Page X of Y", one-based. */
fun pageLabel(page: Int, pageCount: Int): String =
    "Page ${(page + 1).coerceIn(1, maxOf(pageCount, 1))} of $pageCount"
