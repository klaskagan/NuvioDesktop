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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.text.AnnotatedString
import com.nuvio.app.AppKeyboardShortcuts
import com.nuvio.app.AppScreenTab
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.settings.SettingsPage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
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

    // Fake title search: every query it was asked, and what it answers after [titleDelayMs].
    private val titleQueries = mutableListOf<Pair<String, PaletteScope>>()
    private var titleDelayMs = 0L
    private var titleAnswer: (String) -> List<MetaPreview> = { emptyList() }
    private val copied = mutableListOf<String>()

    private fun title(name: String, year: String = "2008") = MetaPreview(id = "tt-$name", type = "movie", name = name, releaseInfo = year)

    private fun SkikoComposeUiTest.showPalette() {
        setContent {
            val clipboard = object : ClipboardManager {
                override fun getText(): AnnotatedString? = null
                override fun setText(annotatedString: AnnotatedString) { copied += annotatedString.text }
            }
            CompositionLocalProvider(LocalClipboardManager provides clipboard) {
                CommandPalette(
                    state = state,
                    surface = Color(0xFF1C1E22),
                    goTo = goTo,
                    settingsItems = { query -> settings.filter { paletteMatchScore(it.label, query) != null } },
                    onRun = { ran += it },
                    onSearchEverything = { q, scope -> handedOff += q to scope },
                    titleSearch = { q, scope ->
                        flow {
                            titleQueries += q to scope
                            delay(titleDelayMs)
                            emit(PaletteTitles(titleAnswer(q), finished = true))
                        }
                    },
                )
            }
        }
        runOnIdle { state.open() }
        settle()
    }

    /** Types [text] one key at a time on a held clock, [gapMs] apart. */
    private fun SkikoComposeUiTest.typeSlowly(text: String, gapMs: Long) {
        text.forEach { c ->
            onNodeWithTag("command_palette_field").performTextInput(c.toString())
            mainClock.advanceTimeBy(gapMs)
        }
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

    @Test fun titlesWaitForTheLastKeyAndOnlyTheLatestQueryAnswers() = runDesktopComposeUiTest(width = 1360, height = 850) {
        titleDelayMs = 400
        titleAnswer = { q -> listOf(title(if (q == "dar") "Stale Dar Result" else "The Dark Knight")) }
        showPalette()
        mainClock.autoAdvance = false
        typeSlowly("dar", gapMs = 100)
        // 100 ms after the last key: still inside the 150 ms wait, nothing asked yet.
        assertTrue(titleQueries.isEmpty())
        mainClock.advanceTimeBy(100)
        assertEquals(listOf("dar" to PaletteScope.All), titleQueries)
        // A key while "dar" is still answering cancels it: its answer never shows.
        typeSlowly("k", gapMs = 0)
        mainClock.advanceTimeBy(2_000)
        mainClock.autoAdvance = true
        waitForIdle()
        assertEquals(listOf("dar" to PaletteScope.All, "dark" to PaletteScope.All), titleQueries)
        onNodeWithText("Stale Dar Result").assertDoesNotExist()
        onNodeWithTag("command_palette_row_title:movie:tt-The Dark Knight").assertIsSelected()
        onNodeWithText("2008 · Film").assertExists()
    }

    @Test fun placeholdersShowOnlyWhenTitlesTakeLongerThan200ms() = runDesktopComposeUiTest(width = 1360, height = 850) {
        titleDelayMs = 1_000
        titleAnswer = { listOf(title("Liberal Arts", "2012")) }
        showPalette()
        mainClock.autoAdvance = false
        typeSlowly("lib", gapMs = 0)
        mainClock.advanceTimeBy(160)
        // Library (a local place) shows on the first key, the titles are not due yet.
        onNodeWithTag("command_palette_row_goto:library").assertExists()
        onAllNodesWithTag("command_palette_title_placeholder").assertCountEquals(0)
        mainClock.advanceTimeBy(80)
        onAllNodesWithTag("command_palette_title_placeholder").assertCountEquals(PaletteTitlePlaceholders)
        onNodeWithTag("command_palette_titles_spinner").assertExists()
        mainClock.advanceTimeBy(1_500)
        mainClock.autoAdvance = true
        waitForIdle()
        onAllNodesWithTag("command_palette_title_placeholder").assertCountEquals(0)
        onNodeWithText("Liberal Arts").assertExists()
    }

    @Test fun aHighlightTheUserMovedStaysPutWhenTitlesArrive() = runDesktopComposeUiTest(width = 1360, height = 850) {
        titleDelayMs = 1_000
        titleAnswer = { listOf(title("Liberal Arts"), title("Libertine")) }
        showPalette()
        onNodeWithTag("command_palette_field").performTextInput("lib")
        mainClock.advanceTimeBy(50)
        key(Key.DirectionDown) // from Library to Search everything
        onNodeWithTag("command_palette_search_everything").assertIsSelected()
        mainClock.advanceTimeBy(2_000)
        waitForIdle()
        onNodeWithText("Libertine").assertExists()
        onNodeWithTag("command_palette_search_everything").assertIsSelected()
    }

    @Test fun enterOpensATitleAndCommandCCopiesIt() = runDesktopComposeUiTest(width = 1360, height = 850) {
        titleAnswer = { (1..8).map { title("Dark $it") } }
        showPalette()
        onNodeWithTag("command_palette_field").performTextInput("dark")
        settle()
        // Five titles under the Top hit, and Search everything says how many more Search has.
        onNodeWithText("2 more titles in Search").assertExists()
        onNodeWithText("Copy title").assertExists()
        onNodeWithTag("command_palette_field").performKeyInput { withKeyDown(Key.MetaLeft) { pressKey(Key.C) } }
        mainClock.advanceTimeBy(300)
        assertEquals(listOf("Dark 1 (2008)"), copied)
        onNodeWithText("Copied").assertExists()
        assertTrue(state.isOpen)
        key(Key.Enter)
        assertEquals(listOf<PaletteTarget>(PaletteTarget.Title(title("Dark 1"))), ran)
    }

    @Test fun theMoviesScopeAsksForMoviesAndHandsItToSearch() = runDesktopComposeUiTest(width = 1360, height = 850) {
        titleAnswer = { listOf(title("The Dark Knight")) }
        showPalette()
        key(Key.DirectionRight)
        onNodeWithTag("command_palette_field").performTextInput("the")
        settle()
        assertEquals(listOf("the" to PaletteScope.Movies), titleQueries)
        onNodeWithText("Movies").assertExists()
        onNodeWithText("Search movies for “the”").assertExists()
        key(Key.Tab)
        assertEquals(listOf("the" to PaletteScope.Movies), handedOff)
    }

    @Test fun theSettingsScopeNeverSearchesTitles() = runDesktopComposeUiTest(width = 1360, height = 850) {
        showPalette()
        key(Key.DirectionLeft)
        onNodeWithTag("command_palette_field").performTextInput("sub")
        settle()
        assertTrue(titleQueries.isEmpty())
        onNodeWithTag("command_palette_row_rail:Subtitles").assertExists()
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
