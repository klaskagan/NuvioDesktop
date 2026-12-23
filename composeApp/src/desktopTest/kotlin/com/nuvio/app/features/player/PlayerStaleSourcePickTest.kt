package com.nuvio.app.features.player

import androidx.compose.ui.Modifier
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.servers.FakeServerProvider
import com.nuvio.app.features.servers.ServerItemRef
import com.nuvio.app.features.servers.ServerPlayback
import com.nuvio.app.features.servers.ServerPlaybackTarget
import com.nuvio.app.features.servers.installFakeServer
import com.nuvio.app.features.servers.removeFakeServer
import com.nuvio.app.features.streams.AddonStreamGroup
import com.nuvio.app.features.streams.StreamAutoPlayMode
import com.nuvio.app.features.streams.StreamItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.*

/**
 * NUVIO-BUG-156: a source that needs preparing (a media server's here; debrid and YouTube share the
 * path) must not take playback over once something else was picked.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerStaleSourcePickTest {
    private val provider = FakeServerProvider()
    private val gates = mutableMapOf<String, CompletableDeferred<Unit>>()
    private val direct = StreamItem(name = "Direct", url = "https://example.test/direct", addonName = "Addon", addonId = "addon:a")
    private val slowA = slow("a")
    private val slowB = slow("b")
    private val episode2 = MetaVideo(id = "stale:1:2", title = "Episode 2", season = 1, episode = 2)

    private fun slow(id: String) = StreamItem(name = "Slow $id", addonName = "Fake", addonId = "server:fake",
        serverTarget = ServerPlaybackTarget(ServerItemRef("cfake", id), mediaSourceId = "src-$id"))

    @BeforeTest fun setUp() {
        installFakeServer(provider)
        provider.beforePlayback = { request -> gates.getOrPut(request.target.item.itemId) { CompletableDeferred() }.await() }
    }

    @AfterTest fun tearDown() = removeFakeServer()

    private fun TestScope.runtime() = PlayerScreenRuntime(PlayerScreenArgs(
        profileId = 1, title = "Stale pick", sourceUrl = "https://example.test/current", sourceAudioUrl = null,
        sourceHeaders = emptyMap(), sourceResponseHeaders = emptyMap(), streamType = null,
        providerName = "Addon", streamTitle = "Current", streamSubtitle = null, initialBingeGroup = null,
        pauseDescription = null, onBack = {}, onOpenInExternalPlayer = null, onOpenExternalUrl = null,
        modifier = Modifier, logo = null, poster = null, background = null, seasonNumber = 1, episodeNumber = 1,
        episodeTitle = null, episodeThumbnail = null, contentType = "series", videoId = "stale:1:1",
        parentMetaId = "stale", parentMetaType = "series", providerAddonId = "addon:a",
        torrentInfoHash = null, torrentFileIdx = null, torrentFilename = null, torrentTrackers = emptyList(),
        initialPositionMs = 0L, initialProgressFraction = null,
    )).apply {
        scope = backgroundScope
        playerMetaVideos = listOf(episode2)
        playerSettingsUiState = playerSettingsUiState.copy(
            streamAutoPlayMode = StreamAutoPlayMode.MANUAL, streamReuseLastLinkEnabled = false)
        sourceStreamsState = sourceStreamsState.copy(groups = listOf(
            AddonStreamGroup(addonName = "Fixture", addonId = "fixture", streams = listOf(slowA, slowB, direct))))
        episodeStreamsRepoState = sourceStreamsState
    }

    private fun TestScope.pick(runtime: PlayerScreenRuntime, stream: StreamItem) {
        val index = runtime.sourceStreamsState.groups.single().streams.indexOf(stream)
        runtime.handlePlayerControlsEvent("selectSource", index.toDouble())
        runCurrent()
    }

    private fun TestScope.finish(id: String) {
        gates.getOrPut(id) { CompletableDeferred() }.complete(Unit)
        runCurrent()
    }

    private fun url(id: String) = "https://fake.example/$id"

    @Test fun aSlowSourcePlaysWhenNothingElseWasPicked() = runTest {
        val runtime = runtime()
        pick(runtime, slowA)
        // Looking at the episode list is not a pick.
        runtime.handlePlayerControlsEvent("backToEpisodes", 0.0)
        finish("a")
        assertEquals(url("a"), runtime.activeSourceUrl)
    }

    @Test fun aDirectSourcePickedLaterStays() = runTest {
        val runtime = runtime()
        pick(runtime, slowA)
        pick(runtime, direct)
        assertEquals(direct.url, runtime.activeSourceUrl)
        finish("a")
        assertEquals(direct.url, runtime.activeSourceUrl)
        assertFalse(ServerPlayback.isServerSource(url("a")), "the unused server session was left open")
    }

    @Test fun ofTwoSlowSourcesTheLastPickedPlaysWhateverFinishesFirst() = runTest {
        for (order in listOf(listOf("a", "b"), listOf("b", "a"))) {
            gates.clear()
            val runtime = runtime()
            pick(runtime, slowA)
            pick(runtime, slowB)
            order.forEach { finish(it) }
            assertEquals(url("b"), runtime.activeSourceUrl, "finished in order $order")
            assertTrue(ServerPlayback.isServerSource(url("b")), "the playing session was ended in order $order")
            assertFalse(ServerPlayback.isServerSource(url("a")), "the unused session stayed open in order $order")
        }
    }

    @Test fun aSourceOfThePreviousEpisodeDoesNotReplaceTheNewEpisode() = runTest {
        val runtime = runtime()
        pick(runtime, slowA)
        runtime.switchToEpisodeStream(direct, episode2)
        assertEquals(2, runtime.activeEpisodeNumber)
        finish("a")
        assertEquals(direct.url, runtime.activeSourceUrl)
    }

    @Test fun choosingTheNextEpisodeDropsASourceStillBeingPrepared() = runTest {
        val runtime = runtime()
        pick(runtime, slowA)
        runtime.handlePlayerControlsEvent("selectEpisode", 0.0)
        runCurrent()
        finish("a")
        assertEquals("https://example.test/current", runtime.activeSourceUrl)
        runtime.cancelNextEpisodeAutoPlay()
    }

    @Test fun aSlowSourceDoesNotCancelAnEpisodeSourcePickedAfterIt() = runTest {
        val runtime = runtime()
        pick(runtime, slowA)
        runtime.switchToEpisodeStream(slowB, episode2)
        runCurrent()
        finish("a")
        finish("b")
        assertEquals(url("b"), runtime.activeSourceUrl)
        assertEquals(2, runtime.activeEpisodeNumber)
    }

    @Test fun tryNextSourceReplacesAnEpisodeSourceStillBeingPrepared() = runTest {
        val runtime = runtime()
        runtime.switchToEpisodeStream(slowA, episode2)
        runCurrent()
        runtime.handlePlayerControlsEvent("tryNextSource", 1.0)
        runCurrent()
        finish("a")
        finish("b")
        assertEquals(url("b"), runtime.activeSourceUrl)
        assertEquals(1, runtime.activeEpisodeNumber)
    }
}
