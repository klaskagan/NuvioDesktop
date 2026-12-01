package com.nuvio.app.features.palette

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.test.click
import com.nuvio.app.AppKeyboardShortcuts
import com.nuvio.app.AppScreenTab
import com.nuvio.app.features.settings.SettingsPage
import org.junit.After
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The ⌘K panel (Command palette design: "Palette · open", "Scoped · Movies", "Typing", "No results"). */
@OptIn(ExperimentalTestApi::class)
class CommandPaletteTest {
    private val state = CommandPaletteState()
    private val ran = mutableListOf<PaletteTarget>()
    private val handedOff = mutableListOf<Pair<String, PaletteScope>>()

    private val goTo = listOf(
        PaletteItem("goto:home", "Home", PaletteGroup.GoTo, PaletteTarget.Tab(AppScreenTab.Home)),
        PaletteItem("goto:library", "Library", PaletteGroup.GoTo, PaletteTarget.Tab(AppScreenTab.Library)),
        PaletteItem("goto:favorites", "Favorites", PaletteGroup.GoTo, PaletteTarget.Tab(AppScreenTab.Favorites)),
        PaletteItem("goto:folder", "Netflix", PaletteGroup.GoTo, PaletteTarget.Folder("c", "f", "Netflix"), subtitle = "Streaming"),
    )
    private val settings = listOf(
        PaletteItem("rail:Subtitles", "Subtitles", PaletteGroup.Settings, PaletteTarget.SettingsRailPage(SettingsPage.PlaybackSubtitles)),
        PaletteItem("setting:fav-people", "Favorite people", PaletteGroup.Settings, PaletteTarget.SettingsRailPage(SettingsPage.TraktAuthentication)),
    )

    @After fun releaseClaims() {
        AppKeyboardShortcuts.clearOverlayEscapes()
        AppKeyboardShortcuts.claimModalKeys(null)
    }

    private fun SkikoComposeUiTest.showPalette() {
        setContent {
            CommandPalette(
                state = state,
                surface = Color(0xFF1C1E22),
                goTo = goTo,
                settingsItems = { query -> settings.filter { paletteMatchScore(it.label, query) != null } },
                onRun = { ran += it },
                onSearchEverything = { q, scope -> handedOff += q to scope },
            )
        }
        runOnIdle { state.open() }
        settle()
    }

    private fun SkikoComposeUiTest.settle() {
        mainClock.advanceTimeBy(600)
        waitForIdle()
    }

    private fun SkikoComposeUiTest.key(key: Key) {
        onNodeWithTag("command_palette_field").performKeyInput { pressKey(key) }
        settle()
    }

    private fun SkikoComposeUiTest.escape() {
        runOnIdle { assertEquals(true, AppKeyboardShortcuts.overlayEscape?.invoke()) }
        settle()
    }

    @Test fun opensFocusedWithPlacesAndNothingHighlighted() = runDesktopComposeUiTest(width = 1360, height = 850) {
        showPalette()
        onNodeWithTag("command_palette_field").assertIsFocused()
        onNodeWithText("Search anything").assertExists()
        onNodeWithTag("command_palette_row_goto:home").assertIsNotSelected()
        // The empty field lists places, not every collection folder.
        onNodeWithTag("command_palette_row_goto:folder").assertDoesNotExist()
        onNodeWithText("Scope").assertExists()
    }

    @Test fun arrowsSwitchScopeOnlyInAnEmptyFieldWithNothingHighlighted() = runDesktopComposeUiTest(width = 1360, height = 850) {
        showPalette()
        key(Key.DirectionRight)
        onNodeWithText("Search movies").assertExists()
        key(Key.DirectionLeft)
        key(Key.DirectionLeft)
        onNodeWithText("Search settings").assertExists()
        key(Key.DirectionRight)
        onNodeWithText("Search anything").assertExists()
        // Once ↓ highlights a row, → no longer changes the scope.
        key(Key.DirectionDown)
        onNodeWithTag("command_palette_row_goto:home").assertIsSelected()
        key(Key.DirectionRight)
        onNodeWithText("Search anything").assertExists()
    }

    @Test fun typingLeadsWithTheTopHitAndEnterRunsIt() = runDesktopComposeUiTest(width = 1360, height = 850) {
        showPalette()
        onNodeWithTag("command_palette_field").performTextInput("fav")
        settle()
        onNodeWithText("Top hit").assertExists()
        onNodeWithTag("command_palette_row_goto:favorites").assertIsSelected()
        onNodeWithTag("command_palette_row_setting:fav-people").assertExists()
        onNodeWithTag("command_palette_search_everything").assertExists()
        key(Key.Enter)
        assertEquals(listOf<PaletteTarget>(PaletteTarget.Tab(AppScreenTab.Favorites)), ran)
        assertFalse(state.isOpen)
    }

    @Test fun downWrapsAndSearchEverythingIsTheLastStop() = runDesktopComposeUiTest(width = 1360, height = 850) {
        showPalette()
        onNodeWithTag("command_palette_field").performTextInput("fav")
        settle()
        key(Key.DirectionUp)
        onNodeWithTag("command_palette_search_everything").assertIsSelected()
        key(Key.DirectionDown)
        onNodeWithTag("command_palette_row_goto:favorites").assertIsSelected()
        key(Key.Tab)
        assertEquals(listOf("fav" to PaletteScope.All), handedOff)
        assertFalse(state.isOpen)
    }

    @Test fun escClearsTextFirstThenCloses() = runDesktopComposeUiTest(width = 1360, height = 850) {
        showPalette()
        onNodeWithTag("command_palette_field").performTextInput("lib")
        settle()
        escape()
        onNodeWithTag("command_palette_field").assertTextEquals("")
        assertTrue(state.isOpen)
        escape()
        assertFalse(state.isOpen)
        // Esc resets: ⌘K opens an empty field.
        runOnIdle { state.open() }
        settle()
        onNodeWithTag("command_palette_field").assertTextEquals("")
    }

    @Test fun commandBackspaceClears() = runDesktopComposeUiTest(width = 1360, height = 850) {
        showPalette()
        onNodeWithTag("command_palette_field").performTextInput("library")
        settle()
        onNodeWithTag("command_palette_field").performKeyInput { withKeyDown(Key.MetaLeft) { pressKey(Key.Backspace) } }
        settle()
        onNodeWithTag("command_palette_field").assertTextEquals("")
    }

    @Test fun aClickOutsideKeepsTheQueryForTenSeconds() = runDesktopComposeUiTest(width = 1360, height = 850) {
        showPalette()
        onNodeWithTag("command_palette_field").performTextInput("lib")
        settle()
        onNodeWithTag("command_palette_dim").performMouseInput { click(androidx.compose.ui.geometry.Offset(20f, 800f)) }
        settle()
        assertFalse(state.isOpen)
        runOnIdle { state.open() }
        settle()
        onNodeWithTag("command_palette_field").assertTextEquals("lib")
        onNodeWithTag("command_palette_row_goto:library").assertIsSelected()
    }

    @Test fun noMatchesIsOneQuietLine() = runDesktopComposeUiTest(width = 1360, height = 850) {
        showPalette()
        onNodeWithTag("command_palette_field").performTextInput("xyzzq")
        settle()
        onNodeWithTag("command_palette_no_results").assertExists()
        onNodeWithTag("command_palette_search_everything").assertDoesNotExist()
        key(Key.Enter)
        assertTrue(ran.isEmpty())
        assertTrue(state.isOpen)
    }

    @Test fun clickingARowRunsIt() = runDesktopComposeUiTest(width = 1360, height = 850) {
        showPalette()
        onNodeWithTag("command_palette_field").performTextInput("sub")
        settle()
        onNode(hasText("Subtitles")).performClick()
        settle()
        assertEquals(listOf<PaletteTarget>(PaletteTarget.SettingsRailPage(SettingsPage.PlaybackSubtitles)), ran)
    }
}
