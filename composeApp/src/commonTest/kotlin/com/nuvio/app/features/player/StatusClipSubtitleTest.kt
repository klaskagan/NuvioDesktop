package com.nuvio.app.features.player

import androidx.compose.ui.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-13: an uncached debrid source plays a 30 s "downloading" clip that stops on its last
 * frame. A subtitle attached to it left one line frozen over the clip.
 */
class StatusClipSubtitleTest {
    private val russian = AddonSubtitle(id = "ru-1", url = "https://subs.example/ru.srt", language = "ru", display = "Russian")

    @Test
    fun preferredAddonSubtitleWaitsForTheRealFile() {
        val controller = RecordingController()
        val runtime = runtime(controller, durationMs = 30_000L)

        repeat(3) { runtime.refreshTracks() }

        assertEquals(emptyList(), controller.subtitleUris)
        assertNull(runtime.selectedAddonSubtitleId)
        assertFalse(runtime.useCustomSubtitles)

        // The same source later serves the film.
        runtime.playbackSnapshot = PlayerPlaybackSnapshot(isLoading = false, isPlaying = true, durationMs = 45 * 60_000L)
        repeat(2) { runtime.refreshTracks() }

        assertEquals(listOf(russian.url), controller.subtitleUris)
        assertTrue(runtime.useCustomSubtitles)
    }

    @Test
    fun subtitlesAttachedBeforeTheLengthWasKnownComeOffTheClip() {
        val controller = RecordingController()
        val runtime = runtime(controller, durationMs = 0L)
        // The audio preference settles on the first pass, subtitles follow on the second.
        repeat(2) { runtime.refreshTracks() }
        runtime.secondarySubtitle = SecondarySubtitleChoice.Addon(russian.copy(id = "ru-2", url = "https://subs.example/ru2.srt"))
        runtime.applySecondarySubtitle()
        assertEquals(listOf(russian.url), controller.subtitleUris)

        runtime.playbackSnapshot = PlayerPlaybackSnapshot(isLoading = false, isPlaying = true, durationMs = 30_000L)
        repeat(2) { runtime.refreshTracks() }

        assertEquals(1, controller.externalClears)
        assertNull(controller.secondary)
        assertNull(runtime.selectedAddonSubtitleId)
        assertNull(runtime.secondarySubtitle)
        assertEquals(listOf(russian.url), controller.subtitleUris)
    }

    private fun runtime(controller: RecordingController, durationMs: Long) =
        PlayerScreenRuntime(
            PlayerScreenArgs(
                profileId = 1,
                title = "Test show",
                sourceUrl = "https://example.com/video.mkv",
                sourceAudioUrl = null,
                sourceHeaders = emptyMap(),
                sourceResponseHeaders = emptyMap(),
                streamType = null,
                providerName = "Test provider",
                streamTitle = "Test stream",
                streamSubtitle = null,
                initialBingeGroup = null,
                pauseDescription = null,
                onBack = {},
                onOpenInExternalPlayer = null,
                onOpenExternalUrl = null,
                modifier = Modifier,
                logo = null,
                poster = null,
                background = null,
                seasonNumber = null,
                episodeNumber = null,
                episodeTitle = null,
                episodeThumbnail = null,
                contentType = "movie",
                videoId = "tt-status-clip-subtitle-test",
                parentMetaId = "tt-status-clip-subtitle-test",
                parentMetaType = "movie",
                providerAddonId = null,
                torrentInfoHash = null,
                torrentFileIdx = null,
                torrentFilename = null,
                torrentTrackers = emptyList(),
                initialPositionMs = 0L,
                initialProgressFraction = null,
                contentLanguage = null,
            ),
        ).apply {
            playerController = controller
            playbackSnapshot = PlayerPlaybackSnapshot(isLoading = false, isPlaying = true, durationMs = durationMs)
            playerSettingsUiState = PlayerSettingsUiState(
                preferredAudioLanguage = "en",
                preferredSubtitleLanguage = "ru",
                subtitleStyle = SubtitleStyleState.DEFAULT.copy(useForcedSubtitles = false),
            )
            addonSubtitles = listOf(russian)
            trackPreferenceRestoreApplied = true
        }

    private class RecordingController : PlayerEngineController {
        val subtitleUris = mutableListOf<String>()
        var externalClears = 0
        var secondary: SecondarySubtitleSource? = null

        override fun getAudioTracks() = listOf(AudioTrack(0, "1", "English", "eng", true))
        override fun getSubtitleTracks() = emptyList<SubtitleTrack>()
        override fun applyAudioLanguagePreferences(languages: List<String>) = Unit
        override fun selectAudioTrack(index: Int) = Unit
        override fun selectSubtitleTrack(index: Int) = Unit
        override fun setSubtitleUri(url: String) { subtitleUris += url }
        override fun clearExternalSubtitle() { externalClears++ }
        override fun clearExternalSubtitleAndSelect(trackIndex: Int) = Unit
        override fun setSecondarySubtitle(source: SecondarySubtitleSource?, onUnavailable: () -> Unit) { secondary = source }

        override fun play() = Unit
        override fun pause() = Unit
        override fun seekTo(positionMs: Long) = Unit
        override fun seekBy(offsetMs: Long) = Unit
        override fun retry() = Unit
        override fun setPlaybackSpeed(speed: Float) = Unit
    }
}
