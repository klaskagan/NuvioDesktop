package com.nuvio.app.features.reels

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.AppKeyboardShortcuts
import com.nuvio.app.LocalTrailerReelsLauncher
import com.nuvio.app.MainAppContent
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.HomeHeroSection
import com.nuvio.app.features.home.components.LocalHomeHeroHeightCap
import com.nuvio.app.features.settings.DesktopNavigationLayout
import com.nuvio.app.features.settings.ThemeSettingsRepository
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.getOrNull
import com.nuvio.app.core.ui.DesktopEscapeShortcut

/** How the feed is opened: the board's Trailer reels pill and ⌘K, and Back returns to the same Home tab. */
@OptIn(ExperimentalTestApi::class)
class TrailerReelsEntryTest {
    private val player = FakeReelPlayer()
    private val reelsPaletteRow = SemanticsMatcher("the palette's Trailer reels row") { node ->
        node.config.getOrNull(SemanticsProperties.TestTag)?.let { it.startsWith("command_palette_row_") && it.endsWith("reels") } == true
    }

    @Before
    fun setUp() {
        assumeTrue("Needs isolated storage: run through scripts/gradle-locked.sh", System.getProperty("nuvio.test.isolatedHome") == "true")
        TrailerReelsRepository.resetForTests()
        TrailerReelsRepository.backendOverride = FakeReelsBackend()
        TrailerReelsRepository.todayOverride = { "2026-12-12" }
    }

    @After
    fun tearDown() {
        TrailerReelsRepository.backendOverride = null
        TrailerReelsRepository.todayOverride = null
        TrailerReelsRepository.resetForTests()
    }

    @Test
    fun theBoardPillOpensTheFeedOnTheFeaturedFilm() = runDesktopComposeUiTest(width = 1360, height = 850) {
        val dune = MetaPreview(id = "tt15239678", type = "movie", name = "Dune: Part Two", description = "Paul Atreides unites with Chani.")
        val opened = mutableListOf<MetaPreview?>()
        setContent {
            AppEnvironment {
                CompositionLocalProvider(
                    LocalTrailerReelsLauncher provides { item -> opened += item },
                    LocalHomeHeroHeightCap provides 560.dp,
                ) {
                    HomeHeroSection(items = listOf(dune), modifier = Modifier.fillMaxWidth().height(560.dp), onItemClick = {})
                }
            }
        }
        waitForIdle()
        onAllNodesWithTag("home_hero_trailer_reels").onFirst().performClick()
        assertEquals(listOf<MetaPreview?>(dune), opened)
    }

    @Test
    fun thePaletteOpensTheFeedAndBackReturnsToTheSameHomeTab() = runDesktopComposeUiTest(width = 1360, height = 850) {
        ThemeSettingsRepository.ensureLoaded()
        ThemeSettingsRepository.setDesktopNavigationLayout(DesktopNavigationLayout.TopBar)
        HomeCatalogSettingsRepository.setSeasonalCollectionsEnabled(false)
        setContent {
            CompositionLocalProvider(LocalReelPlayer provides player) {
                AppEnvironment { MainAppContent(ownsAppRuntime = false, showLaunchOverlay = false) }
            }
        }
        waitForIdle()
        onNodeWithContentDescription("Movies").performClick()
        waitForIdle()
        onNodeWithContentDescription("Movies").assertIsSelected()

        runOnIdle { AppKeyboardShortcuts.toggleCommandPalette() }
        waitUntil(timeoutMillis = 10_000) { onAllNodes(reelsPaletteRow).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(reelsPaletteRow).onFirst().performClick()
        waitUntil(timeoutMillis = 10_000) { player.started.isNotEmpty() }
        onNodeWithTag("reels_screen").assertExists()

        onNodeWithTag("reels_back").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("reels_screen").fetchSemanticsNodes().isEmpty() }
        onNodeWithContentDescription("Movies").assertIsSelected()
    }

    @Test
    fun detailsAndBackReturnToTheSameReel() = runDesktopComposeUiTest(width = 1360, height = 850) {
        ThemeSettingsRepository.ensureLoaded()
        ThemeSettingsRepository.setDesktopNavigationLayout(DesktopNavigationLayout.TopBar)
        HomeCatalogSettingsRepository.setSeasonalCollectionsEnabled(false)
        setContent {
            CompositionLocalProvider(LocalReelPlayer provides player) {
                AppEnvironment { MainAppContent(ownsAppRuntime = false, showLaunchOverlay = false) }
            }
        }
        waitForIdle()
        onNodeWithContentDescription("Movies").performClick()
        waitForIdle()
        runOnIdle { AppKeyboardShortcuts.toggleCommandPalette() }
        // An earlier pick turns the Go to row into a Recent row.
        waitUntil(timeoutMillis = 10_000) { onAllNodes(reelsPaletteRow).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(reelsPaletteRow).onFirst().performClick()
        waitUntil(timeoutMillis = 10_000) { player.started.isNotEmpty() }
        val firstReel = player.started.first()

        runOnIdle { AppKeyboardShortcuts.handleMediaKey(Key.DirectionDown) }
        waitUntil(timeoutMillis = 10_000) { player.started.size >= 2 }
        waitForIdle()
        val secondReel = player.started[1]
        val counter = onNodeWithTag("reels_counter").fetchSemanticsNode().config[SemanticsProperties.Text].joinToString()
        assertTrue(counter.startsWith("2/"), counter)

        onNodeWithTag("reel_details").performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("reels_screen").fetchSemanticsNodes().isEmpty() }

        runOnIdle { checkNotNull(DesktopEscapeShortcut.onBack).invoke() }
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("reels_screen").fetchSemanticsNodes().isNotEmpty() }
        waitUntil(timeoutMillis = 10_000) { player.started.size >= 3 }
        waitForIdle()
        onNodeWithTag("reels_counter").assertTextEquals(counter)
        assertEquals(secondReel, player.started[2], "Back from Details plays the reel Details was opened from")
        assertTrue(firstReel != secondReel)
    }
}
