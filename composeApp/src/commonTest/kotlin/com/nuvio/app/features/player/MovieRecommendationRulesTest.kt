package com.nuvio.app.features.player

import com.nuvio.app.features.trakt.RelatedMoviePage
import com.nuvio.app.features.trakt.collectRelatedMoviePages
import kotlinx.coroutines.test.runTest
import androidx.compose.ui.Modifier
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.player.skip.NextEpisodeInfo
import com.nuvio.app.features.player.skip.SkipInterval
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.watched.WatchedUiState
import com.nuvio.app.features.watched.watchedItemKeys
import kotlin.test.*

class MovieRecommendationRulesTest {
    @Test fun endingBoundariesAndUnknownDuration() {
        val duration = 600_000L
        for ((remaining, expected) in listOf(240_001L to 0, 240_000L to 1, 30_001L to 1, 30_000L to 2, 0L to 2)) {
            assertEquals(expected, MovieRecommendationRules.stage(duration - remaining, duration, false))
        }
        assertEquals(0, MovieRecommendationRules.stage(0, 0, false))
        assertEquals(0, MovieRecommendationRules.stage(100, -1, false))
        assertEquals(3, MovieRecommendationRules.stage(0, 0, true))
    }

    @Test fun candidatesExcludeWatchedAndCurrentPreservingOrderAndLimit() {
        val items = (0..25).map { MetaPreview("tt$it", "movie", "Title $it") }
        val watched = watchedItemKeys("movie", "tt1").toSet()
        assertEquals((2..21).map { "tt$it" }, MovieRecommendationRules.candidates(items, "tt0", watched).map { it.id })
        assertTrue(MovieRecommendationRules.candidates(items.take(1), "tt0", emptySet()).isEmpty())
        assertEquals(1, MovieRecommendationRules.candidates(listOf(items[1], items[1]), "tt0", emptySet()).size)
    }

    /**
     * More like this showed fully watched series with their ✓ while "Unwatched only" was on: the
     * filter read only watched keys, the poster ✓ also counts fully watched series.
     */
    @Test fun fullyWatchedSeriesAreFilteredLikeThePosterCheckmark() {
        val items = listOf(MetaPreview("tt1", "series", "Done"), MetaPreview("tt2", "series", "Open"))
        val fullyWatched = watchedItemKeys("series", "tt1").toSet()
        assertEquals(listOf("tt2"), MovieRecommendationRules.candidates(items, "tt0", emptySet(), type = "series", fullyWatchedSeriesKeys = fullyWatched).map { it.id })
        assertEquals(listOf("tt1", "tt2"), MovieRecommendationRules.candidates(items, "tt0", emptySet(), type = "series", fullyWatchedSeriesKeys = fullyWatched, includeWatched = true).map { it.id })
        assertTrue(MovieRecommendationRules.isWatched(items[0], emptySet(), fullyWatched))
    }

    @Test fun readsAllReportedTraktPagesBeforeSelectingUnwatched() = runTest {
        val items = (1..120).map { MetaPreview("tt$it", "movie", "Title $it") }
        val watched = (1..16).flatMap { watchedItemKeys("movie", "tt$it") }.toSet()
        val requested = mutableListOf<Int>()
        val result = collectRelatedMoviePages { page ->
            requested += page
            RelatedMoviePage(items.drop((page - 1) * 20).take(20), 6)
        }
        assertEquals((1..6).toList(), requested)
        assertEquals((17..36).map { "tt$it" }, MovieRecommendationRules.candidates(result, "current", watched).map { it.id })
    }

    @Test fun repeatedPagesAndFailuresKeepEarlierResultsAndWatchedAliasesAreExcluded() = runTest {
        val related = (1..20).map { MetaPreview("tt$it", "movie", "Title $it", alternateIds = setOf("tmdb:$it")) }
        val watched = (1..20).flatMap { watchedItemKeys("movie", "tmdb:$it") }.toSet()
        val additional = listOf(1, 21, 22).map { MetaPreview("tmdb:$it", "movie", "Discovery $it") }
        for (repeatPage in listOf(false, true)) {
            val requested = mutableListOf<Int>()
            val results = collectRelatedMoviePages { page ->
                requested += page
                if (page == 1 || repeatPage) RelatedMoviePage(related, 5) else null
            }
            assertEquals(listOf(1, 2), requested)
            val selected = MovieRecommendationRules.candidates(results + additional, "tt100", watched, setOf("tmdb:22"))
            assertEquals(listOf("tmdb:21"), selected.map { it.id })
        }
    }

    @Test fun tmdbPagesFillQuotaAfterTraktAndExcludeWatchedAndDuplicateIds() = runTest {
        val trakt = (1..8).map {
            MetaPreview("tt$it", "movie", "Trakt $it", alternateIds = setOf("tmdb:$it"))
        }
        val watched = (9..20).flatMap { watchedItemKeys("movie", "tmdb:$it") }.toSet()
        fun selected(items: List<MetaPreview>) =
            MovieRecommendationRules.candidates(items, "tmdb:21", watched)
        val requested = mutableListOf<Int>()
        val combined = MovieRecommendationRules.appendFallbackPages(trakt, { selected(it).size == 20 }) { page ->
            requested += page
            ((page - 1) * 20 + 1..page * 20).map {
                MetaPreview("tmdb:$it", "movie", "TMDB $it")
            } to 23
        }
        assertEquals(listOf(1, 2), requested)
        assertEquals(trakt.map { it.id } + (22..33).map { "tmdb:$it" }, selected(combined).map { it.id })
        assertEquals(trakt, MovieRecommendationRules.appendFallbackPages(trakt, { false }) { null })
    }

    @Test fun runtimeUsesCurrentMetadataSettingNavigationAndSnapshot() {
        val runtime = runtime()
        assertEquals(1, runtime.movieRecommendationStage)
        runtime.playerSettingsUiState = runtime.playerSettingsUiState.copy(movieRecommendationsEnabled = false)
        assertTrue(runtime.movieRecommendationCandidates.isEmpty())
        runtime.playerSettingsUiState = runtime.playerSettingsUiState.copy(movieRecommendationsEnabled = true)
        runtime.args = runtime.args.copy(onOpenMetaDetails = null)
        assertTrue(runtime.movieRecommendationCandidates.isEmpty())
        runtime.args = runtime.args.copy(onOpenMetaDetails = {})
        runtime.playerMeta = runtime.playerMeta!!.copy(id = "old-movie")
        assertTrue(runtime.movieRecommendationCandidates.isEmpty())
        runtime.playerMeta = null
        assertEquals(0, runtime.movieRecommendationStage)
        runtime.playerMeta = MetaDetails("tt1234567", "movie", "Current", moreLikeThis = listOf(MetaPreview("tt2", "movie", "Next")))
        assertEquals(1, runtime.movieRecommendationStage)
        runtime.watchedUiState = WatchedUiState(watchedKeys = watchedItemKeys("movie", "tt2").toSet())
        assertEquals(0, runtime.movieRecommendationStage)
        runtime.watchedUiState = WatchedUiState()
        runtime.activeSourceUrl = "https://example.com/new.mp4"
        assertEquals(0, runtime.movieRecommendationStage)
        runtime.args = runtime.args.copy(parentMetaType = "series", contentType = "series")
        assertTrue(runtime.movieRecommendationCandidates.isEmpty())
    }

    @Test fun dismissAndOpenRejectEventsFromPreviousPlayback() {
        val runtime = runtime()
        val session = runtime.movieRecommendationSessionKey
        runtime.handlePlayerControlsEvent("dismissMovieRecommendations:$session", 0.0)
        assertTrue(runtime.movieRecommendationsDismissed)
        runtime.playbackSnapshot = runtime.playbackSnapshot.copy(positionMs = 580_000L)
        assertEquals(2, runtime.movieRecommendationStage)
        runtime.syncMovieRecommendationDismissal()
        assertTrue(runtime.movieRecommendationsDismissed)
        runtime.args = runtime.args.copy(launchId = 2)
        runtime.movieRecommendationsDismissed = false
        runtime.handlePlayerControlsEvent("dismissMovieRecommendations:$session", 0.0)
        assertFalse(runtime.movieRecommendationsDismissed)
        var backedOut = false
        runtime.args = runtime.args.copy(onBack = { backedOut = true })
        runtime.handlePlayerControlsEvent("openMovieRecommendation:$session:movie:tt2", 0.0)
        assertFalse(backedOut)
    }

    @Test fun seekingBackAndNewPlaybackResetDismissal() {
        val runtime = runtime()
        runtime.handlePlayerControlsEvent("dismissMovieRecommendations:${runtime.movieRecommendationSessionKey}", 0.0)
        runtime.playbackSnapshot = runtime.playbackSnapshot.copy(positionMs = 300_000L)
        runtime.syncMovieRecommendationDismissal()
        assertFalse(runtime.movieRecommendationsDismissed)
        runtime.playbackSnapshot = runtime.playbackSnapshot.copy(positionMs = 400_000L)
        runtime.handlePlayerControlsEvent("dismissMovieRecommendations:${runtime.movieRecommendationSessionKey}", 0.0)
        assertTrue(runtime.movieRecommendationsDismissed)
        runtime.activeSourceUrl = "https://example.com/new-source.mp4"
        runtime.syncMovieRecommendationDismissal()
        assertFalse(runtime.movieRecommendationsDismissed)
    }

    @Test fun introDbStartsAtCreditsEvenWhenEarlierOrLaterThanFourMinutes() {
        val mode = MovieRecommendationTiming.INTRODB
        assertEquals(0, MovieRecommendationRules.stage(349_999, 600_000, false, mode, 350_000))
        assertEquals(0, MovieRecommendationRules.stage(354_999, 600_000, false, mode, 350_000))
        assertEquals(1, MovieRecommendationRules.stage(355_000, 600_000, false, mode, 350_000))
        assertEquals(0, MovieRecommendationRules.stage(500_000, 600_000, false, mode, 550_000))
        assertEquals(1, MovieRecommendationRules.stage(555_000, 600_000, false, mode, 550_000))
        assertEquals(2, MovieRecommendationRules.stage(570_000, 600_000, false, mode, 550_000))
        assertEquals(3, MovieRecommendationRules.stage(0, 0, true, mode, null))
    }

    @Test fun explicitFourMinutesAndMissingOrInvalidApiDataKeepOriginalBehavior() {
        assertEquals(1, MovieRecommendationRules.stage(360_000, 600_000, false, MovieRecommendationTiming.FINAL_FOUR_MINUTES, 550_000))
        for (start in listOf(null, -1L, 600_000L, 700_000L)) {
            assertEquals(1, MovieRecommendationRules.stage(360_000, 600_000, false, MovieRecommendationTiming.INTRODB, start))
        }
    }

    @Test fun apiLookupDoesNotFlashFourMinuteCardWhilePending() {
        val runtime = runtime()
        runtime.movieRecommendationCreditsLoaded = false
        assertEquals(0, runtime.movieRecommendationStage)
        runtime.playerSettingsUiState = runtime.playerSettingsUiState.copy(movieRecommendationTiming = MovieRecommendationTiming.FINAL_FOUR_MINUTES)
        assertEquals(1, runtime.movieRecommendationStage)
        runtime.playerSettingsUiState = runtime.playerSettingsUiState.copy(movieRecommendationTiming = MovieRecommendationTiming.INTRODB)
        runtime.movieRecommendationCreditsLoaded = true
        runtime.movieRecommendationCreditsStartMs = 550_000
        assertEquals(0, runtime.movieRecommendationStage)
        runtime.playbackSnapshot = runtime.playbackSnapshot.copy(positionMs = 555_000)
        assertEquals(1, runtime.movieRecommendationStage)
        runtime.args = runtime.args.copy(launchId = 5)
        assertEquals(0, runtime.movieRecommendationStage)
    }

    @Test fun durationAndTimingChangesCannotReuseEarlierLookupReadiness() {
        val runtime = runtime()
        assertEquals(1, runtime.movieRecommendationStage)
        runtime.playbackSnapshot = runtime.playbackSnapshot.copy(durationMs = 601_000)
        assertEquals(0, runtime.movieRecommendationStage)
        runtime.movieRecommendationCreditsRequest = runtime.movieRecommendationLookupKey
        assertEquals(1, runtime.movieRecommendationStage)
        runtime.playerSettingsUiState = runtime.playerSettingsUiState.copy(movieRecommendationTiming = MovieRecommendationTiming.FINAL_FOUR_MINUTES)
        runtime.movieRecommendationCreditsRequest = runtime.movieRecommendationLookupKey
        assertEquals(1, runtime.movieRecommendationStage)
        runtime.playerSettingsUiState = runtime.playerSettingsUiState.copy(movieRecommendationTiming = MovieRecommendationTiming.INTRODB)
        assertEquals(0, runtime.movieRecommendationStage)
    }

    /** VisionQuest: the user finished the last episode and got no suggestions (movies only). */
    @Test fun aSeriesFinaleShowsTheShowsOwnMoreLikeThis() {
        val runtime = seriesRuntime(episode = 3)
        assertEquals("series", runtime.endRecommendationType)
        assertEquals(listOf("tt-similar"), runtime.movieRecommendationCandidates.map { it.id })
        assertEquals(1, runtime.movieRecommendationStage)
    }

    @Test fun aMidSeasonEpisodeKeepsUpNextAndShowsNoShelf() {
        val runtime = seriesRuntime(episode = 2)
        assertNull(runtime.endRecommendationType)
        assertTrue(runtime.movieRecommendationCandidates.isEmpty())
        assertEquals(0, runtime.movieRecommendationStage)
    }

    @Test fun anUnairedNextEpisodeCountsAsTheLastOne() {
        val runtime = seriesRuntime(episode = 3, upcoming = "2999-01-01")
        assertEquals("series", runtime.endRecommendationType)
        assertEquals(1, runtime.movieRecommendationStage)
        runtime.playerMetaVideos = episodes(upcoming = "2000-01-01")
        assertNull(runtime.endRecommendationType)
    }

    @Test fun anAiredUpNextPickAndAnUnknownEpisodeListShowNoShelf() {
        val runtime = seriesRuntime(episode = 3)
        // Shuffle picks an aired episode even after the last one.
        runtime.nextEpisodeInfo = NextEpisodeInfo("ep1", 1, 1, "One", null, null, null, hasAired = true, isWatched = false, unairedMessage = null)
        assertTrue(runtime.movieRecommendationCandidates.isEmpty())
        runtime.nextEpisodeInfo = null
        runtime.playerMetaVideos = emptyList()
        assertTrue(runtime.movieRecommendationCandidates.isEmpty())
    }

    @Test fun seriesSuggestionsAreSeriesAndDropFinishedShows() {
        val runtime = seriesRuntime(episode = 3)
        runtime.fullyWatchedSeriesKeys = watchedItemKeys("series", "tt-similar").toSet()
        assertTrue(runtime.movieRecommendationCandidates.isEmpty())
    }

    @Test fun episodeTimingUsesTheOutroSegmentThenTheFinalFourMinutes() {
        val runtime = seriesRuntime(episode = 3)
        runtime.skipIntervals = listOf(
            SkipInterval(60.0, 90.0, "intro", "introdb"),
            SkipInterval(500.0, 590.0, "outro", "introdb"),
        )
        assertEquals(500_000L, runtime.endRecommendationCreditsStartMs)
        assertEquals(0, runtime.movieRecommendationStage)
        runtime.playbackSnapshot = runtime.playbackSnapshot.copy(positionMs = 505_000L)
        assertEquals(1, runtime.movieRecommendationStage)
        runtime.skipIntervals = emptyList()
        runtime.playbackSnapshot = runtime.playbackSnapshot.copy(positionMs = 359_999L)
        assertEquals(0, runtime.movieRecommendationStage)
        runtime.playbackSnapshot = runtime.playbackSnapshot.copy(positionMs = 360_000L)
        assertEquals(1, runtime.movieRecommendationStage)
    }

    /** The post-credits scene is a marked segment, or a tail of more than 5 s after the last outro. */
    @Test fun thePostCreditsSceneIsTheMarkedSegmentOrTheTailAfterTheCredits() {
        val outro = SkipInterval(400.0, 500.0, "outro", "introdb")
        assertEquals(500_000L, PlayerNextEpisodeRulesPostCredits(listOf(outro), 600_000L))
        assertNull(PlayerNextEpisodeRulesPostCredits(listOf(SkipInterval(400.0, 597.0, "outro", "introdb")), 600_000L))
        val marked = SkipInterval(540.0, 580.0, "post-credits", "introdb")
        assertEquals(540_000L, PlayerNextEpisodeRulesPostCredits(listOf(outro, marked), 600_000L))
        assertNull(PlayerNextEpisodeRulesPostCredits(listOf(SkipInterval(60.0, 90.0, "intro", "introdb")), 600_000L))
        assertFalse(MovieRecommendationRules.isInPostCreditsScene(499_999L, 600_000L, false, listOf(outro)))
        assertTrue(MovieRecommendationRules.isInPostCreditsScene(500_000L, 600_000L, false, listOf(outro)))
        assertFalse(MovieRecommendationRules.isInPostCreditsScene(600_000L, 600_000L, true, listOf(outro)))
    }

    /**
     * Skipping to the post-credits scene left the whole shelf over it, and Close hid it for good
     * (12 Dec 2026). The shelf now folds to its header for the scene, the user's chevron wins until
     * the next change, the end of the file opens it again, and seeking back before the credits resets it.
     */
    @Test fun theShelfFoldsForThePostCreditsSceneAndOpensAgainAtTheEnd() {
        val runtime = runtime()
        val session = runtime.movieRecommendationSessionKey
        runtime.skipIntervals = listOf(SkipInterval(400.0, 500.0, "outro", "introdb"))
        var post = false
        var ended = false
        fun sync() {
            val nowPost = MovieRecommendationRules.isInPostCreditsScene(
                runtime.playbackSnapshot.positionMs, runtime.playbackSnapshot.durationMs,
                runtime.playbackSnapshot.isEnded, runtime.skipIntervals,
            )
            val nowEnded = runtime.playbackSnapshot.isEnded
            runtime.syncMovieRecommendationCollapse(nowPost, post, nowEnded, ended)
            post = nowPost
            ended = nowEnded
        }
        runtime.playbackSnapshot = runtime.playbackSnapshot.copy(positionMs = 450_000L)
        sync()
        assertFalse(runtime.movieRecommendationsCollapsedNow)
        runtime.playbackSnapshot = runtime.playbackSnapshot.copy(positionMs = 505_000L)
        sync()
        assertTrue(runtime.movieRecommendationsCollapsedNow)
        runtime.handlePlayerControlsEvent("collapseMovieRecommendations:$session", 0.0)
        runtime.playbackSnapshot = runtime.playbackSnapshot.copy(positionMs = 520_000L)
        sync()
        assertFalse(runtime.movieRecommendationsCollapsedNow, "the user's chevron wins inside the scene")
        runtime.handlePlayerControlsEvent("collapseMovieRecommendations:$session", 1.0)
        assertTrue(runtime.movieRecommendationsCollapsedNow)
        runtime.playbackSnapshot = runtime.playbackSnapshot.copy(positionMs = 600_000L, isEnded = true)
        sync()
        assertFalse(runtime.movieRecommendationsCollapsedNow, "the end of the file opens the shelf")
        runtime.handlePlayerControlsEvent("collapseMovieRecommendations:$session", 1.0)
        sync()
        assertTrue(runtime.movieRecommendationsCollapsedNow, "folding it at the end stays folded")
        runtime.playbackSnapshot = runtime.playbackSnapshot.copy(positionMs = 100_000L, isEnded = false)
        sync()
        assertFalse(runtime.movieRecommendationsCollapsedNow, "before the credits it starts open again")
        runtime.args = runtime.args.copy(launchId = 2)
        runtime.handlePlayerControlsEvent("collapseMovieRecommendations:$session", 1.0)
        assertFalse(runtime.movieRecommendationsCollapsedNow, "an event from an earlier playback is ignored")
    }

    private fun PlayerNextEpisodeRulesPostCredits(intervals: List<SkipInterval>, durationMs: Long): Long? =
        com.nuvio.app.features.player.skip.PlayerNextEpisodeRules.postCreditsSceneStartMs(intervals, durationMs)

    @Test fun moviesAreUnchanged() {
        val runtime = runtime()
        assertEquals("movie", runtime.endRecommendationType)
        runtime.skipIntervals = listOf(SkipInterval(500.0, 590.0, "outro", "introdb"))
        runtime.movieRecommendationCreditsStartMs = 550_000L
        assertEquals(550_000L, runtime.endRecommendationCreditsStartMs)
    }

    private fun episodes(upcoming: String? = null) =
        (1..3).map { MetaVideo("tt-show:1:$it", "Episode $it", released = "2024-01-0$it", season = 1, episode = it) } +
            listOfNotNull(upcoming?.let { MetaVideo("tt-show:2:1", "Next season", released = it, season = 2, episode = 1) })

    private fun seriesRuntime(episode: Int, upcoming: String? = null): PlayerScreenRuntime =
        PlayerScreenRuntime(
            args().copy(
                onOpenMetaDetails = {}, contentType = "series", parentMetaType = "series", parentMetaId = "tt-show",
                videoId = "tt-show:1:$episode", seasonNumber = 1, episodeNumber = episode,
            ),
        ).apply {
            playerMeta = MetaDetails(
                "tt-show", "series", "VisionQuest",
                moreLikeThis = listOf(MetaPreview("tt-similar", "series", "Similar show"), MetaPreview("tt-film", "movie", "A film")),
            )
            playerMetaVideos = episodes(upcoming)
            playbackSnapshot = PlayerPlaybackSnapshot(positionMs = 400_000L, durationMs = 600_000L)
            playbackSnapshotKey = activePlaybackKey
            movieRecommendationCreditsRequest = movieRecommendationLookupKey
            movieRecommendationCreditsLoaded = true
        }

    private fun runtime(): PlayerScreenRuntime = PlayerScreenRuntime(args().copy(onOpenMetaDetails = {})).apply {
        playerMeta = MetaDetails("tt1234567", "movie", "Current", moreLikeThis = listOf(MetaPreview("tt2", "movie", "Next")))
        playbackSnapshot = PlayerPlaybackSnapshot(positionMs = 400_000L, durationMs = 600_000L)
        playbackSnapshotKey = activePlaybackKey
        movieRecommendationCreditsRequest = movieRecommendationLookupKey
        movieRecommendationCreditsLoaded = true
    }
    private fun args() = PlayerScreenArgs(
        profileId = 1,
        title = "Title",
        sourceUrl = "https://example.com/video.mp4",
        sourceAudioUrl = null,
        sourceHeaders = emptyMap(),
        sourceResponseHeaders = emptyMap(),
        streamType = null,
        providerName = "Provider",
        streamTitle = "Source",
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
        videoId = "tt1234567",
        parentMetaId = "tt1234567",
        parentMetaType = "movie",
        providerAddonId = null,
        torrentInfoHash = null,
        torrentFileIdx = null,
        torrentFilename = null,
        torrentTrackers = emptyList(),
        initialPositionMs = 0L,
        initialProgressFraction = null,
    )
}
