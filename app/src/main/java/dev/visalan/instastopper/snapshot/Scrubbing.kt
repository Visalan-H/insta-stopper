package dev.visalan.instastopper.snapshot

private const val MAX_SCRUBBED_LENGTH = 10

/**
 * Replaces all text and content descriptions with "x" runs so a dump never holds message content.
 * Content descriptions go too, because inbox rows put names and message previews there.
 */
fun ScreenSnapshot.scrubbed(): ScreenSnapshot = copy(root = root.scrubbed())

private fun SnapshotNode.scrubbed(): SnapshotNode = copy(
    text = text?.let(::placeholder),
    contentDescription = contentDescription?.let(::placeholder),
    children = children.map { it.scrubbed() },
)

private fun placeholder(value: String) = "x".repeat(minOf(value.length, MAX_SCRUBBED_LENGTH))
