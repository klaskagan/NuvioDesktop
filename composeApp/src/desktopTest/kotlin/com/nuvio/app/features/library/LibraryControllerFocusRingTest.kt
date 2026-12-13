package com.nuvio.app.features.library

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.AppEnvironment
import com.nuvio.app.AppScreenTab
import com.nuvio.app.MainAppContent
import com.nuvio.app.controller.ControllerDirection
import com.nuvio.app.controller.ControllerFocusEngine
import com.nuvio.app.controller.ControllerManager
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.settings.DesktopNavigationLayout
import com.nuvio.app.features.settings.ThemeSettingsRepository
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * NUVIO-BUG-117: with arrow-key navigation the engine selected Library posters (posterCardClickable
 * nodes) but no focus ring was drawn on them. Real app, local library saved in the isolated
 * profile; the arrows go through [ControllerManager.dispatchKeyboardNavigation] like the key
 * dispatcher's. The ring is read from the window's pixels at the selected poster's edges, in the
 * shelves and in the grid. PNGs land in build/reports/library-focus-ring.
 */
@OptIn(ExperimentalTestApi::class)
class LibraryControllerFocusRingTest {
    private val reports = File("build/reports/library-focus-ring").apply { mkdirs() }

    @Test
    fun selectedLibraryPosterShowsTheFocusRing() = runDesktopComposeUiTest(width = 1440, height = 960) {
        assumeTrue("Full app tests require isolated profile storage; use scripts/desktop-ui-tests.init.gradle",
            System.getProperty("nuvio.test.isolatedHome") == "true")
        ThemeSettingsRepository.ensureLoaded()
        ThemeSettingsRepository.setDesktopNavigationLayout(DesktopNavigationLayout.TopBar)
        HomeCatalogSettingsRepository.setSeasonalCollectionsEnabled(false)
        // Posters that never load (.invalid): the tile shows its dark surface, so white at the
        // edges can only be the ring.
        (1..6).forEach { n ->
            LibraryRepository.save(LibraryItem(id = "tt900000$n", type = "movie", name = "Film $n", poster = "https://nuvio.invalid/film-$n.jpg", savedAtEpochMs = 0L))
            LibraryRepository.save(LibraryItem(id = "tt910000$n", type = "series", name = "Show $n", poster = "https://nuvio.invalid/show-$n.jpg", savedAtEpochMs = 0L))
        }
        setContent {
            AppEnvironment {
                MainAppContent(initialTab = AppScreenTab.Home, ownsAppRuntime = false, showLaunchOverlay = false)
            }
        }
        waitUntil(timeoutMillis = 30_000) { onAllNodesWithTag("desktop_merged_top_bar").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription("Library").performClick()
        waitUntil(timeoutMillis = 30_000) { onAllNodesWithTag("library-shelves").fetchSemanticsNodes().isNotEmpty() }
        waitUntil(timeoutMillis = 30_000) { posterNodeIds().isNotEmpty() }

        assertRingOnSelectedPoster("shelves")

        onNodeWithTag("library-layout-toggle").performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("library-grid").fetchSemanticsNodes().isNotEmpty() }
        // The grid's posters replace the shelves' (same ids); wait until the shelves' are gone.
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("library-shelves").fetchSemanticsNodes().isEmpty() }
        assertRingOnSelectedPoster("grid")
    }

    private fun ComposeUiTest.assertRingOnSelectedPoster(label: String) {
        // Down / Right until the engine selects a poster that is fully on screen.
        var bounds: Rect? = null
        var last: Rect? = null
        val presses = List(6) { ControllerDirection.Down } + List(3) { ControllerDirection.Right } + List(4) { ControllerDirection.Up }
        for (direction in presses) {
            runOnIdle { ControllerManager.dispatchKeyboardNavigation(direction) }
            waitForIdle()
            val id = ControllerFocusEngine.focusedNodeId.value
            val candidate = id?.takeIf { it.startsWith("poster_") }?.let(::nodeBounds)
            last = candidate ?: last
            if (candidate != null && candidate.width > 40f && candidate.top > 80f && candidate.bottom < 940f) {
                bounds = candidate
                break
            }
        }
        if (bounds == null) ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(reports, "$label-no-selection.png"))
        assertNotNull(bounds, "[$label] arrows never selected a Library poster (focused ${ControllerFocusEngine.focusedNodeId.value} at $last)")
        // The selection scales in over 150 ms and the sheen over 180 ms.
        mainClock.advanceTimeBy(400)
        waitForIdle()
        val image = onRoot().captureToImage().toAwtImage()
        ImageIO.write(image, "png", File(reports, "$label.png"))
        val white = ringPixels(image, bounds!!)
        assertTrue(
            white >= ((bounds.height * 0.6f).toInt()),
            "[$label] the selected poster ${ControllerFocusEngine.focusedNodeId.value} at $bounds shows no focus ring " +
                "($white white pixels at its edges); see ${File(reports, "$label.png").absolutePath}",
        )
    }

    /**
     * White pixels in strips just outside and on the poster's left and right edges, over the middle
     * of its height (the title text sits below the poster, so top and bottom are left out). The ring
     * is drawn on the poster scaled by the selection (1.07), outside its unscaled bounds.
     */
    private fun ringPixels(image: BufferedImage, bounds: Rect): Int {
        var count = 0
        val top = (bounds.top + bounds.height * 0.2f).toInt()
        val bottom = (bounds.bottom - bounds.height * 0.2f).toInt()
        val grow = bounds.width * 0.035f
        val strips = listOf(
            (bounds.left - grow - 6).toInt() until (bounds.left + 3).toInt(),
            (bounds.right - 3).toInt() until (bounds.right + grow + 6).toInt(),
        )
        for (xs in strips) for (y in top until bottom) {
            if (xs.any { x -> x in 0 until image.width && y in 0 until image.height && image.getRGB(x, y).isNearWhite() }) count++
        }
        return count
    }

    private fun Int.isNearWhite(): Boolean {
        val r = (this shr 16) and 0xFF
        val g = (this shr 8) and 0xFF
        val b = this and 0xFF
        return r > 225 && g > 225 && b > 225
    }

    // The engine keeps its nodes private; the test reads their reported bounds.
    @Suppress("UNCHECKED_CAST")
    private fun engineNodes(): Map<String, Any> {
        val field = ControllerFocusEngine::class.java.getDeclaredField("nodes").apply { isAccessible = true }
        return (field.get(ControllerFocusEngine) as Map<String, Any>).toMap()
    }

    private fun posterNodeIds(): List<String> = engineNodes().keys.filter { it.startsWith("poster_") }

    private fun nodeBounds(id: String): Rect? {
        val node = engineNodes()[id] ?: return null
        val getter = node.javaClass.getMethod("getUnclippedBoundsInRoot")
        return getter.invoke(node) as Rect
    }
}
