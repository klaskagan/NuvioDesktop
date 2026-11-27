package com.nuvio.app.navigation

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A sideways swipe over a horizontal row must scroll the row, never go Back. The page's history
 * gesture only stands aside for regions that opt out with `excludeFromHistoryGestures` (or
 * `nuvioDesktopDragScroll`, which includes it), and new rows kept forgetting to (Favorites' people
 * rows, Home row styles, Details strips). This scans the shared UI source: a file with a horizontal
 * scroller must opt out, or be listed below with the reason it doesn't need to.
 */
class HorizontalScrollHistoryGuardTest {
    private val scroller = Regex("""\bLazyRow\(|\bLazyHorizontalGrid\(|\.horizontalScroll\(""")
    private val optOut = Regex("""excludeFromHistoryGestures|nuvioDesktopDragScroll""")

    /** Paths under commonMain/kotlin/com/nuvio/app, with why no history gesture can reach them. */
    private val allowed = mapOf(
        "core/ui/Skeleton.kt" to "loading placeholders take no input",
        "features/home/components/HomeSkeletonLoading.kt" to "loading placeholders take no input",
        "features/player/FoldControls.kt" to "the player route turns history gestures off",
        "features/player/PlayerControlActions.kt" to "the player route turns history gestures off",
        "features/player/PlayerEpisodesPanel.kt" to "the player route turns history gestures off",
        "features/player/PlayerMovieRecommendationShelf.kt" to "the player route turns history gestures off",
        "features/player/SubtitleAppearanceControls.kt" to "the player route turns history gestures off",
        "features/profiles/ProfileSelectionScreen.kt" to "not reviewed yet: profile picker",
        "features/profiles/ProfileSwitcherTab.kt" to "not reviewed yet: profile switcher",
        "features/settings/PlaybackStreamDialogs.kt" to "not reviewed yet: settings dialog",
        "features/streams/StreamsSheetLayout.kt" to "not reviewed yet: phone sheet layout",
    )

    @Test
    fun everyHorizontalScrollerOptsOutOfHistoryGestures() {
        val root = listOf(File("src/commonMain/kotlin/com/nuvio/app"), File("composeApp/src/commonMain/kotlin/com/nuvio/app"))
            .first { it.isDirectory }
        val missing = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .map { it.relativeTo(root).invariantSeparatorsPath to it.readText() }
            .filter { (path, text) -> scroller.containsMatchIn(text) && !optOut.containsMatchIn(text) && path !in allowed }
            .map { it.first }
            .toList()
        assertTrue(
            missing.isEmpty(),
            "Horizontal scrollers without excludeFromHistoryGestures / nuvioDesktopDragScroll: $missing. " +
                "A sideways swipe over them goes Back instead of scrolling (see .agents/ui-consistency.md, Gesture ownership).",
        )
        val stale = allowed.keys.filter { !File(root, it).isFile }
        assertTrue(stale.isEmpty(), "Allowlisted files that no longer exist: $stale")
    }
}
