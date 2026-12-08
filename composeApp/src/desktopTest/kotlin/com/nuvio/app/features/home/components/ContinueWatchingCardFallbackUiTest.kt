package com.nuvio.app.features.home.components

import androidx.compose.foundation.layout.Row
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import kotlin.test.Test

/**
 * NUVIO-BUG-64: a Continue Watching card with no artwork (metadata not resolved, or none exists)
 * drew an empty dark still. It must show the title inside the still, as poster tiles do.
 */
@OptIn(ExperimentalTestApi::class)
class ContinueWatchingCardFallbackUiTest {
    private val item = ContinueWatchingItem(
        parentMetaId = "tt-no-art",
        parentMetaType = "movie",
        videoId = "tt-no-art",
        title = "Film Without Art",
        subtitle = "",
        imageUrl = null,
        resumePositionMs = 60_000L,
        durationMs = 120_000L,
        progressFraction = 0.5f,
    )

    @Test
    fun cardAndWideCardWithoutArtworkShowTheTitleInTheStill() = runDesktopComposeUiTest(width = 1360, height = 600) {
        setContent {
            AppEnvironment {
                Row {
                    DesktopContinueWatchingCard(item, poster = false, posterWidth = 146.dp, artworkUrl = null, fallbackUrl = null, blurred = false, onClick = {}, onLongClick = null)
                    DesktopContinueWatchingCard(item, poster = true, posterWidth = 146.dp, artworkUrl = null, fallbackUrl = null, blurred = false, onClick = {}, onLongClick = null)
                    DesktopContinueWatchingWideCard(item, artworkUrl = null, fallbackUrl = null, blurred = false, onClick = {}, onLongClick = null)
                }
            }
        }
        waitForIdle()
        onAllNodesWithTag("cw_artwork_fallback", useUnmergedTree = true).assertCountEquals(3)
        onAllNodes(hasText("Film Without Art") and hasAnyAncestor(hasTestTag("cw_artwork_fallback")), useUnmergedTree = true)
            .assertCountEquals(3)
    }
}
