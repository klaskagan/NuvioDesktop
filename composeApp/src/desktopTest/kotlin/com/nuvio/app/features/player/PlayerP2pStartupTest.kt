package com.nuvio.app.features.player

import androidx.compose.ui.Modifier
import com.nuvio.app.features.p2p.P2pStreamRequest
import com.nuvio.app.features.streams.AddonStreamGroup
import com.nuvio.app.features.streams.StreamAutoPlayMode
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamsRepository
import com.nuvio.app.features.streams.StreamsUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerP2pStartupTest {
    private val hash = "0123456789abcdef0123456789abcdef01234567"
    private val request = P2pStreamRequest(infoHash = hash, fileIdx = 8)

    @Test
    fun unresponsiveTorrentCancelsStartupAndReportsAnError() = runTest {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        val runtime = runtime()
        var cancelled = false
        val startup = launch {
            runtime.startP2pPlayback(request, genericUnknownLabel = "Unknown") {
                try {
                    awaitCancellation()
                } finally {
                    cancelled = true
                }
            }
        }

        advanceTimeBy(39_999)
        assertFalse(cancelled)
        assertNull(runtime.errorMessage)
        advanceTimeBy(1)
        runCurrent()

        assertTrue(startup.isCompleted)
        assertTrue(cancelled)
        assertTrue(runtime.errorMessage.orEmpty().contains("40"))
        assertNull(runtime.p2pResolvedSourceUrl)
    }

    @Test
    fun automaticTorrentUsesConfiguredTimeoutAndPreservesResumeOnFallback() = runTest {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        val runtime = runtime(autoSelected = true).apply {
            scope = this@runTest
            playerSettingsUiState = PlayerSettingsUiState(
                streamAutoPlayMode = StreamAutoPlayMode.FIRST_STREAM,
                streamAutoPlayFallbackOnFailure = true,
                streamAutoPlayFallbackStartupTimeoutSeconds = 5,
            )
        }
        val mirror = StreamItem(infoHash = hash, fileIdx = 3, addonId = "other", addonName = "Other")
        val alternate = StreamItem(url = "https://example.test/alternative", addonId = "other", addonName = "Other")
        val videoId = checkNotNull(runtime.activeVideoId)
        PlayerStreamsRepository.clearAll()
        try {
            assertTrue(PlayerStreamsRepository.primeSourcesFromSelection(
                "movie", videoId, null, null,
                StreamsUiState(
                    requestToken = StreamsRepository.requestToken("movie", videoId, manualSelection = true),
                    groups = listOf(AddonStreamGroup("other", "Other", streams = listOf(mirror, alternate))),
                ),
            ))
            launch {
                runtime.startP2pPlayback(request, genericUnknownLabel = "Unknown") { awaitCancellation() }
            }
            advanceTimeBy(4_999)
            assertEquals("torrent://$hash?index=8", runtime.activeSourceUrl)
            advanceTimeBy(1)
            runCurrent()
            runtime.sourceFallbackJob?.join()

            assertEquals(alternate.url, runtime.activeSourceUrl)
            assertEquals(alternate.url, runtime.autoSelectedSourceUrl)
            assertEquals(120_000L, runtime.activeInitialPositionMs)
            assertNull(runtime.errorMessage)
        } finally {
            PlayerStreamsRepository.clearAll()
        }
    }

    @Test
    fun leavingDuringStartupDoesNotTurnCancellationIntoAPlaybackError() = runTest {
        val runtime = runtime()
        val startup = launch {
            runtime.startP2pPlayback(request, genericUnknownLabel = "Unknown") { awaitCancellation() }
        }
        runCurrent()
        startup.cancelAndJoin()
        assertNull(runtime.errorMessage)
        assertNull(runtime.p2pResolvedSourceUrl)
    }

    @Test
    fun torrentThatStartsInTimePublishesItsRoute() = runTest {
        val runtime = runtime()
        val route = "http://127.0.0.1:1234/fixture"
        runtime.startP2pPlayback(request, genericUnknownLabel = "Unknown") { route }
        assertEquals(route, runtime.p2pResolvedSourceUrl)
        assertNull(runtime.errorMessage)
    }

    @Test
    fun fallbackSkipsOtherIndexesAndProvidersOfTheFailedTorrent() {
        val mirror = StreamItem(infoHash = hash.uppercase(), fileIdx = 3, addonId = "other", addonName = "Other")
        val usable = StreamItem(url = "https://example.test/alternative", addonId = "other", addonName = "Other")
        val tried = setOf("torrent:$hash:8")

        assertTrue(mirror.matchesFailedP2pTorrent(null, tried))
        assertFalse(usable.matchesFailedP2pTorrent(hash, tried))
        assertEquals(
            usable,
            nextSourceFallbackCandidate(
                streams = listOf(mirror, usable),
                settings = PlayerSettingsUiState(streamAutoPlayMode = StreamAutoPlayMode.FIRST_STREAM),
                triedKeys = tried,
                failedAddonId = "original",
                failedInfoHash = hash,
                installedAddonNames = emptySet(),
                debridEnabled = false,
                activeResolverProviderId = null,
                failedTorrentHash = hash,
            ),
        )
    }

    private fun runtime(autoSelected: Boolean = false) = PlayerScreenRuntime(PlayerScreenArgs(
        profileId = 1, title = "Torrent fixture", sourceUrl = "torrent://$hash?index=8", sourceAudioUrl = null,
        sourceHeaders = emptyMap(), sourceResponseHeaders = emptyMap(), streamType = null,
        providerName = "Fixture", streamTitle = "Torrent", streamSubtitle = null, initialBingeGroup = null,
        pauseDescription = null, onBack = {}, onOpenInExternalPlayer = null, onOpenExternalUrl = null,
        modifier = Modifier, logo = null, poster = null, background = null, seasonNumber = null, episodeNumber = null,
        episodeTitle = null, episodeThumbnail = null, contentType = "movie", videoId = "torrent-startup-fixture",
        parentMetaId = "torrent-startup-fixture", parentMetaType = "movie", providerAddonId = "original",
        torrentInfoHash = hash, torrentFileIdx = 8, torrentFilename = null, torrentTrackers = emptyList(),
        initialPositionMs = 120_000L, initialProgressFraction = null, sourceAutoSelected = autoSelected,
    ))
}
