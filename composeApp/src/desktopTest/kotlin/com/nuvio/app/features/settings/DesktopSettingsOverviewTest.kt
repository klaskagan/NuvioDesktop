package com.nuvio.app.features.settings

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.nuvio.app.AppEnvironment
import com.nuvio.app.AppScreenTab
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.settings.desktop.DesktopOverviewLayout
import com.nuvio.app.features.settings.desktop.DesktopOverviewLayoutRepository
import com.nuvio.app.features.settings.desktop.DesktopSettingsDestination
import com.nuvio.app.features.settings.desktop.OverviewCardKeys
import com.nuvio.app.features.settings.desktop.cardId
import com.nuvio.app.features.settings.desktop.tileId
import com.nuvio.app.navigation.DesktopNavigationHistory
import com.nuvio.app.navigation.DesktopNavigationLocation
import com.nuvio.app.navigation.NuvioNavigator
import com.nuvio.app.navigation.TabsRoute
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Settings redesign build step 3 (design doc "Overview page"): the default board, Add, Edit and the
 * live card controls. Run with -I scripts/desktop-ui-tests.init.gradle.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopSettingsOverviewTest {
    private val history = DesktopNavigationHistory(DesktopNavigationLocation(tab = AppScreenTab.Settings))
    private val navigator = NuvioNavigator(NavBackStack<NavKey>(TabsRoute), desktopHistory = history)
    private val autoplay = cardId(OverviewCardKeys.AutoPlayNext)

    private fun requireIsolatedStorage() = assumeTrue(
        "Reads profile settings: use scripts/desktop-ui-tests.init.gradle",
        System.getProperty("nuvio.test.isolatedHome") == "true",
    )

    @Before fun startFromTheDefaultBoard() {
        if (System.getProperty("nuvio.test.isolatedHome") == "true") DesktopOverviewLayoutRepository.resetToDefault()
    }

    @After fun leaveTheDefaultBoard() {
        if (System.getProperty("nuvio.test.isolatedHome") == "true") DesktopOverviewLayoutRepository.resetToDefault()
    }

    private fun SkikoComposeUiTest.showSettings() {
        setContent {
            AppEnvironment {
                SettingsScreen(
                    desktopPageName = history.current.settingsPage.name,
                    desktopCategoryName = history.current.settingsCategory.name,
                    onDesktopPageChange = { navigator.openDesktopSettings(it) },
                    onDesktopCategoryChange = { navigator.openDesktopSettings("Root", it) },
                    onDesktopBack = { navigator.popBackStack() },
                    onSwitchProfile = {},
                )
            }
        }
        settle()
    }

    private fun SkikoComposeUiTest.settle() {
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    private fun SkikoComposeUiTest.boardScroll(): Float =
        onNodeWithTag("settings_overview_grid").fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    @Test fun defaultBoardShowsTheStartingTilesAndCards() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        showSettings()
        for (destination in listOf("Profiles", "Appearance", "Downloads", "About", "Tracking")) {
            onNodeWithTag("settings_overview_tile_$destination").assertExists()
        }
        onNodeWithTag("settings_overview_card_${OverviewCardKeys.AutoPlayNext}_frame").assertExists()
        onNodeWithTag("settings_overview_card_${OverviewCardKeys.PreferredSubtitles}_frame").assertExists()
        // No handles at rest.
        onNodeWithTag("settings_overview_tile_Appearance_remove").assertDoesNotExist()
        // A tile's title opens its page.
        onNodeWithTag("settings_overview_tile_Downloads_title").performClick()
        settle()
        assertEquals(SettingsPage.Downloads, history.current.settingsPage)
    }

    @Test fun cardControlsWorkInPlace() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        showSettings()
        val before = PlayerSettingsRepository.uiState.value.streamAutoPlayNextEpisodeEnabled
        try {
            onNodeWithTag("settings_overview_card_${OverviewCardKeys.AutoPlayNext}_control").performClick()
            settle()
            assertEquals(!before, PlayerSettingsRepository.uiState.value.streamAutoPlayNextEpisodeEnabled)
        } finally {
            PlayerSettingsRepository.setStreamAutoPlayNextEpisodeEnabled(before)
        }
    }

    @Test fun addPutsASectionAndASettingOnTheBoard() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        showSettings()
        onNodeWithTag("settings_overview_add").performClick()
        settle()
        onNodeWithTag("settings_overview_add_popover").assertExists()
        onNodeWithTag("settings_overview_add_search").performTextInput("subtit")
        settle()
        onNodeWithTag("settings_overview_add_${tileId(DesktopSettingsDestination.Subtitles)}").performClick()
        settle()
        assertTrue(tileId(DesktopSettingsDestination.Subtitles) in DesktopOverviewLayoutRepository.layout.value)
        // The popover stays open, and what's there says so.
        onAllNodes(hasText("On Overview") and hasAnyAncestor(hasTestTag("settings_overview_add_popover"))).onFirst().assertExists()
        // The default Preferred language card is already on the board.
        onNodeWithTag("settings_overview_add_${cardId(OverviewCardKeys.PreferredSubtitles)}").assertExists()
        // P2P's rows are in the registry (they were missing from search and Add until 29 Nov).
        onNodeWithTag("settings_overview_add_search").performTextClearance()
        onNodeWithTag("settings_overview_add_search").performTextInput("torrent")
        settle()
        onNodeWithTag("settings_overview_add_card:playback-p2p-hide-stats").assertExists()
        onNodeWithTag("settings_overview_add_search").performTextClearance()
        onNodeWithTag("settings_overview_add_search").performTextInput("p2p")
        settle()
        // A setting named like its page still counts (P2P Streaming was filtered out on 29 Nov).
        onNodeWithTag("settings_overview_add_card:playback-p2p-enabled").assertExists()
        onNodeWithTag("settings_overview_add_search").performTextClearance()
        onNodeWithTag("settings_overview_add_search").performTextInput("zzzz")
        settle()
        onNodeWithTag("settings_overview_add_no_match").assertExists()
        onNodeWithTag("detail_board_popover_dim").performClick()
        settle()
        onNodeWithTag("settings_overview_add_popover").assertDoesNotExist()
        onNodeWithTag("settings_overview_tile_Subtitles").assertExists()
    }

    // Short enough that the board scrolls now that Settings has no empty top band (NUVIO-BUG-102).
    @Test fun editRemovesMovesAndResets() = runDesktopComposeUiTest(width = 1360, height = 700) {
        requireIsolatedStorage()
        showSettings()
        onNodeWithTag("settings_overview_edit").performClick()
        settle()
        val frame = "settings_overview_card_${OverviewCardKeys.AutoPlayNext}_frame"
        onNodeWithTag("${frame}_remove").assertExists()
        // Option+→ moves the card one place later among the cards.
        val before = DesktopOverviewLayoutRepository.layout.value.cards
        onNodeWithTag(frame).performSemanticsAction(SemanticsActions.RequestFocus)
        onNodeWithTag(frame).performKeyInput { withKeyDown(Key.AltLeft) { pressKey(Key.DirectionRight) } }
        settle()
        val after = DesktopOverviewLayoutRepository.layout.value.cards
        assertEquals(before.indexOf(autoplay) + 1, after.indexOf(autoplay))

        // The wheel still scrolls the board over a card in Edit (it was swallowed on 29 Nov).
        // Read the grid's own scroll position, not the header's top: a wheel notch is 10 dp on
        // macOS but viewport height^(2/3) px on Linux (Compose's LinuxGnomeConfig), so on Linux
        // five notches reach the end of the board and the header item scrolls off and is
        // disposed (NUVIO-BUG-121).
        val scrolledBefore = boardScroll()
        onNodeWithTag("settings_overview_tile_Tracking").performMouseInput { scroll(5f) }
        settle()
        assertTrue(boardScroll() > scrolledBefore)
        onNodeWithTag("settings_overview_tile_Tracking").performMouseInput { scroll(-5f) }
        settle()
        assertEquals(scrolledBefore, boardScroll())

        onNodeWithTag("${frame}_remove").performClick()
        settle()
        assertFalse(autoplay in DesktopOverviewLayoutRepository.layout.value)
        onNodeWithTag(frame).assertDoesNotExist()

        onNodeWithTag("settings_overview_reset").performClick()
        settle()
        assertEquals(DesktopOverviewLayout.Default, DesktopOverviewLayoutRepository.layout.value)
        onNodeWithTag("settings_overview_done").performClick()
        settle()
        onNodeWithTag("${frame}_remove").assertDoesNotExist()
    }

    /** Writes PNGs of Overview to build/reports/settings-overview for a visual check. */
    @Test fun captureOverview() {
        for (width in listOf(1360, 1100)) runDesktopComposeUiTest(width = width, height = 850) {
            requireIsolatedStorage()
            showSettings()
            val directory = java.io.File("build/reports/settings-overview").apply { mkdirs() }
            // The Add popover is its own window root: the page is the first root, the popover the last.
            fun shot(name: String, popover: Boolean = false) {
                val roots = onAllNodes(isRoot())
                val node = if (popover) roots[roots.fetchSemanticsNodes().lastIndex] else roots[0]
                javax.imageio.ImageIO.write(node.captureToImage().toAwtImage(), "png", java.io.File(directory, "$name-$width.png"))
            }
            shot("board")
            onNodeWithTag("settings_overview_edit").performClick()
            settle()
            shot("edit")
            onNodeWithTag("settings_overview_done").performClick()
            onNodeWithTag("settings_overview_add").performClick()
            settle()
            shot("add-empty", popover = true)
            onNodeWithTag("settings_overview_add_search").performTextInput("subtit")
            settle()
            shot("add-subtit", popover = true)
        }
    }

    /** NUVIO-BUG-89: the On hover options read in full on a card in every language we translate. */
    @Test fun posterHoverOptionsFitTheCardInEnglish() = checkPosterHoverOptions("en")

    @Test fun posterHoverOptionsFitTheCardInRussian() = checkPosterHoverOptions("ru")

    @Test fun posterHoverOptionsFitTheCardInLithuanian() = checkPosterHoverOptions("lt")

    private fun checkPosterHoverOptions(language: String) = runDesktopComposeUiTest(width = 1360, height = 1600) {
        requireIsolatedStorage()
        val previous = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag(language))
        try {
            showSettings()
            val card = "settings_overview_card_${OverviewCardKeys.PosterHover}"
            onNodeWithTag("${card}_frame").assertExists()
            for (style in com.nuvio.app.core.ui.PosterHoverStyle.entries) {
                val option = hasAnyAncestor(hasTestTag("${card}_control_${style.name}")) or hasTestTag("${card}_control_${style.name}")
                val texts = onAllNodes(option and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
                assertTrue(texts.isNotEmpty(), "$language ${style.name} is on the card")
                texts.forEach { node ->
                    val results = mutableListOf<TextLayoutResult>()
                    node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
                    val result = results.single()
                    assertFalse(result.isLineEllipsized(0), "$language '${result.layoutInput.text.text}' is cut off")
                }
            }
            val dir = java.io.File("build/reports/settings-overview").apply { mkdirs() }
            javax.imageio.ImageIO.write(onAllNodes(isRoot()).onFirst().captureToImage().toAwtImage(), "png", java.io.File(dir, "poster-hover-$language.png"))
        } finally {
            java.util.Locale.setDefault(previous)
        }
    }
}
