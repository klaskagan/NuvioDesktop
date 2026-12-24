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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nuvio.app.AppEnvironment
import com.nuvio.app.AppKeyboardShortcuts
import com.nuvio.app.features.details.DesktopHeroTrailerEnd
import com.nuvio.app.features.details.MetaTrailer
import com.nuvio.app.features.details.components.DesktopHeroTrailerClock
import com.nuvio.app.features.details.components.DesktopHeroTrailerPreview
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.trailer.HeroTrailerRendition
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A feed of [count] films with one trailer each, answered at once, no network. */
internal class FakeReelsBackend(private val count: Int = 8, private val morePages: Int = 0) : TrailerReelsBackend {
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

    /** Pages 2 to [morePages] + 1 hold [count] more films each (ids page * 1000 + n); later pages are empty. */
    override suspend fun moreSources(context: ReelsSourceContext, page: Int): Map<ReelSource, List<ReelCandidate>> =
        if (page > morePages + 1) emptyMap() else mapOf(
            ReelSource.New to (1..count).map { n -> page * 1000 + n }
                .map { ReelCandidate(it, "Reel $it", ReelSource.New, trailerKey = "k$it", genreIds = listOf(18)) },
        )
}

/**
 * Stands in for the hero trailer player: ready at once. Records which reels it opened ([started]),
 * which one played with sound ([played], the reel on screen: neighbours are always muted), and how
 * many players were alive at once ([maxAlive]).
 */
internal class FakeReelPlayer : ReelPlayerFactory {
    val started = mutableListOf<String>()
    val played = mutableListOf<String>()

    /** Titles playing right now, muted or not, and each title's way to report its trailer's end. */
    val playing = mutableSetOf<String>()
    val end = mutableMapOf<String, (DesktopHeroTrailerEnd) -> Unit>()

    /** Turned off, a player opens but never shows a picture until it is turned on. */
    var showsPicture by androidx.compose.runtime.mutableStateOf(true)
    private val alive = mutableSetOf<Any>()
    var maxAlive = 0
        private set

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
        androidx.compose.runtime.DisposableEffect(preview.attemptIdentity) {
            val token = Any()
            alive += token
            maxAlive = maxOf(maxAlive, alive.size)
            onDispose {
                alive -= token
                playing -= preview.title
            }
        }
        val title = preview.title
        androidx.compose.runtime.SideEffect {
            end[title] = onTerminal
            if (playWhenReady) playing += title else playing -= title
        }
        LaunchedEffect(preview.attemptIdentity) {
            started += preview.title
            androidx.compose.runtime.snapshotFlow { showsPicture }.first { it }
            clock.durationMs = 150_000
            clock.positionMs = 30_000
            clock.seeker = {}
            onReady()
        }
        // Each time this player starts playing with sound (the reel on screen) counts once.
        val audible = playWhenReady && !muted
        LaunchedEffect(preview.attemptIdentity, audible) {
            if (audible) played += preview.title
        }
        return { modifier, _ -> Box(modifier.testTag("fake_player_$title")) }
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
        waitUntil(timeoutMillis = 5_000) { player.played.isNotEmpty() }
        val titles = feedTitles()
        assertEquals(listOf(titles[0]), player.played)
        onNodeWithTag("reels_counter").assertTextEquals("1")
        val openedBeforeTheRun = player.started.toList()

        mainClock.autoAdvance = false
        repeat(3) {
            runOnIdle { AppKeyboardShortcuts.handleMediaKey(Key.DirectionDown) }
            mainClock.advanceTimeBy(60)
        }
        mainClock.advanceTimeBy(2_000)
        mainClock.autoAdvance = true
        waitUntil(timeoutMillis = 5_000) { player.played.size >= 2 }
        waitForIdle()
        assertEquals(listOf(titles[0], titles[3]), player.played, "Only the reel the moves settled on plays")
        assertTrue(titles[2] !in openedBeforeTheRun && player.started.indexOf(titles[3]) < player.started.indexOf(titles[2]),
            "Reels passed during the run are opened only once it settles, after the reel it settled on")
        assertTrue(player.maxAlive <= ReelMaxDecoders, "At most ${ReelMaxDecoders} players, got ${player.maxAlive}")
        onNodeWithTag("reels_counter").assertTextEquals("4")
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
        onNodeWithTag("reels_counter").assertTextEquals("2")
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
        onNodeWithTag("reels_counter").assertTextEquals("1")
        assertEquals(1, player.played.size, "Seeking never plays another reel")
    }

    @Test
    fun theFeaturedTitlePlaysFirst() = runDesktopComposeUiTest(width = 1360, height = 850) {
        val featured = MetaPreview(id = "tmdb:5", type = "movie", name = "Reel 5")
        setContent { AppEnvironment { Screen(featured) } }
        waitUntil(timeoutMillis = 5_000) { player.started.isNotEmpty() }
        assertEquals("Reel 5", player.played.first())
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

    /**
     * The sound button keeps one colour: it was dimmed on an untouched reel, so it changed colour as the
     * pointer entered the tile, well before reaching the button (user, 12 Dec 2026).
     */
    @Test
    fun theSoundButtonKeepsItsColourWhenThePointerEntersTheReel() = runDesktopComposeUiTest(width = 1360, height = 850) {
        setContent { AppEnvironment { Screen() } }
        waitUntil(timeoutMillis = 5_000) { player.started.isNotEmpty() }
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        fun buttonBrightness(): Float {
            val pixels = onNodeWithTag("reels_mute").captureToImage().toPixelMap()
            var sum = 0f
            for (y in 0 until pixels.height) for (x in 0 until pixels.width) sum += pixels[x, y].luminance()
            return sum / (pixels.width * pixels.height) * 255f
        }
        val untouched = buttonBrightness()
        onNodeWithTag("reel_video_${feedIds().first()}").performMouseInput { moveTo(center) }
        mainClock.advanceTimeBy(500)
        waitForIdle()
        assertEquals(untouched, buttonBrightness(), 0.3f, "The pointer on the reel, away from the button")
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
        waitUntil(timeoutMillis = 5_000) { player.played.isNotEmpty() }
        waitForIdle()
        fun playTop() = onNodeWithTag("reel_play").fetchSemanticsNode().boundsInRoot.top
        val first = playTop()
        runOnIdle { AppKeyboardShortcuts.handleMediaKey(Key.DirectionDown) }
        waitUntil(timeoutMillis = 10_000) { player.played.size >= 2 }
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

    /** NUVIO-BUG-160: Reels kept playing, trailer after trailer, while the window was minimized. */
    @Test
    fun aMinimizedWindowPausesTheReelAndTheFeedStaysPut() = runDesktopComposeUiTest(width = 1360, height = 850) {
        val window = WindowLifecycle()
        setContent { AppEnvironment { window.Provide { Screen() } } }
        waitUntil(timeoutMillis = 5_000) { player.played.isNotEmpty() }
        waitForIdle()
        val titles = feedTitles()
        assertEquals(setOf(titles[0]), player.playing)

        runOnIdle { window.minimized(true) }
        waitForIdle()
        assertEquals(emptySet(), player.playing, "Nothing plays while the window is minimized")

        // The trailer reached its end just as the window went away.
        runOnIdle { player.end.getValue(titles[0])(DesktopHeroTrailerEnd.Completed) }
        mainClock.advanceTimeBy(5_000)
        waitForIdle()
        onNodeWithTag("reels_counter").assertTextEquals("1")
        assertEquals(listOf(titles[0]), player.played)

        runOnIdle { window.minimized(false) }
        waitUntil(timeoutMillis = 5_000) { player.played.size == 2 }
        waitForIdle()
        onNodeWithTag("reels_counter").assertTextEquals("2")
        assertEquals(setOf(titles[1]), player.playing)
    }

    @Test
    fun aReelPausedByHandStaysPausedAfterMinimizing() = runDesktopComposeUiTest(width = 1360, height = 850) {
        val window = WindowLifecycle()
        setContent { AppEnvironment { window.Provide { Screen() } } }
        waitUntil(timeoutMillis = 5_000) { player.played.isNotEmpty() }
        waitForIdle()
        runOnIdle { AppKeyboardShortcuts.handleMediaKey(Key.Spacebar) }
        waitForIdle()
        runOnIdle { window.minimized(true) }
        waitForIdle()
        runOnIdle { window.minimized(false) }
        waitForIdle()
        assertEquals(emptySet(), player.playing)
    }

    /** A reel that can't play counts down and moves on: not while nobody can see it. */
    @Test
    fun aBlockedReelWaitsWhileMinimized() = runDesktopComposeUiTest(width = 1360, height = 850) {
        val window = WindowLifecycle()
        setContent { AppEnvironment { window.Provide { Screen() } } }
        waitUntil(timeoutMillis = 5_000) { player.played.isNotEmpty() }
        waitForIdle()
        val titles = feedTitles()
        runOnIdle {
            window.minimized(true)
            player.end.getValue(titles[0])(DesktopHeroTrailerEnd.Failed)
        }
        mainClock.advanceTimeBy(8_000)
        waitForIdle()
        onNodeWithTag("reels_counter").assertTextEquals("1")
        runOnIdle { window.minimized(false) }
        mainClock.advanceTimeBy(8_000)
        waitForIdle()
        onNodeWithTag("reels_counter").assertTextEquals("2")
    }

    /** The countdown stood still at 5 whenever the pointer rested anywhere on the reel (user, 24 Dec 2026). */
    @Test
    fun aBlockedReelCountsDownAndMovesOnWithThePointerOnIt() = runDesktopComposeUiTest(width = 1360, height = 850) {
        setContent { AppEnvironment { Screen() } }
        waitUntil(timeoutMillis = 5_000) { player.played.isNotEmpty() }
        waitForIdle()
        val titles = feedTitles()
        onNodeWithTag("reel_video_${feedIds().first()}").performMouseInput { moveTo(center) }
        mainClock.autoAdvance = false
        runOnIdle { player.end.getValue(titles[0])(DesktopHeroTrailerEnd.Failed) }
        mainClock.advanceTimeBy(500)
        fun shown() = onNodeWithTag("reel_blocked_countdown").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString("") { it.text }
        val atFirst = shown()
        // Real timing behaviour: one number a second, then the next reel.
        mainClock.advanceTimeBy(2_000)
        assertTrue(shown() != atFirst, "The number goes down with the pointer on the reel, still \"$atFirst\"")
        onNodeWithTag("reels_counter").assertTextEquals("1")
        mainClock.advanceTimeBy(5_000)
        mainClock.autoAdvance = true
        waitForIdle()
        onNodeWithTag("reels_counter").assertTextEquals("2")
    }

    /** Minimized while a trailer still loads: it gets its first picture silently, then holds. */
    @Test
    fun aReelStillLoadingWhenMinimizedHoldsAtItsFirstPicture() = runDesktopComposeUiTest(width = 1360, height = 850) {
        val window = WindowLifecycle()
        player.showsPicture = false
        setContent { AppEnvironment { window.Provide { Screen() } } }
        waitUntil(timeoutMillis = 5_000) { player.started.isNotEmpty() }
        val titles = feedTitles()
        runOnIdle { window.minimized(true) }
        waitForIdle()
        assertTrue(titles[0] in player.playing, "The player needs to run to reach its first picture")
        val audible = player.played.size
        runOnIdle { player.showsPicture = true }
        waitUntil(timeoutMillis = 5_000) { player.playing.isEmpty() }
        assertEquals(audible, player.played.size, "No sound from a minimized window")
        runOnIdle { window.minimized(false) }
        waitUntil(timeoutMillis = 5_000) { player.playing == setOf(titles[0]) }
        onNodeWithTag("reels_counter").assertTextEquals("1")
    }

    /** The lifecycle Compose gives a desktop window: started while open, only created while minimized. */
    private class WindowLifecycle : LifecycleOwner {
        private val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = registry

        fun minimized(value: Boolean) {
            registry.currentState = if (value) Lifecycle.State.CREATED else Lifecycle.State.RESUMED
        }

        @Composable
        fun Provide(content: @Composable () -> Unit) =
            CompositionLocalProvider(LocalLifecycleOwner provides this, content = content)
    }

    private fun feedIds(): List<Int> = kotlinx.coroutines.runBlocking { TrailerReelsRepository.today().feed.map { it.tmdbId } }

    @Test
    fun twoWheelGesturesAtTheSameSpotMoveTwoReels() = runDesktopComposeUiTest(width = 1360, height = 850) {
        setContent { AppEnvironment { Screen() } }
        waitUntil(timeoutMillis = 5_000) { player.started.isNotEmpty() }
        waitForIdle()
        val count = feedTitles().size
        // The pointer rests over the video and never moves between the two gestures.
        val spot = androidx.compose.ui.geometry.Offset(400f, 300f)
        onNodeWithTag("reels_screen").performMouseInput { moveTo(spot) }
        onNodeWithTag("reels_screen").performMouseInput { repeat(4) { scroll(1f, ScrollWheel.Vertical) } }
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        onNodeWithTag("reels_counter").assertTextEquals("2")
        onNodeWithTag("reels_screen").performMouseInput { repeat(4) { scroll(1f, ScrollWheel.Vertical) } }
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        onNodeWithTag("reels_counter").assertTextEquals("3")
    }

    @Test
    fun aClickOnTheSeekBarJumpsThere() = runDesktopComposeUiTest(width = 1360, height = 850) {
        setContent { AppEnvironment { Screen() } }
        waitUntil(timeoutMillis = 5_000) { player.played.isNotEmpty() }
        waitForIdle()
        onNodeWithTag("reel_position").assertTextEquals("0:30")
        onNodeWithTag("reel_seek").performMouseInput { click(center) }
        waitForIdle()
        onNodeWithTag("reel_position").assertTextEquals("1:15")
    }

    @Test
    fun theWheelOverALongOverviewScrollsItAndKeepsTheReel() = runDesktopComposeUiTest(width = 1360, height = 850) {
        val long = List(60) { "A long overview sentence that goes on." }.joinToString(" ")
        TrailerReelsRepository.backendOverride = object : TrailerReelsBackend by backend {
            override suspend fun sources(context: ReelsSourceContext) = mapOf(
                ReelSource.New to (1..4).map { ReelCandidate(it, "Reel $it", ReelSource.New, trailerKey = "k$it", overview = long) },
            )
        }
        setContent { AppEnvironment { Screen() } }
        waitUntil(timeoutMillis = 5_000) { player.played.isNotEmpty() }
        waitForIdle()
        val count = feedTitles().size
        fun scrolled() = onNodeWithTag("reel_rail_scroll").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange].value()
        assertEquals(0f, scrolled())
        onNodeWithTag("reel_rail_scroll").performMouseInput { moveTo(center); repeat(3) { scroll(1f, ScrollWheel.Vertical) } }
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        assertTrue(scrolled() > 0f, "The wheel over the text scrolls the text")
        onNodeWithTag("reels_counter").assertTextEquals("1")
        // Far past its end: the text keeps the wheel, the reel stays.
        onNodeWithTag("reel_rail_scroll").performMouseInput { moveTo(center); repeat(60) { scroll(5f, ScrollWheel.Vertical) } }
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        onNodeWithTag("reels_counter").assertTextEquals("1")
        assertEquals(1, player.played.size)
    }

    @Test
    fun movesBothWaysShowPreparedFramesWithoutLoading() = runDesktopComposeUiTest(width = 1360, height = 850) {
        setContent { AppEnvironment { Screen() } }
        waitUntil(timeoutMillis = 5_000) { player.played.isNotEmpty() }
        val titles = feedTitles()
        // The next reel's player is opened (and holding its first frame) before any move.
        waitUntil(timeoutMillis = 5_000) { titles[1] in player.started }
        waitForIdle()

        fun midMove(key: Key, outgoing: String, incoming: String) {
            val opened = player.started.size
            mainClock.autoAdvance = false
            runOnIdle { AppKeyboardShortcuts.handleMediaKey(key) }
            mainClock.advanceTimeBy(ReelMoveMillis / 2L)
            // Both tiles draw their pictures halfway through, and nothing shows a loading veil.
            onNodeWithTag("fake_player_$outgoing").assertExists()
            onNodeWithTag("fake_player_$incoming").assertExists()
            assertTrue(onAllNodesWithTag("reel_loading").fetchSemanticsNodes().isEmpty(), "No loading veil over a prepared reel")
            assertEquals(opened, player.started.size, "Nothing is reopened during the move")
            mainClock.autoAdvance = true
            waitForIdle()
        }

        midMove(Key.DirectionDown, outgoing = titles[0], incoming = titles[1])
        waitUntil(timeoutMillis = 5_000) { player.played.lastOrNull() == titles[1] }
        // Back up to the reel already watched: it kept its player, so it shows at once too.
        midMove(Key.DirectionUp, outgoing = titles[1], incoming = titles[0])
        waitUntil(timeoutMillis = 5_000) { player.played.lastOrNull() == titles[0] }
        assertEquals(1, player.started.count { it == titles[0] }, "Going back reuses the reel's player")
        assertTrue(player.maxAlive <= ReelMaxDecoders)
    }
}
