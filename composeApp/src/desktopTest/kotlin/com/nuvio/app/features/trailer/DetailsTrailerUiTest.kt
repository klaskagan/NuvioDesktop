package com.nuvio.app.features.trailer

import androidx.compose.ui.test.*
import com.nuvio.app.AppEnvironment
import com.nuvio.app.features.details.*
import java.io.File
import javax.imageio.ImageIO
import androidx.compose.ui.graphics.toAwtImage
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Exercises the actual Details page with an invalid, offline-only video ID. On the desktop board a
 * trailer picked from the Trailers tab plays in the expanded featured tile (design frame
 * "A · Trailer expanded"), not in the old popup with Enter fullscreen and Retry. When it can't play,
 * the tile offers Open on YouTube and Close, and Close folds the board back.
 */
@OptIn(ExperimentalTestApi::class)
class DetailsTrailerUiTest {
    @Test fun nativePickedTrailerExpandsTheBoardAndCloseFoldsItBack() = checkBoard(TrailerPlayerBackend.Native)
    @Test fun youtubePickedTrailerExpandsTheBoardAndCloseFoldsItBack() = checkBoard(TrailerPlayerBackend.YouTube)

    private fun checkBoard(backend: TrailerPlayerBackend) = runDesktopComposeUiTest(width = 1280, height = 1000) {
        check(System.getProperty("nuvio.test.isolatedHome") == "true")
        MetaScreenSettingsRepository.setTrailerPlayerBackend(backend)
        MetaScreenSettingsRepository.setHeroTrailerPlayback(false)
        MetaScreenSettingsRepository.setEnabled(MetaScreenSectionKey.TRAILERS, true)
        MetaDetailsRepository.clear()
        val meta = MetaDetails(
            "trailer-ui-fixture", "movie", "Hope", releaseInfo = "2026",
            trailers = listOf(MetaTrailer("hope-teaser", "invalid", "Nothing can prepare you for it.", "YouTube", type = "Teaser")),
        )
        val cacheField = MetaDetailsRepository.javaClass.getDeclaredField("cachedMetaByRequestKey").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val cache = cacheField.get(MetaDetailsRepository) as MutableMap<String, Any>
        val ctor = Class.forName("com.nuvio.app.features.details.MetaDetailsRepository\$CachedMetaEntry")
            .declaredConstructors.first { it.parameterCount == 3 }.apply { isAccessible = true }
        cache["movie:${meta.id}"] = ctor.newInstance(meta, null, null)
        setContent { AppEnvironment { MetaDetailsScreen("movie", meta.id, onBack = {}) } }
        waitUntil(timeoutMillis = 10_000) {
            onAllNodesWithContentDescription("Nothing can prepare you for it.").fetchSemanticsNodes().isNotEmpty()
        }
        val collapsed = onNodeWithTag("detail_board").fetchSemanticsNode().boundsInRoot.height
        onNodeWithContentDescription("Nothing can prepare you for it.").performScrollTo().performClick()
        // The page glides to the top and the board grows into the window.
        waitUntil(timeoutMillis = 5_000) { onNodeWithTag("detail_board").fetchSemanticsNode().boundsInRoot.height > collapsed + 100f }
        onNodeWithContentDescription("Enter fullscreen").assertDoesNotExist()
        // The invalid clip can't play: the tile says so and offers Open on YouTube and Close.
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("detail_board_trailer_failed").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("detail_board_trailer_open_youtube").assertIsDisplayed()
        save("board-failed")
        onNode(hasText("Close") and hasAnyAncestor(hasTestTag("detail_board_trailer_failed"))).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("detail_board_trailer_failed").fetchSemanticsNodes().isEmpty() }
        waitUntil(timeoutMillis = 5_000) { onNodeWithTag("detail_board").fetchSemanticsNode().boundsInRoot.height <= collapsed + 1f }
        onNodeWithContentDescription("Nothing can prepare you for it.").assertExists()
    }

    private fun ComposeUiTest.save(name: String) {
        mainClock.advanceTimeBy(100)
        waitForIdle()
        val dir = File("build/reports/trailer-playback").apply { mkdirs() }
        assertTrue(ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(dir, "$name.png")))
    }
}
