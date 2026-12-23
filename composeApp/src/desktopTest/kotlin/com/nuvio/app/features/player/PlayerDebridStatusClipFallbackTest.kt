package com.nuvio.app.features.player

import androidx.compose.ui.Modifier
import com.nuvio.app.features.streams.AddonStreamGroup
import com.nuvio.app.features.streams.StreamAutoPlayMode
import com.nuvio.app.features.streams.StreamBehaviorHints
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamsRepository
import com.nuvio.app.features.streams.StreamsUiState
import kotlinx.coroutines.test.runTest
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-122: auto source selection played a Torrentio TorBox source whose link answered with
 * the 30-second "Torrent is being downloaded to debrid" clip. Such a source is not instant, so the
 * next ready (instant) source plays instead, whatever its addon marker said.
 */
class PlayerDebridStatusClipFallbackTest {
    private val videoId = "tt4269716:1:1"
    private val addon = "Torrentio TB"

    // Shaped like Torrentio with TorBox: the picked "[TB+]" result, an uncached "[TB download]"
    // copy listed first, and further instant results. No real addon URL, account or key.
    private val picked = torrentio("[TB+] Torrentio\n1080p DV", "lostfilm", "Altered.Carbon.S01E01.WEBRip1080p.Rus.Eng.DV.LostFilm.mkv")
    private val download4k = torrentio("[TB download] Torrentio\n4k", "download4k", "Altered.Carbon.S01E01.2160p.mkv")
    private val instant4k = torrentio("[TB+] Torrentio\n4k HDR", "instant4k", "Altered.Carbon.S01E01.2160p.HDR.mkv")
    private val instant1080 = torrentio("[TB+] Torrentio\n1080p", "newstudio", "Altered.Carbon.s01e01.WEBRip.1080p.NewStudio.mkv")

    @Test
    fun autoPickedStatusClipPlaysTheNextInstantSource() = runTest {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        val runtime = runtime().apply { scope = this@runTest }
        withSources(download4k, picked, instant4k, instant1080) {
            runtime.showStatusClip()

            assertTrue(runtime.tryFallbackFromDebridStatusClip())
            runtime.sourceFallbackJob?.join()

            assertEquals(instant4k.url, runtime.activeSourceUrl)
            assertEquals(instant4k.url, runtime.autoSelectedSourceUrl)
            assertNull(runtime.errorMessage)
        }
    }

    @Test
    fun theClipStaysWhenNoOtherInstantSourceExists() = runTest {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        val runtime = runtime().apply { scope = this@runTest }
        withSources(download4k, picked) {
            runtime.showStatusClip()

            assertTrue(runtime.tryFallbackFromDebridStatusClip())
            runtime.sourceFallbackJob?.join()

            assertEquals(picked.url, runtime.activeSourceUrl)
            assertNull(runtime.errorMessage)
            // Each clip is skipped once: no search loop while it keeps playing.
            assertFalse(runtime.tryFallbackFromDebridStatusClip())
        }
    }

    /** NUVIO-BUG-156: the search for a replacement ends when the user picks a source meanwhile. */
    @Test
    fun aSourcePickedDuringTheSearchIsNotReplacedByIt() = runTest {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        val runtime = runtime().apply { scope = this@runTest }
        val direct = StreamItem(name = "Direct", url = "https://direct.example/file.mkv", addonName = "Direct", addonId = "addon:direct")
        withSources(download4k, picked, instant4k) {
            runtime.showStatusClip()
            assertTrue(runtime.tryFallbackFromDebridStatusClip())

            runtime.switchToSource(direct)
            runtime.sourceFallbackJob?.join()

            assertEquals(direct.url, runtime.activeSourceUrl)
            assertEquals("", runtime.sourceFallbackStatus)
        }
    }

    @Test
    fun aSourceTheUserPickedIsNeverReplaced() {
        val runtime = runtime(autoSelected = false)
        runtime.showStatusClip()

        assertFalse(runtime.tryFallbackFromDebridStatusClip())
    }

    @Test
    fun manualSourceSelectionModeIsUnchanged() {
        val runtime = runtime()
        runtime.playerSettingsUiState = runtime.playerSettingsUiState.copy(streamAutoPlayMode = StreamAutoPlayMode.MANUAL)
        runtime.showStatusClip()

        assertFalse(runtime.tryFallbackFromDebridStatusClip())
    }

    @Test
    fun aFullLengthEpisodeIsNotAStatusClip() {
        val runtime = runtime()
        runtime.playbackSnapshot = PlayerPlaybackSnapshot(isLoading = false, isPlaying = true, durationMs = 3_400_000L)

        assertFalse(runtime.tryFallbackFromDebridStatusClip())
    }

    @Test
    fun aShortNonDebridSourceIsLeftAlone() {
        val plain = picked.copy(name = "Trailer source")
        val runtime = runtime(stream = plain)
        runtime.showStatusClip()

        assertFalse(runtime.tryFallbackFromDebridStatusClip())
    }

    private fun PlayerScreenRuntime.showStatusClip() {
        playbackSnapshot = PlayerPlaybackSnapshot(isLoading = false, isPlaying = true, durationMs = 30_000L)
        initialLoadCompleted = true
    }

    private suspend fun withSources(vararg streams: StreamItem, block: suspend () -> Unit) {
        PlayerStreamsRepository.clearAll()
        try {
            assertTrue(PlayerStreamsRepository.primeSourcesFromSelection(
                "series", videoId, 1, 1,
                StreamsUiState(
                    requestToken = StreamsRepository.requestToken("series", videoId, 1, 1, true),
                    groups = listOf(AddonStreamGroup(addon, "addon:torrentio-tb", streams = streams.toList())),
                ),
            ))
            block()
        } finally {
            PlayerStreamsRepository.clearAll()
        }
    }

    private fun torrentio(name: String, hash: String, filename: String) = StreamItem(
        name = name,
        title = filename,
        url = "https://torrentio.example/resolve/torbox/fixture-key/$hash/null/0/$filename",
        addonName = addon,
        addonId = "addon:torrentio-tb",
        behaviorHints = StreamBehaviorHints(bingeGroup = "torrentio|$hash", filename = filename),
    )

    private fun runtime(autoSelected: Boolean = true, stream: StreamItem = picked) = PlayerScreenRuntime(PlayerScreenArgs(
        profileId = 1, title = "Altered Carbon", sourceUrl = checkNotNull(stream.url), sourceAudioUrl = null,
        sourceHeaders = emptyMap(), sourceResponseHeaders = emptyMap(), streamType = null,
        providerName = addon, streamTitle = stream.streamLabel, streamSubtitle = null, initialBingeGroup = null,
        pauseDescription = null, onBack = {}, onOpenInExternalPlayer = null, onOpenExternalUrl = null,
        modifier = Modifier, logo = null, poster = null, background = null, seasonNumber = 1, episodeNumber = 1,
        episodeTitle = "Out of the Past", episodeThumbnail = null, contentType = "series", videoId = videoId,
        parentMetaId = "tt4269716", parentMetaType = "series", providerAddonId = "addon:torrentio-tb",
        torrentInfoHash = null, torrentFileIdx = null, torrentFilename = null, torrentTrackers = emptyList(),
        initialPositionMs = 0L, initialProgressFraction = null, sourceAutoSelected = autoSelected,
        stream = stream,
    )).apply {
        playerSettingsUiState = PlayerSettingsUiState(
            streamAutoPlayMode = StreamAutoPlayMode.FIRST_STREAM,
            // Off, the default: a status clip is not instant even when failures do not fall back.
            streamAutoPlayFallbackOnFailure = false,
            streamReuseLastLinkEnabled = false,
        )
    }
}
