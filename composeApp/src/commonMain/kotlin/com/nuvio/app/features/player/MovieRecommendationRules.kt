package com.nuvio.app.features.player

import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.details.MoreLikeThisSource
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.player.skip.PlayerNextEpisodeRules
import com.nuvio.app.features.player.skip.SkipInterval
import com.nuvio.app.features.trakt.TraktAuthRepository
import com.nuvio.app.features.trakt.TraktConnectionMode
import com.nuvio.app.features.watching.application.WatchingState

enum class MovieRecommendationTiming { INTRODB, FINAL_FOUR_MINUTES }

internal object MovieRecommendationRules {
    fun stage(
        positionMs: Long, durationMs: Long, isEnded: Boolean,
        timing: MovieRecommendationTiming = MovieRecommendationTiming.FINAL_FOUR_MINUTES,
        creditsStartMs: Long? = null,
    ): Int = when {
        isEnded -> 3
        durationMs <= 0 -> 0
        timing == MovieRecommendationTiming.INTRODB && creditsStartMs != null &&
            creditsStartMs >= 0 && creditsStartMs < durationMs && positionMs - creditsStartMs < 5_000L -> 0
        durationMs - positionMs <= 30_000L -> 2
        timing == MovieRecommendationTiming.INTRODB && creditsStartMs != null &&
            creditsStartMs >= 0 && creditsStartMs < durationMs -> 1
        durationMs - positionMs <= 240_000L -> 1
        else -> 0
    }

    const val LIMIT = 20

    /** Whether a post-credits scene is playing: the end shelf folds down to its header for it. */
    fun isInPostCreditsScene(
        positionMs: Long,
        durationMs: Long,
        isEnded: Boolean,
        skipIntervals: List<SkipInterval>,
    ): Boolean {
        if (isEnded || durationMs <= 0L) return false
        val start = PlayerNextEpisodeRules.postCreditsSceneStartMs(skipIntervals, durationMs) ?: return false
        return positionMs >= start
    }

    /**
     * A show gets the end recommendations only on its last aired episode: no next episode in order,
     * or one that has not aired yet (a finale, or caught up on a running show). Whenever an aired
     * next episode exists, Up next owns the ending. False while the episode list is unknown.
     */
    fun isLastAiredEpisode(videos: List<MetaVideo>, season: Int?, episode: Int?): Boolean {
        if (season == null || episode == null) return false
        if (videos.none { it.season == season && it.episode == episode }) return false
        val next = PlayerNextEpisodeRules.resolveNextEpisode(videos, season, episode) ?: return true
        return !PlayerNextEpisodeRules.hasEpisodeAired(next.released)
    }

    /** Where an episode's credits start: the earliest outro skip segment, or null (final four minutes). */
    fun episodeCreditsStartMs(skipIntervals: List<SkipInterval>, durationMs: Long): Long? =
        skipIntervals
            .filter { it.type in PlayerNextEpisodeRules.OUTRO_SEGMENT_TYPES && it.startTime.isFinite() && it.startTime >= 0.0 }
            .minOfOrNull { (it.startTime * 1_000.0).toLong() }
            ?.takeIf { durationMs <= 0L || it < durationMs }

    fun candidates(
        items: List<MetaPreview>,
        currentId: String,
        watchedKeys: Set<String>,
        currentAliases: Set<String> = emptySet(),
        type: String = "movie",
        /** Series counted as watched once every episode is (the same set the poster ✓ reads). */
        fullyWatchedSeriesKeys: Set<String> = emptySet(),
        /** Keep watched titles too (More like this with Unwatched only off). */
        includeWatched: Boolean = false,
        limit: Int = LIMIT,
    ): List<MetaPreview> {
        val seen = (currentAliases + currentId).toMutableSet()
        return items.asSequence()
            .filter { it.type == type }
            .filter { item ->
                val ids = item.alternateIds + item.id
                val distinct = ids.none(seen::contains)
                seen.addAll(ids)
                distinct
            }
            .filter { item -> includeWatched || !isWatched(item, watchedKeys, fullyWatchedSeriesKeys) }
            .take(limit).toList()
    }

    /** Watched under any of its ids, or a series whose every episode is watched. */
    fun isWatched(item: MetaPreview, watchedKeys: Set<String>, fullyWatchedSeriesKeys: Set<String> = emptySet()): Boolean =
        (item.alternateIds + item.id).any { id ->
            WatchingState.isPosterWatched(watchedKeys, item.copy(id = id), fullyWatchedSeriesKeys)
        }
    suspend fun appendFallbackPages(
        primary: List<MetaPreview>,
        hasEnough: (List<MetaPreview>) -> Boolean,
        loadPage: suspend (Int) -> Pair<List<MetaPreview>, Int?>?,
    ): List<MetaPreview> {
        val items = primary.toMutableList()
        val seenFallbackIds = mutableSetOf<String>()
        var page = 1
        while (!hasEnough(items)) {
            val (results, totalPages) = loadPage(page) ?: break
            val newItems = results.filter { seenFallbackIds.add(it.id) }
            if (newItems.isEmpty()) break
            items += newItems
            if (totalPages != null && page >= totalPages) break
            page++
        }
        return items
    }

}

internal val PlayerScreenRuntime.movieRecommendationSessionKey: String
    get() {
        val identity = "${args.launchId}:${profileId}:${parentMetaType}:${parentMetaId}:$activePlaybackKey"
        if (identity != movieRecommendationSessionIdentity) {
            movieRecommendationSessionIdentity = identity
            movieRecommendationSessionGeneration++
        }
        // Do not expose source URLs or credentials through WebView events and logs.
        return "$movieRecommendationRuntimeToken:$movieRecommendationSessionGeneration"
    }

/**
 * Which kind of title the end recommendations are for right now: "movie", "series" (on the show's
 * last aired episode, see [MovieRecommendationRules.isLastAiredEpisode]) or null for none.
 */
internal val PlayerScreenRuntime.endRecommendationType: String?
    get() = when {
        parentMetaType.equals("movie", true) && (contentType ?: parentMetaType).equals("movie", true) -> "movie"
        parentMetaType.equals("series", true) &&
            MovieRecommendationRules.isLastAiredEpisode(playerMetaVideos, activeSeasonNumber, activeEpisodeNumber) &&
            // Shuffle picks an aired episode even after the last one: Up next owns that ending.
            nextEpisodeInfo?.hasAired != true -> "series"
        else -> null
    }

/** Where the credits start for the INTRODB timing: IntroDB's movie credits, or the episode's outro segment. */
internal val PlayerScreenRuntime.endRecommendationCreditsStartMs: Long?
    get() = if (endRecommendationType == "series") {
        MovieRecommendationRules.episodeCreditsStartMs(skipIntervals, playbackSnapshot.durationMs)
    } else {
        movieRecommendationCreditsStartMs
    }

internal val PlayerScreenRuntime.movieRecommendationLookupKey: String
    get() = "$movieRecommendationSessionKey:${playerSettingsUiState.movieRecommendationTiming}:" +
        "${playerSettingsUiState.movieRecommendationsEnabled}:${args.onOpenMetaDetails != null}:" +
        "${contentType ?: parentMetaType}:${playbackSnapshot.durationMs / 1000}"

internal val PlayerScreenRuntime.movieRecommendationPoolKey: Pair<String, Boolean>
    get() = movieRecommendationSessionKey to
        (TraktAuthRepository.uiState.value.mode == TraktConnectionMode.CONNECTED)

internal data class MovieRecommendationPool(
    val key: Pair<String, Boolean>,
    val items: List<MetaPreview>,
    val currentAliases: Set<String>,
    val extraWatchedKeys: Set<String>,
)

internal val PlayerScreenRuntime.movieRecommendationCandidates: List<MetaPreview>
    get() {
        val type = endRecommendationType ?: return emptyList()
        if (args.onOpenMetaDetails == null || !playerSettingsUiState.movieRecommendationsEnabled) return emptyList()
        val meta = playerMeta?.takeIf { it.id == parentMetaId && it.type == parentMetaType } ?: return emptyList()
        val key = movieRecommendationPoolKey
        val pool = movieRecommendationPool?.takeIf { it.key == key }
        if (pool == null && (key.second || movieRecommendationPoolLoadingKey == key)) return emptyList()
        val items = pool?.items ?: meta.moreLikeThis
        return MovieRecommendationRules.candidates(
            movieRecommendationDroppedFilter?.visible(items) ?: items,
            parentMetaId,
            watchedUiState.watchedKeys + pool?.extraWatchedKeys.orEmpty(),
            pool?.currentAliases ?: setOfNotNull(meta.imdbId),
            type = type,
            fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
        )
    }

internal val PlayerScreenRuntime.movieRecommendationStage: Int
    get() = if (movieRecommendationCandidates.isEmpty() || playbackSnapshotKey != activePlaybackKey) 0
        else if (playerSettingsUiState.movieRecommendationTiming == MovieRecommendationTiming.INTRODB &&
            (movieRecommendationCreditsRequest != movieRecommendationLookupKey || !movieRecommendationCreditsLoaded) &&
            !playbackSnapshot.isEnded) 0
        else MovieRecommendationRules.stage(
            playbackSnapshot.positionMs, playbackSnapshot.durationMs, playbackSnapshot.isEnded,
            playerSettingsUiState.movieRecommendationTiming, endRecommendationCreditsStartMs,
        )

internal fun PlayerScreenRuntime.movieRecommendationActionKey(id: String, type: String): String =
    "$movieRecommendationSessionKey:$type:$id"

internal fun PlayerScreenRuntime.syncMovieRecommendationDismissal() {
    if (movieRecommendationSessionKey != movieRecommendationDismissedSession || movieRecommendationStage == 0) {
        movieRecommendationsDismissed = false
        movieRecommendationDismissedSession = movieRecommendationSessionKey
    }
}

/** The desktop shelf folded down to its header (post-credits scene, or the user's chevron) for this session. */
internal val PlayerScreenRuntime.movieRecommendationsCollapsedNow: Boolean
    get() = movieRecommendationCollapsedSession == movieRecommendationSessionKey && movieRecommendationsCollapsed

internal fun PlayerScreenRuntime.setMovieRecommendationsCollapsed(collapsed: Boolean) {
    movieRecommendationCollapsedSession = movieRecommendationSessionKey
    movieRecommendationsCollapsed = collapsed && movieRecommendationStage > 0
}

/**
 * Folds the shelf when a post-credits scene starts and opens it again when the file ends, each on
 * the change only, so the user's own chevron wins in between. Before the credits (stage 0) or in a
 * new session it starts open again.
 */
internal fun PlayerScreenRuntime.syncMovieRecommendationCollapse(
    inPostCredits: Boolean,
    wasInPostCredits: Boolean,
    ended: Boolean,
    wasEnded: Boolean,
) {
    when {
        movieRecommendationCollapsedSession != movieRecommendationSessionKey || movieRecommendationStage == 0 ->
            setMovieRecommendationsCollapsed(inPostCredits)
        ended && !wasEnded -> setMovieRecommendationsCollapsed(false)
        inPostCredits && !wasInPostCredits -> setMovieRecommendationsCollapsed(true)
    }
}
