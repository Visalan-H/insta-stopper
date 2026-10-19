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

private val SITE = Regex("""(?i)\b(?:www\.)?[a-z0-9-]+\.(?:com|org|net|io|in|to|me)\b""")
private val EMPTY_BRACKETS = Regex("""[(\[{]\s*[)\]}]""")
private val SPACES = Regex("""\s+""")
private val BY_AUTHOR = Regex("""(?i)^(.+?)\s+by\s+\S+(?:\s+\S+){0,3}$""")
private val SMALL_WORDS = setOf(
    "a", "an", "and", "as", "at", "but", "by", "for", "from", "in", "into", "of", "on", "or", "the", "to", "vs", "with",
)

/**
 * Tidies a download-style name into a readable title: underscores become spaces, site tags such as
 * "OceanofPDF.com" go, a trailing "by Author" goes when the title before it has three or more words,
 * and an all-lowercase result gets title case.
 */
fun cleanTitle(raw: String): String {
    var t = raw.replace('_', ' ').replace('+', ' ')
    t = SITE.replace(t, " ")
    t = EMPTY_BRACKETS.replace(t, " ")
    t = SPACES.replace(t, " ").trim().trim('-', '.', ',', ' ', '\u2013')
    BY_AUTHOR.find(t)?.let { m ->
        val head = m.groupValues[1].trim().trimEnd('-', ',', ' ')
        if (head.split(' ').size >= 3) t = head
    }
    if (t.none { it.isUpperCase() }) {
        t = t.split(' ').mapIndexed { i, w ->
            if (i > 0 && w in SMALL_WORDS) w else w.replaceFirstChar { it.uppercase() }
        }.joinToString(" ")
    }
    return t.ifEmpty { raw.trim().ifEmpty { "Untitled" } }
}
