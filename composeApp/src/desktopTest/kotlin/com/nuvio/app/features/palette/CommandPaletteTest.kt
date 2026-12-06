package com.nuvio.app.features.palette

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.test.click
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.text.AnnotatedString
import com.nuvio.app.AppKeyboardShortcuts
import com.nuvio.app.AppScreenTab
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.search.SearchPerson
import com.nuvio.app.core.ui.RedesignMenuOption
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.settings.SettingsSearchTarget
import com.nuvio.app.features.settings.desktop.OverviewControl
import com.nuvio.app.features.settings.desktop.OverviewKeyedControl
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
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

    // Setting rows built in composition, so their values follow live state like the host's.
    private var liveSettings: @Composable () -> List<PaletteItem> = { emptyList() }

    @After fun releaseClaims() {
        AppKeyboardShortcuts.clearOverlayEscapes()
        AppKeyboardShortcuts.claimModalKeys(null)
    }

    // Fake title search: every query it was asked, and what it answers after [titleDelayMs].
    private val titleQueries = mutableListOf<Pair<String, PaletteScope>>()
    private var titleDelayMs = 0L
    private var titleAnswer: (String) -> List<MetaPreview> = { emptyList() }
    // People arrive in a second answer, after the titles, the way Search's people request does.
    private var peopleAnswer: (String) -> List<SearchPerson> = { emptyList() }
    private val copied = mutableListOf<String>()

    private fun title(name: String, year: String = "2008") = MetaPreview(id = "tt-$name", type = "movie", name = name, releaseInfo = year)

    // Step 3: what the host passes for the empty field and actions.
    private fun cw(id: String) = ContinueWatchingItem(
        parentMetaId = id, parentMetaType = "series", videoId = "$id:2:3", title = id, subtitle = "", imageUrl = null,
        seasonNumber = 2, episodeNumber = 3, resumePositionMs = 0L, durationMs = 0L, progressFraction = 0.5f,
    )
    private var continueWatching = emptyList<PaletteItem>()
    private var cwItems = emptyList<ContinueWatchingItem>()
    private var recents = emptyList<PaletteItem>()
    private var recentSearches = emptyList<String>()
    private val actions = listOf(
        PaletteItem("action:switch-profile", "Switch profile", PaletteGroup.Actions, PaletteTarget.Action(PaletteAction.SwitchProfile)),
        PaletteItem("action:fullscreen", "Enter full screen", PaletteGroup.Actions, PaletteTarget.Action(PaletteAction.ToggleFullscreen), shortcut = listOf("⌃", "⌘", "F")),
    )
    private val picked = mutableListOf<PaletteItem>()

    private fun withContinueWatching(vararg ids: String) {
        cwItems = ids.map { cw(it) }
        continueWatching = cwItems.map { PaletteItem("cw:${it.parentMetaId}", it.parentMetaId, PaletteGroup.ContinueWatching, PaletteTarget.Resume(it), "S2 E3 · 12m left", still = "", progress = 0.5f, resume = it) }
    }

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
                    settingsItems = { query -> (settings + liveSettings()).filter { paletteMatchScore(it.label, query) != null } },
                    onRun = { ran += it },
                    onSearchEverything = { q, scope -> handedOff += q to scope },
                    titleSearch = { q, scope ->
                        flow {
                            titleQueries += q to scope
                            delay(titleDelayMs)
                            val people = peopleAnswer(q)
                            if (people.isEmpty()) emit(PaletteTitles(titleAnswer(q), finished = true)) else {
                                emit(PaletteTitles(titleAnswer(q), finished = false))
                                delay(300)
                                emit(PaletteTitles(titleAnswer(q), finished = true, people = people))
                            }
                        }
                    },
                    continueWatching = continueWatching,
                    actions = actions,
                    recents = recents,
                    recentSearches = recentSearches,
                    annotateTitles = { it.withContinueWatching(cwItems, "in Continue watching") { "Resume S2 E3" } },
                    onPicked = { picked += it },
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
        // ← stops at All instead of wrapping round to Settings.
        key(Key.DirectionLeft)
        onNodeWithText("Search anything").assertExists()
        repeat(4) { key(Key.DirectionRight) }
        // → stops at Settings.
        onNodeWithText("Search settings").assertExists()
        repeat(3) { key(Key.DirectionLeft) }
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
        repeat(3) { key(Key.DirectionRight) }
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

    @Test fun theEmptyFieldOffersResumeRecentsAndSearches() = runDesktopComposeUiTest(width = 1360, height = 850) {
        withContinueWatching("Severance", "Breaking Bad")
        recents = listOf(goTo[2].copy(key = "recent:goto:favorites", group = PaletteGroup.Recent))
        recentSearches = listOf("kurosawa")
        showPalette()
        onNodeWithText("Continue watching").assertExists()
        onNodeWithText("Recent").assertExists()
        onNodeWithText("Recent searches").assertExists()
        // Nothing highlighted yet: every Continue watching row has the quiet ↵ Resume hint.
        onAllNodesWithTag("command_palette_resume_hint", useUnmergedTree = true).assertCountEquals(2)
        onNodeWithText("Scope").assertExists()
        key(Key.DirectionDown)
        onNodeWithTag("command_palette_row_cw:Severance").assertIsSelected()
        onNodeWithTag("command_palette_resume_button", useUnmergedTree = true).assertExists()
        onAllNodesWithTag("command_palette_resume_hint", useUnmergedTree = true).assertCountEquals(1)
        key(Key.Enter)
        assertEquals(listOf<PaletteTarget>(PaletteTarget.Resume(cwItems[0])), ran)
        // Resume is not a recent pick.
        assertTrue(picked.mapNotNull { it.toRecentPick() }.isEmpty())
    }

    @Test fun aRecentSearchChipPutsItsQueryBackAndArrowsWalkTheChips() = runDesktopComposeUiTest(width = 1360, height = 850) {
        recentSearches = listOf("kurosawa", "dune")
        showPalette()
        key(Key.DirectionDown)
        onNodeWithTag("command_palette_chip_kurosawa").assertIsSelected()
        key(Key.DirectionRight)
        onNodeWithTag("command_palette_chip_dune").assertIsSelected()
        // → stops at the last chip, it never changes the scope.
        key(Key.DirectionRight)
        onNodeWithTag("command_palette_chip_dune").assertIsSelected()
        onNodeWithText("Search anything").assertExists()
        key(Key.Enter)
        onNodeWithTag("command_palette_field").assertTextEquals("dune")
        assertTrue(state.isOpen)
        onNodeWithTag("command_palette_field").performTextClearance()
        settle()
        onNodeWithTag("command_palette_chip_kurosawa").performClick()
        settle()
        onNodeWithTag("command_palette_field").assertTextEquals("kurosawa")
    }

    @Test fun aChipUnderThePointerLeavesTheArrowsToTheScopes() = runDesktopComposeUiTest(width = 1360, height = 850) {
        recentSearches = listOf("kurosawa", "dune")
        showPalette()
        // The pointer rests on a chip as the panel opens: no highlight until it moves.
        onNodeWithTag("command_palette_chip_kurosawa").performMouseInput { moveTo(center) }
        settle()
        onNodeWithTag("command_palette_chip_kurosawa").assertIsNotSelected()
        // Moving it highlights the chip, but → still switches the scope (user, 4 Dec 2026).
        onNodeWithTag("command_palette_chip_kurosawa").performMouseInput { moveBy(androidx.compose.ui.geometry.Offset(8f, 0f)) }
        settle()
        onNodeWithTag("command_palette_chip_kurosawa").assertIsSelected()
        onNodeWithText("Scope").assertExists()
        key(Key.DirectionRight)
        onNodeWithText("Search movies").assertExists()
        onNodeWithTag("command_palette_chip_dune").assertDoesNotExist()
    }

    @Test fun theLastQueryLeadsTheChipsWhenCommandKReopens() = runDesktopComposeUiTest(width = 1360, height = 850) {
        recentSearches = listOf("kurosawa")
        showPalette()
        onNodeWithTag("command_palette_field").performTextInput("the bear")
        settle()
        escape()
        escape()
        assertFalse(state.isOpen)
        runOnIdle { state.open() }
        settle()
        // Esc reset the field: it opens empty, the query is one chip away.
        onNodeWithTag("command_palette_field").assertTextEquals("")
        key(Key.DirectionDown)
        onNodeWithTag("command_palette_chip_the bear").assertIsSelected()
        onNodeWithTag("command_palette_chip_kurosawa").assertExists()
    }

    @Test fun actionsRunAtOnceAndAGreaterThanSignListsOnlyThem() = runDesktopComposeUiTest(width = 1360, height = 850) {
        showPalette()
        onNodeWithTag("command_palette_field").performTextInput(">")
        settle()
        onNodeWithText("Actions").assertExists()
        onNodeWithTag("command_palette_row_goto:home").assertDoesNotExist()
        onNodeWithTag("command_palette_row_action:fullscreen").assertExists()
        // ">" never asks the addons for titles.
        assertTrue(titleQueries.isEmpty())
        onNodeWithTag("command_palette_field").performTextInput("full")
        settle()
        onNodeWithTag("command_palette_row_action:fullscreen").assertIsSelected()
        key(Key.Enter)
        assertEquals(listOf<PaletteTarget>(PaletteTarget.Action(PaletteAction.ToggleFullscreen)), ran)
        assertFalse(state.isOpen)
        // Actions are not recent picks.
        assertTrue(picked.mapNotNull { it.toRecentPick() }.isEmpty())
    }

    @Test fun commandEnterResumesATitleInContinueWatchingAndPicksAreRecorded() = runDesktopComposeUiTest(width = 1360, height = 850) {
        withContinueWatching("tt-Dark 1")
        titleAnswer = { listOf(title("Dark 1"), title("Dark 2")) }
        showPalette()
        onNodeWithTag("command_palette_field").performTextInput("dark")
        settle()
        onNodeWithText("2008 · Film · in Continue watching").assertExists()
        onNodeWithTag("command_palette_resume_title", useUnmergedTree = true).assertExists()
        onNodeWithTag("command_palette_field").performKeyInput { withKeyDown(Key.MetaLeft) { pressKey(Key.Enter) } }
        settle()
        assertEquals(listOf<PaletteTarget>(PaletteTarget.Resume(cwItems[0])), ran)

        // A title not in Continue watching: ⌘↵ does nothing, ↵ opens Details and is a recent pick.
        ran.clear()
        runOnIdle { state.open() }
        settle()
        onNodeWithTag("command_palette_field").performTextInput("dark 2")
        settle()
        onNodeWithTag("command_palette_field").performKeyInput { withKeyDown(Key.MetaLeft) { pressKey(Key.Enter) } }
        settle()
        assertTrue(ran.isEmpty())
        key(Key.Enter)
        assertEquals(listOf<PaletteTarget>(PaletteTarget.Title(title("Dark 2"))), ran)
        assertEquals(listOf("Dark 2"), picked.mapNotNull { it.toRecentPick() }.map { it.label }.takeLast(1))
    }
    @Test fun typingANameShowsPeopleAndEnterOpensThePerson() = runDesktopComposeUiTest(width = 1360, height = 850) {
        val keanu = SearchPerson(tmdbId = 6384, name = "Keanu Reeves", department = "Acting", knownForTitles = listOf("The Matrix"))
        titleAnswer = { listOf(title("Keanu", "2016")) }
        peopleAnswer = { listOf(keanu, SearchPerson(tmdbId = 7, name = "Keanu Pires")) }
        showPalette()
        onNodeWithTag("command_palette_field").performTextInput("keanu reeves")
        settle()
        onNodeWithText("People").assertExists()
        // The exact name leads as Top hit, the other person stays under People.
        onNodeWithText("Top hit").assertExists()
        // The person arrives after the titles and leads: its heading must not sit clipped above the list.
        val listTop = onNodeWithTag("command_palette_results").getUnclippedBoundsInRoot().top
        assertTrue(onNodeWithText("Top hit").getUnclippedBoundsInRoot().top >= listTop, "Top hit heading is scrolled above the list")
        onNodeWithTag("command_palette_row_person:6384").assertIsSelected()
        onNodeWithText("Acting · Known for The Matrix").assertExists()
        onNodeWithTag("command_palette_row_person:7").assertExists()
        onAllNodesWithTag("command_palette_person_avatar", useUnmergedTree = true).assertCountEquals(2)
        // ⌘C copies the name.
        onNodeWithText("Copy name").assertExists()
        onNodeWithTag("command_palette_field").performKeyInput { withKeyDown(Key.MetaLeft) { pressKey(Key.C) } }
        mainClock.advanceTimeBy(300)
        assertEquals(listOf("Keanu Reeves"), copied)
        key(Key.Enter)
        assertEquals(listOf<PaletteTarget>(PaletteTarget.Person(keanu)), ran)
        assertEquals("person:6384", picked.single().key)
        assertFalse(state.isOpen)
    }

    /**
     * A person who arrives after the titles becomes the Top hit above them. The list then kept its
     * place on the old first row, so the "Top hit" heading sat half cut off (owner, 6 Dec 2026).
     */
    @Test fun aLateTopHitKeepsItsHeadingInView() = runDesktopComposeUiTest(width = 1360, height = 520) {
        titleAnswer = { (1..6).map { title("Braveheart $it", "199$it") } }
        peopleAnswer = { listOf(SearchPerson(tmdbId = 2461, name = "Mel Gibson", department = "Acting")) }
        showPalette()
        onNodeWithTag("command_palette_field").performTextInput("mel gibson")
        settle()
        onNodeWithTag("command_palette_row_person:2461").assertIsSelected()
        val listTop = onNodeWithTag("command_palette_results").getUnclippedBoundsInRoot().top
        val headingTop = onNodeWithText("Top hit").getUnclippedBoundsInRoot().top
        assertTrue(headingTop >= listTop, "Top hit heading is cut off above the list: $headingTop < $listTop")
    }

    @Test fun theMoviesScopeShowsNoPeople() = runDesktopComposeUiTest(width = 1360, height = 850) {
        titleAnswer = { listOf(title("Keanu", "2016")) }
        peopleAnswer = { listOf(SearchPerson(tmdbId = 6384, name = "Keanu Reeves")) }
        showPalette()
        key(Key.DirectionRight)
        onNodeWithTag("command_palette_field").performTextInput("keanu")
        settle()
        onNodeWithText("Keanu").assertExists()
        onNodeWithText("People").assertDoesNotExist()
        onNodeWithTag("command_palette_row_person:6384").assertDoesNotExist()
    }

    private fun SkikoComposeUiTest.assertValue(key: String, text: String) {
        onNode(hasTestTag("command_palette_value_setting:$key") and hasAnyDescendant(hasText(text)), useUnmergedTree = true).assertExists()
    }

    private fun SkikoComposeUiTest.commandEnter() {
        onNodeWithTag("command_palette_field").performKeyInput { withKeyDown(Key.MetaLeft) { pressKey(Key.Enter) } }
        settle()
    }

    @Test fun settingRowsShowTheirValueAndCommandEnterChangesItWithoutClosing() = runDesktopComposeUiTest(width = 1360, height = 850) {
        var amoled by mutableStateOf(false)
        var style by mutableStateOf("Card")
        var language by mutableStateOf("lt")
        val styles = listOf("Card", "Wide", "Poster")
        val page = PaletteTarget.Setting(SettingsSearchTarget.Page(SettingsPage.Layout))
        liveSettings = {
            listOf(
                PaletteItem("setting:amoled", "Pure black", PaletteGroup.Settings, page, "Look › Appearance"),
                PaletteItem("setting:cw-style", "Pure card style", PaletteGroup.Settings, page, "Look › Home"),
                PaletteItem("setting:language", "Pure language", PaletteGroup.Settings, page, "Look › Appearance"),
            ).withSettingValues(
                mapOf(
                    "amoled" to OverviewKeyedControl(OverviewControl.Toggle(amoled) { amoled = it }),
                    "cw-style" to OverviewKeyedControl(OverviewControl.Choice(styles, style, styles.associateWith { it }) { style = it }),
                    "language" to OverviewKeyedControl(
                        OverviewControl.Menu("Lithuanian", listOf(RedesignMenuOption("en", "English"), RedesignMenuOption("lt", "Lithuanian")), language) { language = it },
                    ),
                ),
                hiddenKeys = emptySet(), on = "On", off = "Off",
            )
        }
        showPalette()
        onNodeWithTag("command_palette_field").performTextInput("pure")
        settle()
        onNodeWithTag("command_palette_row_setting:amoled").assertIsSelected()
        assertValue("amoled", "Off")
        assertValue("cw-style", "Card")
        assertValue("language", "Lithuanian")
        onNodeWithTag("command_palette_change_hint", useUnmergedTree = true).assertExists()

        // ⌘↵ flips the switch: the palette stays open on the same query and row, nothing is run or kept.
        commandEnter()
        assertTrue(amoled)
        assertValue("amoled", "On")
        assertTrue(state.isOpen)
        onNodeWithTag("command_palette_field").assertTextEquals("pure")
        onNodeWithTag("command_palette_row_setting:amoled").assertIsSelected()
        assertTrue(ran.isEmpty())
        assertTrue(picked.isEmpty())

        // A choice steps to the next option, with ⌘↵ or a click on its value.
        key(Key.DirectionDown)
        onNodeWithTag("command_palette_row_setting:cw-style").assertIsSelected()
        commandEnter()
        assertEquals("Wide", style)
        assertValue("cw-style", "Wide")

        // A menu only shows its value: ⌘↵ changes nothing and the footer offers no change.
        key(Key.DirectionDown)
        onNodeWithTag("command_palette_row_setting:language").assertIsSelected()
        onNodeWithTag("command_palette_change_hint", useUnmergedTree = true).assertDoesNotExist()
        commandEnter()
        assertEquals("lt", language)
        assertTrue(state.isOpen)

        // A click on a choice's value steps it too, without opening the setting.
        onNode(hasTestTag("command_palette_value_setting:cw-style")).performClick()
        settle()
        assertEquals("Poster", style)
        assertValue("cw-style", "Poster")
        assertTrue(ran.isEmpty())
        assertTrue(state.isOpen)
        onNodeWithTag("command_palette_field").assertIsFocused()

        // ↵ still opens the setting.
        key(Key.Enter)
        assertEquals(listOf<PaletteTarget>(page), ran)
        assertFalse(state.isOpen)
    }
}
