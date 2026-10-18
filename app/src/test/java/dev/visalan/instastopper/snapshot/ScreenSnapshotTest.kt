package dev.visalan.instastopper.snapshot

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenSnapshotTest {
    @Test
    fun roundTripsThroughJson() {
        val snapshot = ScreenSnapshot(
            packageName = "com.instagram.android",
            root = SnapshotNode(
                viewId = "com.instagram.android:id/root",
                className = "android.widget.FrameLayout",
                children = listOf(
                    SnapshotNode(
                        viewId = "com.instagram.android:id/clips_tab",
                        className = "android.widget.FrameLayout",
                        contentDescription = "Reels",
                        isSelected = true,
                    ),
                    SnapshotNode(className = "android.widget.TextView", text = "Hello"),
                ),
            ),
        )
        assertEquals(snapshot, ScreenSnapshot.fromJson(snapshot.toJson()))
    }
}
