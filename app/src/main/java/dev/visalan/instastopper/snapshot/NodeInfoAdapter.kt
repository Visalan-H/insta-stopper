package dev.visalan.instastopper.snapshot

import android.view.accessibility.AccessibilityNodeInfo

/** Converts a live AccessibilityNodeInfo tree into a pure ScreenSnapshot. */
object NodeInfoAdapter {
    private const val MAX_DEPTH = 60

    fun toSnapshot(root: AccessibilityNodeInfo): ScreenSnapshot =
        ScreenSnapshot(root.packageName?.toString(), convert(root, 0))

    @Suppress("DEPRECATION") // recycle() still matters on API 26 to 32
    private fun convert(node: AccessibilityNodeInfo, depth: Int): SnapshotNode {
        val children = if (depth >= MAX_DEPTH) {
            emptyList()
        } else {
            (0 until node.childCount).mapNotNull { i ->
                node.getChild(i)?.let { child ->
                    try {
                        convert(child, depth + 1)
                    } finally {
                        child.recycle()
                    }
                }
            }
        }
        return SnapshotNode(
            viewId = node.viewIdResourceName,
            className = node.className?.toString(),
            text = node.text?.toString(),
            contentDescription = node.contentDescription?.toString(),
            isSelected = node.isSelected,
            isVisibleToUser = node.isVisibleToUser,
            children = children,
        )
    }
}
