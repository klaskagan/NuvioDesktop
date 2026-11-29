package com.nuvio.app.features.player

import androidx.compose.ui.Modifier
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaDetailsUiState
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.player.skip.NextEpisodeInfo
import com.nuvio.app.features.streams.StreamAutoPlayMode
import com.nuvio.app.features.streams.StreamBehaviorHints
import com.nuvio.app.features.streams.StreamItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.*

/** Real click dispatcher, repositories and resolver, with embedded sources and isolated storage. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerEpisodeSelectionIntegrationTest {
    private val hd = StreamItem(name = "[TB+] 1080p", url = "https://example.test/hd", addonName = "Torrentio",
        addonId = "addon:fixture", behaviorHints = StreamBehaviorHints(bingeGroup = "hd"))
    private val uhd = hd.copy(name = "[TB+] 2160p", url = "https://example.test/uhd", behaviorHints = StreamBehaviorHints(bingeGroup = "uhd"))
    private val download = hd.copy(name = "[TB download] 1080p", url = "https://example.test/download")
    private val episodes = (2..3).map { MetaVideo(id = "episode-selection:1:$it", title = "Episode $it",
        season = 1, episode = it, streams = listOf(download, hd, uhd)) }

    @Suppress("UNCHECKED_CAST")
    private fun metaState() = MetaDetailsRepository.javaClass.getDeclaredField("_uiState")
        .apply { isAccessible = true }.get(MetaDetailsRepository) as MutableStateFlow<MetaDetailsUiState>

    private fun runtime() = PlayerScreenRuntime(PlayerScreenArgs(
        profileId = 1, title = "Episode selection fixture", sourceUrl = "https://example.test/current", sourceAudioUrl = null,
        sourceHeaders = emptyMap(), sourceResponseHeaders = emptyMap(), streamType = null,
        providerName = "Torrentio", streamTitle = "2160p", streamSubtitle = null, initialBingeGroup = "uhd",
        pauseDescription = null, onBack = {}, onOpenInExternalPlayer = null, onOpenExternalUrl = null,
        modifier = Modifier, logo = null, poster = null, background = null, seasonNumber = 1, episodeNumber = 1,
        episodeTitle = null, episodeThumbnail = null, contentType = "series", videoId = "episode-selection:1:1",
        parentMetaId = "episode-selection", parentMetaType = "series", providerAddonId = "addon:fixture",
        torrentInfoHash = null, torrentFileIdx = null, torrentFilename = null, torrentTrackers = emptyList(),
        initialPositionMs = 0L, initialProgressFraction = null,
    )).apply {
        playerMetaVideos = episodes
        playerSettingsUiState = playerSettingsUiState.copy(streamAutoPlayMode = StreamAutoPlayMode.REGEX_MATCH,
            streamAutoPlayRegex = """(1080p|full\s\*hd)""", streamAutoPlayPreferBingeGroup = true,
            streamReuseLastLinkEnabled = false)
    }

    private inline fun fixture(block: () -> Unit) {
        check(System.getProperty("nuvio.test.isolatedHome") == "true")
        val state = metaState()
        val previous = state.value
        state.value = MetaDetailsUiState(meta = MetaDetails(id = "episode-selection", type = "series",
            name = "Episode selection fixture", videos = episodes))
        try { block() } finally {
            PlayerStreamsRepository.clearEpisodeStreams()
            state.value = previous
        }
    }

    @Test fun bothEpisodeEntryPointsPlayChosenGroupImmediatelyAndFollowAManualSourceChange() = fixture {
        for (native in listOf(true, false)) runTest {
            val runtime = runtime().apply { scope = backgroundScope }
            try {
                if (native) runtime.handlePlayerControlsEvent("selectEpisode", 0.0)
                else runtime.selectEpisodeForPlayback(episodes[0])
                runCurrent()
                assertEquals(2, runtime.activeEpisodeNumber)
                assertEquals(uhd.url, runtime.activeSourceUrl)
                assertNull(runtime.nextEpisodeAutoPlayCountdown)
                assertFalse(runtime.showEpisodesPanel)
                runtime.switchToSource(hd)
                assertEquals("hd", runtime.currentStreamBingeGroup)
                if (native) runtime.handlePlayerControlsEvent("selectEpisode", 1.0)
                else runtime.selectEpisodeForPlayback(episodes[1])
                runCurrent()
                assertEquals(3, runtime.activeEpisodeNumber)
                assertEquals(hd.url, runtime.activeSourceUrl)
            } finally { runtime.cancelNextEpisodeAutoPlay() }
        }
    }

    @Test fun regexAndManualModesRetainTheirSettings() = fixture {
        for (mode in listOf(StreamAutoPlayMode.REGEX_MATCH, StreamAutoPlayMode.MANUAL)) runTest {
            val runtime = runtime().apply {
                scope = backgroundScope
                playerSettingsUiState = playerSettingsUiState.copy(streamAutoPlayMode = mode,
                    streamAutoPlayPreferBingeGroup = false, streamAutoPlayNextEpisodeEnabled = false)
            }
            try {
                runtime.handlePlayerControlsEvent("selectEpisode", 0.0)
                runCurrent()
                if (mode == StreamAutoPlayMode.MANUAL) {
                    assertEquals(1, runtime.activeEpisodeNumber)
                    assertTrue(runtime.showEpisodesPanel)
                    assertEquals(episodes[0], runtime.episodeStreamsPanelState.selectedEpisode)
                } else {
                    assertEquals(2, runtime.activeEpisodeNumber)
                    assertEquals(hd.url, runtime.activeSourceUrl)
                }
            } finally { runtime.cancelNextEpisodeAutoPlay() }
        }
    }

    @Test fun unavailableBingeGroupInManualModeShowsSourcesWhenFallbackIsOff() = fixture {
        runTest {
            val runtime = runtime().apply {
                scope = backgroundScope
                currentStreamBingeGroup = "unavailable"
                playerSettingsUiState = playerSettingsUiState.copy(streamAutoPlayMode = StreamAutoPlayMode.MANUAL,
                    streamAutoPlayNextEpisodeEnabled = true, streamAutoPlayNextEpisodeFallbackEnabled = false)
            }
            try {
                runtime.selectEpisodeForPlayback(episodes[0])
                runCurrent()
                assertEquals(1, runtime.activeEpisodeNumber)
                assertTrue(runtime.showEpisodesPanel)
            } finally { runtime.cancelNextEpisodeAutoPlay() }
        }
    }

    @Test fun onlyAutomaticNextEpisodeUsesTheThreeSecondCountdown() = fixture {
        for (automatic in listOf(true, false)) runTest {
            val runtime = runtime().apply {
                scope = backgroundScope
                nextEpisodeInfo = NextEpisodeInfo(episodes[0].id, 1, 2, "Episode 2", null, null, null, true, false, null)
            }
            try {
                runtime.playerSettingsUiState = runtime.playerSettingsUiState.copy(streamAutoPlayNextEpisodeEnabled = true)
                runtime.initialSeekApplied = true
                runtime.playbackSnapshotKey = runtime.activePlaybackKey
                runtime.playbackSnapshot = PlayerPlaybackSnapshot(isLoading = false, positionMs = 1_199_000L, durationMs = 1_200_000L)
                runtime.playNextEpisode(automatic = automatic)
                runCurrent()
                if (automatic) {
                    assertEquals(1, runtime.activeEpisodeNumber)
                    assertEquals(3, runtime.nextEpisodeAutoPlayCountdown)
                    advanceTimeBy(3000)
                    runCurrent()
                } else {
                    assertNull(runtime.nextEpisodeAutoPlayCountdown)
                }
                assertEquals(2, runtime.activeEpisodeNumber)
                assertEquals(uhd.url, runtime.activeSourceUrl)
            } finally { runtime.cancelNextEpisodeAutoPlay() }
        }
    }

    @Test fun fallbackSkipsDownloadLinksAndRespectsRegex() = fixture {
        val settings = runtime().playerSettingsUiState
        assertEquals(hd, nextSourceFallbackCandidate(
            streams = listOf(download, uhd, hd), settings = settings, triedKeys = emptySet(),
            failedAddonId = null, failedInfoHash = null, installedAddonNames = setOf("Torrentio"),
            debridEnabled = false,
        ))
    }

    @Test fun downloadedEpisodeTakesPriorityAndCancelsAnEarlierSelection() = fixture {
        runTest {
            val repository = com.nuvio.app.features.downloads.DownloadsRepository
            repository.ensureLoaded()
            @Suppress("UNCHECKED_CAST")
            val state = repository.javaClass.getDeclaredField("_uiState").apply { isAccessible = true }
                .get(repository) as MutableStateFlow<com.nuvio.app.features.downloads.DownloadsUiState>
            val previous = state.value
            val file = kotlin.io.path.createTempFile("episode-selection", ".mp4").toFile()
            val runtime = runtime().apply { scope = backgroundScope }
            try {
                runtime.selectEpisodeForPlayback(episodes[0])
                val pending = runtime.nextEpisodeAutoPlayJob!!
                state.value = com.nuvio.app.features.downloads.DownloadsUiState(items = listOf(
                    com.nuvio.app.features.downloads.DownloadItem(id = "selection-download", contentType = "series",
                        parentMetaId = "episode-selection", parentMetaType = "series", videoId = episodes[1].id,
                        title = "Fixture", seasonNumber = 1, episodeNumber = 3, streamTitle = "Downloaded",
                        providerName = "Fixture", sourceUrl = "https://example.test/downloaded",
                        localFileUri = file.toURI().toString(), fileName = file.name,
                        status = com.nuvio.app.features.downloads.DownloadStatus.Completed,
                        createdAtEpochMs = 0, updatedAtEpochMs = 0),
                ))
                runtime.selectEpisodeForPlayback(episodes[1])
                runCurrent()
                assertTrue(pending.isCancelled)
                assertEquals(3, runtime.activeEpisodeNumber)
                assertEquals(file.toURI().toString(), runtime.activeSourceUrl)
                assertNull(runtime.nextEpisodeAutoPlayJob)
            } finally {
                runtime.cancelNextEpisodeAutoPlay()
                state.value = previous
                file.delete()
            }
        }
    }

    @Test fun dismissalAndANewerClickPreventLateEpisodeSwitches() = fixture {
        runTest {
            val runtime = runtime().apply { scope = backgroundScope }
            try {
                runtime.handlePlayerControlsEvent("selectEpisode", 0.0)
                val previous = runtime.nextEpisodeAutoPlayJob!!
                runtime.handlePlayerControlsEvent("selectEpisode", 1.0)
                assertTrue(previous.isCancelled)
                runtime.handlePlayerControlsEvent("backToEpisodes", 0.0)
                runCurrent()
                assertEquals(1, runtime.activeEpisodeNumber)
                assertFalse(runtime.nextEpisodeAutoPlaySearching)
                assertNull(runtime.nextEpisodeAutoPlayJob)
            } finally { runtime.cancelNextEpisodeAutoPlay() }
        }
    }
}
