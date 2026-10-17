package dev.visalan.instastopper.detector

import dev.visalan.instastopper.snapshot.ScreenSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class ReelDetectorTest {
    private fun isReel(fixture: String): Boolean {
        val text = javaClass.getResource("/fixtures/$fixture.json")!!.readText()
        return ReelDetector.isReel(ScreenSnapshot.fromJson(text))
    }

    @Test fun reelsTabIsReel() = assertEquals(true, isReel("reels-tab"))
    @Test fun exploreReelIsReel() = assertEquals(true, isReel("explore-reel"))
    @Test fun dmReelIsReel() = assertEquals(true, isReel("dm-reel"))

    @Test fun chatThreadIsNotReel() = assertEquals(false, isReel("chat-thread"))
    @Test fun inboxIsNotReel() = assertEquals(false, isReel("inbox"))
    @Test fun homeFeedIsNotReel() = assertEquals(false, isReel("home-feed"))
    @Test fun profileIsNotReel() = assertEquals(false, isReel("profile"))
    @Test fun storyIsNotReel() = assertEquals(false, isReel("story"))

    @Test fun emptySnapshotIsNotReel() = assertEquals(false, isReel("empty"))
    @Test fun otherAppIsNotReel() = assertEquals(false, isReel("other-app-reel"))
}
