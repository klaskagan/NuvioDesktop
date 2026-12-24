package com.nuvio.app.features.search

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.AppEnvironment
import com.nuvio.app.AppScreenTab
import com.nuvio.app.MainAppContent
import com.nuvio.app.controller.ControllerDirection
import com.nuvio.app.controller.ControllerDirection.Down
import com.nuvio.app.controller.ControllerDirection.Left
import com.nuvio.app.controller.ControllerDirection.Right
import com.nuvio.app.controller.ControllerDirection.Up
import com.nuvio.app.controller.ControllerFocusEngine
import com.nuvio.app.controller.ControllerManager
import com.nuvio.app.features.settings.DesktopNavigationLayout
import com.nuvio.app.features.settings.ThemeSettingsRepository
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Arrow keys in Search: from the field to the top result, the people beside it, the scope tabs and
 * every poster row, and back. Keys go through [ControllerManager] as the key dispatcher's do. PNGs
 * land in build/reports/search-arrow-keys.
 */
@OptIn(ExperimentalTestApi::class)
class SearchArrowKeysUiTest {
    private val reports = File("build/reports/search-arrow-keys").apply { mkdirs() }
    private val focused get() = ControllerFocusEngine.focusedNodeId.value

    @Test
    fun arrowKeysReachEveryPartOfTheResults() = runDesktopComposeUiTest(width = 1440, height = 960) {
        assumeTrue("Full app tests require isolated profile storage; use scripts/desktop-ui-tests.init.gradle",
            System.getProperty("nuvio.test.isolatedHome") == "true")
        ThemeSettingsRepository.ensureLoaded()
        ThemeSettingsRepository.setDesktopNavigationLayout(DesktopNavigationLayout.TopBar)
        PersonSearchFixture.install()
        PersonSearchFixture.http().use {
            setContent {
                AppEnvironment {
                    MainAppContent(initialTab = AppScreenTab.Search, ownsAppRuntime = false, showLaunchOverlay = false)
                }
            }
            onNodeWithText("Search movies, shows, and people").performClick()
            onNode(hasSetTextAction()).performTextInput(PersonSearchFixture.QUERY)
            waitUntil(timeoutMillis = 60_000) { onAllNodesWithText("Film 1").fetchSemanticsNodes().isNotEmpty() }
            waitForIdle()

            assertTrue(ControllerManager.horizontalKeysMoveCaret(), "← → move the caret while typing")
            press(Down)
            assertEquals("search_top_result", focused, "↓ from the field starts at the top result")
            assertFalse(ControllerManager.horizontalKeysMoveCaret(), "← → move through the results now")
            capture("top-result")

            press(Right)
            assertTrue(focused.orEmpty().startsWith("search_person_"), "→ goes to the people panel, was $focused")
            val person = focused
            press(Down)
            assertTrue(focused.orEmpty().startsWith("search_person_") && focused != person, "↓ goes to the next person, was $focused")
            capture("person")
            press(Left)
            assertEquals("search_top_result", focused)

            press(Down)
            val firstRow = focused
            assertTrue(firstRow.orEmpty().startsWith("poster_"), "↓ goes to the first poster row, was $firstRow")
            press(Right)
            assertTrue(focused.orEmpty().startsWith("poster_") && focused != firstRow)
            val seen = mutableSetOf(focused)
            repeat(3) {
                press(Down)
                assertTrue(seen.add(focused) && focused.orEmpty().startsWith("poster_"), "↓ goes on to the next row, was $focused")
            }
            capture("poster-row")

            repeat(4) { press(Up) }
            assertEquals("search_top_result", focused, "↑ comes back to the top result")
            press(Up)
            assertEquals("search_scope_All", focused, "↑ goes to the open tab")
            capture("tabs")
            press(Up)
            assertEquals("search_input_field", focused)
            assertTrue(ControllerManager.horizontalKeysMoveCaret(), "back in the field, ← → move the caret")
            capture("field")

            press(Down)
            press(Down)
            assertEquals("search_top_result", focused)
            onNode(hasSetTextAction()).performTextInput("x")
            waitForIdle()
            assertFalse(ControllerManager.isNavigationActive.value, "typing hides the selection")
            assertTrue(ControllerManager.horizontalKeysMoveCaret())
        }
    }

    private fun ComposeUiTest.press(direction: ControllerDirection) {
        runOnIdle { ControllerManager.dispatchKeyboardNavigation(direction) }
        waitForIdle()
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    private fun ComposeUiTest.capture(name: String) {
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(reports, "$name.png"))
    }
}
