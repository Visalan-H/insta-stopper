package dev.visalan.instastopper.detector

import dev.visalan.instastopper.snapshot.ScreenSnapshot
import dev.visalan.instastopper.snapshot.SnapshotNode

/**
 * Every Instagram-specific id and rule lives here. Update this object when
 * Instagram renames views.
 *
 * Researched ids (open-source projects, checked via GitHub code search):
 * - clips_viewer_view_pager: the pager inside the full-screen reel player.
 *   Used by curbox-app/curbox-android (app/src/main/java/neth/iecal/curbox/hardcoded/ReelAppConfig.kt),
 *   duartebarbosadev/Scrolless (core/domain/.../model/BlockableApp.kt) and
 *   MazterGD/Doomscrolling-Interruptor (docs/DETECTION.md). It also appears in a
 *   Reels tab dump in blackaquaindia/blackaqua.in (as/like_button_click.txt)
 *   and SharanSapkota/Unscroll (app/captures/instagram-reels.txt).
 * - clips_ufi_component: reel like/comment/share column. Used with the pager by curbox.
 * - clips_viewer_container, clips_video_container: reel player containers, seen in the
 *   Unscroll and blackaqua.in dumps. Not required, kept as extra signals.
 * - reply_bar_container_scroll_view, reply_bar_edittext: DM reply bar, seen under a
 *   DM reel (curbox, Scrolless). Not used for detection since a DM reel counts as a reel.
 * - reel_viewer_root: Scrolless uses it for stories. OmerBertug/OmerBertug.github.io
 *   (docs/SHORT_VIDEO_DETECTORS.md) lists it for reels. The sources conflict, so we ignore it.
 * - clips_tab: the Reels tab button in the bottom bar. Unverified, only used in fixtures.
 *
 * Sources:
 * https://github.com/curbox-app/curbox-android
 * https://github.com/duartebarbosadev/Scrolless
 * https://github.com/MazterGD/Doomscrolling-Interruptor
 * https://github.com/SharanSapkota/Unscroll
 * https://github.com/blackaquaindia/blackaqua.in
 * https://github.com/OmerBertug/OmerBertug.github.io
 */
object InstagramReelRules {
    const val PACKAGE_NAME = "com.instagram.android"

    /** The player is a reel when this id is present. */
    const val PLAYER_PAGER_ID = "$PACKAGE_NAME:id/clips_viewer_view_pager"
}

object ReelDetector {
    /**
     * The live screen path. [hasVisibleViewId] answers whether a node with that id is on screen,
     * so the service can ask Android directly instead of copying the whole tree.
     * A player hidden behind another screen does not count.
     */
    fun isReel(packageName: String?, hasVisibleViewId: (String) -> Boolean): Boolean {
        if (packageName != InstagramReelRules.PACKAGE_NAME) return false
        return hasVisibleViewId(InstagramReelRules.PLAYER_PAGER_ID)
    }

    fun isReel(snapshot: ScreenSnapshot): Boolean =
        isReel(snapshot.packageName) { id -> snapshot.root.hasVisible(id) }

    private fun SnapshotNode.hasVisible(id: String): Boolean =
        (viewId == id && isVisibleToUser) || children.any { it.hasVisible(id) }
}
