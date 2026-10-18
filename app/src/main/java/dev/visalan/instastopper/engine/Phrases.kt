package dev.visalan.instastopper.engine

object Phrases {
    val all: List<String> = listOf(
        "I am choosing to waste my evening",
        "Nothing here will matter tomorrow",
        "I could be doing literally anything else",
        "My attention span is a free sample",
        "I would rather scroll than live",
        "Another reel will fix everything, surely",
        "I have nowhere better to be",
        "My future self is rolling their eyes",
        "Five more minutes, as I said before",
        "I know exactly how this ends",
        "Sleep can wait for strangers dancing",
        "I opened this on purpose, apparently",
        "The algorithm knows me too well",
        "I chose the thumb over the book",
        "Productivity is for other people today",
    )

    /** Lowercase, drop punctuation, trim, and collapse runs of whitespace, so only the words matter. */
    fun normalize(text: String): String =
        text.lowercase().replace(Regex("""[^\p{L}\p{N}\s]"""), "").trim().replace(Regex("""\s+"""), " ")

    fun matches(typed: String, phrase: String): Boolean = normalize(typed) == normalize(phrase)
}
