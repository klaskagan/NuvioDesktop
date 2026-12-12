package com.nuvio.app.features.reels

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.AppKeyboardShortcuts
import com.nuvio.app.features.details.DesktopHeroTrailerEnd
import com.nuvio.app.features.details.MetaTrailer
import com.nuvio.app.features.details.components.DesktopHeroTrailerClock
import com.nuvio.app.features.details.components.DesktopHeroTrailerPreview
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.trailer.HeroTrailerRendition
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A feed of [count] films with one trailer each, answered at once, no network. */
internal class FakeReelsBackend(private val count: Int = 8) : TrailerReelsBackend {
    val resolved = mutableListOf<String>()

    override suspend fun sources(context: ReelsSourceContext) = mapOf(
        ReelSource.New to (1..count).map { ReelCandidate(it, "Reel $it", ReelSource.New, trailerKey = "k$it", genreIds = listOf(18)) },
    )

    override suspend fun prepare(candidate: ReelCandidate) = PreparedReel(
        candidate,
        listOf(MetaTrailer(id = "k${candidate.tmdbId}", key = "k${candidate.tmdbId}", name = "Official trailer", site = "YouTube", type = "Trailer")),
    )

    override suspend fun resolve(trailer: MetaTrailer): List<HeroTrailerRendition> {
        synchronized(resolved) { resolved += trailer.key }
        return listOf(HeroTrailerRendition("https://example.invalid/${trailer.key}.mp4", width = 1920, height = 1080))
    }

    override suspend fun moreLike(tmdbId: Int, title: String) = emptyList<ReelCandidate>()

    override suspend fun tmdbIdOf(item: MetaPreview): Int? = item.id.removePrefix("tmdb:").toIntOrNull()
}

/** Stands in for the hero trailer player: ready at once, records which reels it started. */
internal class FakeReelPlayer : ReelPlayerFactory {
    val started = mutableListOf<String>()

    @Composable
    override fun player(
        preview: DesktopHeroTrailerPreview?,
        playWhenReady: Boolean,
        muted: Boolean,
        onReady: () -> Unit,
        onTerminal: (DesktopHeroTrailerEnd) -> Unit,
        clock: DesktopHeroTrailerClock,
    ): (@Composable (Modifier, Boolean) -> Unit)? {
        if (preview == null) return null
        LaunchedEffect(preview.attemptIdentity) {
            started += preview.title
            clock.durationMs = 150_000
            clock.positionMs = 30_000
            clock.seeker = {}
            onReady()
        }
        return { modifier, _ -> Box(modifier) }
    }
}

@OptIn(ExperimentalTestApi::class)
class TrailerReelsScreenTest {
    private val backend = FakeReelsBackend()
    private val player = FakeReelPlayer()

    @Before
    fun setUp() {
        assumeTrue("Needs isolated storage: run through scripts/gradle-locked.sh", System.getProperty("nuvio.test.isolatedHome") == "true")
        TrailerReelsRepository.resetForTests()
        TrailerReelsRepository.backendOverride = backend
        TrailerReelsRepository.todayOverride = { "2026-12-12" }
    }

    @After
    fun tearDown() {
        TrailerReelsRepository.backendOverride = null
        TrailerReelsRepository.todayOverride = null
        TrailerReelsRepository.resetForTests()
    }

    @Composable
    private fun Screen(featured: MetaPreview? = null) {
        CompositionLocalProvider(LocalReelPlayer provides player) {
            TrailerReelsScreen(featured = featured, onBack = {}, onPlay = {}, onOpenDetails = {})
        }
    }

    private fun feedTitles(): List<String> = kotlinx.coroutines.runBlocking { TrailerReelsRepository.today().feed.map { it.title } }

    @Test
    fun aFastRunOfGesturesNeverStartsTheReelsInBetween() = runDesktopComposeUiTest(width = 1360, height = 850) {
        setContent { AppEnvironment { Screen() } }
        waitUntil(timeoutMillis = 5_000) { player.started.isNotEmpty() }
        val titles = feedTitles()
        assertEquals(listOf(titles[0]), player.started)
        onNodeWithTag("reels_counter").assertTextEquals("1/${titles.size}")

        mainClock.autoAdvance = false
        repeat(3) {
            runOnIdle { AppKeyboardShortcuts.handleMediaKey(Key.DirectionDown) }
            mainClock.advanceTimeBy(60)
        }
        mainClock.advanceTimeBy(2_000)
        mainClock.autoAdvance = true
        waitUntil(timeoutMillis = 5_000) { player.started.size >= 2 }
        waitForIdle()
        assertEquals(listOf(titles[0], titles[3]), player.started, "Only the reel the moves settled on starts")
        onNodeWithTag("reels_counter").assertTextEquals("4/${titles.size}")
    }

    @Test
    fun oneWheelGestureMovesOneReelAndNothingBehindScrolls() = runDesktopComposeUiTest(width = 1360, height = 850) {
        val page = androidx.compose.foundation.ScrollState(0)
        setContent {
            AppEnvironment {
                // A page that could scroll sits behind the feed, as Home does.
                Column(Modifier.fillMaxSize().verticalScroll(page)) {
                    Box(Modifier.fillMaxWidth().height(850.dp)) { Screen() }
                    Spacer(Modifier.height(3_000.dp))
                }
            }
        }
        waitUntil(timeoutMillis = 5_000) { player.started.isNotEmpty() }
        val count = feedTitles().size
        onNodeWithTag("reels_screen").performMouseInput {
            repeat(6) { scroll(1f, ScrollWheel.Vertical) }
        }
        waitForIdle()
        onNodeWithTag("reels_counter").assertTextEquals("2/$count")
        assertEquals(0, page.value, "The feed keeps the wheel: the page behind it must not scroll")
    }

    @Test
    fun leftAndRightSeekTenSecondsAndKeepTheReel() = runDesktopComposeUiTest(width = 1360, height = 850) {
        setContent { AppEnvironment { Screen() } }
        waitUntil(timeoutMillis = 5_000) { player.started.isNotEmpty() }
        waitForIdle()
        val count = feedTitles().size
        onNodeWithTag("reel_position").assertTextEquals("0:30")
        runOnIdle { AppKeyboardShortcuts.handleMediaKey(Key.DirectionRight) }
        onNodeWithTag("reel_position").assertTextEquals("0:40")
        runOnIdle {
            AppKeyboardShortcuts.handleMediaKey(Key.DirectionLeft)
            AppKeyboardShortcuts.handleMediaKey(Key.DirectionLeft)
        }
        onNodeWithTag("reel_position").assertTextEquals("0:20")
        onNodeWithTag("reels_counter").assertTextEquals("1/$count")
        assertEquals(1, player.started.size, "Seeking never starts another reel")
    }

    @Test
    fun theFeaturedTitlePlaysFirst() = runDesktopComposeUiTest(width = 1360, height = 850) {
        val featured = MetaPreview(id = "tmdb:5", type = "movie", name = "Reel 5")
        setContent { AppEnvironment { Screen(featured) } }
        waitUntil(timeoutMillis = 5_000) { player.started.isNotEmpty() }
        assertEquals("Reel 5", player.started.first())
    }

    @Test
    fun playPauseNeverMovesTheTimeOrTheBar() = runDesktopComposeUiTest(width = 1360, height = 850) {
        setContent { AppEnvironment { Screen() } }
        waitUntil(timeoutMillis = 5_000) { player.started.isNotEmpty() }
        waitForIdle()
        fun timeX() = onNodeWithTag("reel_position").fetchSemanticsNode().boundsInRoot.left
        val playing = timeX()
        onNodeWithTag("reel_play_pause").assertExists()
        runOnIdle { AppKeyboardShortcuts.handleMediaKey(Key.Spacebar) }
        mainClock.advanceTimeBy(500)
        waitForIdle()
        assertEquals(playing, timeX(), "Paused, the play button fades in in its own slot: the time stays put")
        onNodeWithTag("reel_video_${feedIds().first()}").performMouseInput { moveTo(center) }
        mainClock.advanceTimeBy(500)
        waitForIdle()
        assertEquals(playing, timeX(), "Hovered, the time stays put")
        runOnIdle { AppKeyboardShortcuts.handleMediaKey(Key.Spacebar) }
        mainClock.advanceTimeBy(500)
        waitForIdle()
        assertEquals(playing, timeX(), "Playing again, the time stays put")
    }

    @Test
    fun theRailActionsStayPutWhateverTheTextLength() = runDesktopComposeUiTest(width = 1360, height = 850) {
        val long = List(40) { "A long overview sentence that goes on." }.joinToString(" ")
        TrailerReelsRepository.backendOverride = object : TrailerReelsBackend by backend {
            override suspend fun sources(context: ReelsSourceContext) = mapOf(
                ReelSource.New to (1..4).map {
                    ReelCandidate(it, "Reel $it", ReelSource.New, trailerKey = "k$it", genreIds = listOf(18), overview = if (it % 2 == 0) long else "Short.")
                },
            )
        }
        setContent { AppEnvironment { Screen() } }
        waitUntil(timeoutMillis = 5_000) { player.started.isNotEmpty() }
        waitForIdle()
        fun playTop() = onNodeWithTag("reel_play").fetchSemanticsNode().boundsInRoot.top
        val first = playTop()
        runOnIdle { AppKeyboardShortcuts.handleMediaKey(Key.DirectionDown) }
        waitUntil(timeoutMillis = 5_000) { player.started.size >= 2 }
        waitForIdle()
        assertEquals(first, playTop(), "Play sits in the same place for a short and a long overview")
        val text = onNodeWithTag("reel_rail_text").fetchSemanticsNode().boundsInRoot
        assertTrue(text.bottom <= playTop(), "The overview is clipped above the actions, never over them")
    }

    @Test
    fun theRailShowsEveryGenreWithoutEllipsis() = runDesktopComposeUiTest(width = 400, height = 300) {
        val item = MetaPreview(
            id = "tmdb:1", type = "movie", name = "Reel",
            genres = listOf("Adventure", "Comedy", "Family", "Fantasy", "Animation"),
        )
        setContent {
            AppEnvironment {
                Box(Modifier.width(300.dp)) {
                    com.nuvio.app.features.home.components.HomeHeroMetaRows(item, isTablet = true, showImdbRating = true, showMdbListRatings = true, allGenresOnOwnLine = true)
                }
            }
        }
        onNodeWithTag("hero_meta_genres").assertTextEquals("Adventure, Comedy, Family, Fantasy, Animation")
    }

    private fun feedIds(): List<Int> = kotlinx.coroutines.runBlocking { TrailerReelsRepository.today().feed.map { it.tmdbId } }
}
