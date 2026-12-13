package com.nuvio.app

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.settings.DesktopNavigationLayout
import com.nuvio.app.features.settings.ThemeSettingsRepository
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * NUVIO-BUG-118: in the Top bar layout, Settings › Home › Collections (and the collection editor
 * it opens) drew its header (Back, title, Copy JSON, Import) under the merged top bar, which the
 * frame draws over the page. Real app; asserts the header's controls start below the bar.
 * PNGs land in build/reports/collections-header.
 */
@OptIn(ExperimentalTestApi::class)
class CollectionsHeaderTopBarTest {
    private val reports = File("build/reports/collections-header").apply { mkdirs() }

    @Test
    fun collectionsHeaderSitsBelowTheTopBar() = runDesktopComposeUiTest(width = 1200, height = 900) {
        assumeTrue("Full app tests require isolated profile storage; use scripts/desktop-ui-tests.init.gradle",
            System.getProperty("nuvio.test.isolatedHome") == "true")
        ThemeSettingsRepository.ensureLoaded()
        ThemeSettingsRepository.setDesktopNavigationLayout(DesktopNavigationLayout.TopBar)
        HomeCatalogSettingsRepository.setSeasonalCollectionsEnabled(false)
        setContent {
            AppEnvironment {
                MainAppContent(initialTab = AppScreenTab.Settings, ownsAppRuntime = false, showLaunchOverlay = false)
            }
        }
        onNodeWithTag("settings_rail_Home").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("settings_page_list").performScrollToNode(hasTestTag("home_collections"))
        onNodeWithTag("home_collections").performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithContentDescription("Copy JSON").fetchSemanticsNodes().isNotEmpty() }
        waitForIdle()
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(reports, "collections.png"))
        val barBottom = topBarBottom()
        assertBelowBar("Copy JSON", onNodeWithContentDescription("Copy JSON").fetchSemanticsNode().boundsInRoot, barBottom)
        assertBelowBar("Import", onNodeWithContentDescription("Import").fetchSemanticsNode().boundsInRoot, barBottom)
        assertBackButtonsBelowBar(barBottom, "collections")

        // The editor it opens is the same kind of page.
        onNodeWithText("New Collection").performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("Collection name").fetchSemanticsNodes().isNotEmpty() }
        waitForIdle()
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(reports, "collection-editor.png"))
        assertBackButtonsBelowBar(topBarBottom(), "collection editor")
    }

    private fun ComposeUiTest.topBarBottom(): Float =
        onNodeWithTag("desktop_merged_top_bar").fetchSemanticsNode().boundsInRoot.bottom

    private fun ComposeUiTest.assertBackButtonsBelowBar(barBottom: Float, page: String) {
        val backs = onAllNodesWithContentDescription("Back").fetchSemanticsNodes()
            .map { it.boundsInRoot }
            .filter { it.height > 0f && it.width > 0f }
        assertTrue(backs.isNotEmpty(), "[$page] no Back button on screen")
        backs.forEach { assertBelowBar("$page Back", it, barBottom) }
    }

    private fun assertBelowBar(label: String, bounds: Rect, barBottom: Float) {
        assertTrue(
            bounds.top >= barBottom,
            "$label starts at y=${bounds.top}, under the top bar (bottom y=$barBottom); see ${reports.absolutePath}",
        )
    }
}
