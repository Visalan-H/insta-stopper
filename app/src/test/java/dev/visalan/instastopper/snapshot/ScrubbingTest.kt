package dev.visalan.instastopper.snapshot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScrubbingTest {
    private val snapshot = ScreenSnapshot(
        packageName = "com.instagram.android",
        root = SnapshotNode(
            viewId = "com.instagram.android:id/root",
            className = "android.widget.FrameLayout",
            text = "hi",
            children = listOf(
                SnapshotNode(
                    viewId = "com.instagram.android:id/message",
                    className = "android.widget.TextView",
                    text = "this is a very private message",
                    contentDescription = "Message from Asha: see you at 8",
                    isSelected = true,
                ),
                SnapshotNode(className = "android.view.View", text = null),
            ),
        ),
    )

    @Test
    fun replacesTextWithCappedPlaceholder() {
        val scrubbed = snapshot.scrubbed()
        assertEquals("xx", scrubbed.root.text)
        assertEquals("xxxxxxxxxx", scrubbed.root.children[0].text)
    }

    @Test
    fun scrubsContentDescriptionAndKeepsStructure() {
        val scrubbed = snapshot.scrubbed()
        assertNull(scrubbed.root.children[1].text)
        val child = scrubbed.root.children[0]
        assertEquals("com.instagram.android:id/message", child.viewId)
        assertEquals("android.widget.TextView", child.className)
        assertEquals("xxxxxxxxxx", child.contentDescription)
        assertEquals(true, child.isSelected)
        assertEquals("com.instagram.android", scrubbed.packageName)
    }
}
