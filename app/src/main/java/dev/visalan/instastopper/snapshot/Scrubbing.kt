package dev.visalan.instastopper.snapshot

private const val MAX_SCRUBBED_LENGTH = 10

/** Replaces all text with "x" runs so a dump never holds message content. */
fun ScreenSnapshot.scrubbed(): ScreenSnapshot = copy(root = root.scrubbed())

private fun SnapshotNode.scrubbed(): SnapshotNode = copy(
    text = text?.let { "x".repeat(minOf(it.length, MAX_SCRUBBED_LENGTH)) },
    children = children.map { it.scrubbed() },
)
