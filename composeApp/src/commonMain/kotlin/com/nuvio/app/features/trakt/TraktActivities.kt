package com.nuvio.app.features.trakt

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val LAST_ACTIVITIES_URL = "https://api.trakt.tv/sync/last_activities"
private const val ACTIVITIES_SHARE_WINDOW_MS = 5_000L

/**
 * How long an unchanged `last_activities` answer is trusted. Some changes never move the user's own
 * activity times (someone else edits a liked list, a smart list's results shift), so a snapshot
 * older than this is downloaded again.
 */
internal const val TRAKT_UNCHANGED_SNAPSHOT_MAX_AGE_MS = 30L * 60L * 1_000L

/** A slow answer must not hold up the refresh that asked. */
internal const val TRAKT_ACTIVITY_CHECK_TIMEOUT_MS = 3_000L

@Serializable
internal data class TraktLastActivities(
    val movies: Media? = null,
    val episodes: Media? = null,
    val shows: Media? = null,
    val lists: Lists? = null,
    val watchlist: Updated? = null,
    val collaborations: Updated? = null,
) {
    @Serializable
    data class Media(
        @SerialName("watched_at") val watchedAt: String? = null,
        @SerialName("paused_at") val pausedAt: String? = null,
        @SerialName("watchlisted_at") val watchlistedAt: String? = null,
        @SerialName("hidden_at") val hiddenAt: String? = null,
        @SerialName("dropped_at") val droppedAt: String? = null,
    )

    @Serializable
    data class Lists(
        @SerialName("liked_at") val likedAt: String? = null,
        @SerialName("updated_at") val updatedAt: String? = null,
    )

    @Serializable
    data class Updated(@SerialName("updated_at") val updatedAt: String? = null)

    /** Watched films and episodes. */
    val watchedFingerprint: String?
        get() = fingerprint(movies?.watchedAt, episodes?.watchedAt)

    val episodeFingerprint: String?
        get() = fingerprint(episodes?.pausedAt, episodes?.watchedAt)

    /** Everything the progress snapshot is built from: playback, history, and hidden or dropped shows. */
    val progressFingerprint: String?
        get() = fingerprint(
            movies?.pausedAt,
            movies?.watchedAt,
            episodes?.pausedAt,
            episodes?.watchedAt,
            shows?.hiddenAt,
            shows?.droppedAt,
        )

    /** The watchlist and the user's own, shared and liked lists. */
    val libraryFingerprint: String?
        get() = fingerprint(
            movies?.watchlistedAt,
            shows?.watchlistedAt,
            watchlist?.updatedAt,
            lists?.updatedAt,
            lists?.likedAt,
            collaborations?.updatedAt,
        )

    /** Null when Trakt sent none of the times, so an empty answer never counts as "unchanged". */
    private fun fingerprint(vararg times: String?): String? =
        times.takeIf { values -> values.any { it != null } }?.joinToString("|") { it.orEmpty() }
}

/**
 * One small `last_activities` request answers "has anything changed?" for progress, watched history
 * and the library. They ask at the same moment (a return to the window), so callers within a few
 * seconds share one answer, failures included.
 *
 * Whoever downloads on the strength of an answer must read it before the download and store its
 * fingerprint only after the download worked. A change made in between then still counts as new.
 */
internal class TraktActivitiesReader(
    private val nowEpochMs: () -> Long = TraktPlatformClock::nowEpochMs,
    /** Watched history moved: snapshots downloaded before now may miss it. */
    private val onWatchedChanged: () -> Unit = {},
) {
    private class Answer(
        val account: String?,
        val readAtEpochMs: Long,
        val result: Result<TraktLastActivities>,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var lastAnswer: Answer? = null
    private var lastWatched: Pair<String?, String?>? = null

    /** Throws when Trakt can't be asked or the answer can't be read. */
    suspend fun read(
        headers: Map<String, String>,
        requestText: suspend (url: String) -> String,
    ): TraktLastActivities = mutex.withLock {
        val account = headers["Authorization"]
        lastAnswer
            ?.takeIf { it.account == account && nowEpochMs() - it.readAtEpochMs in 0..ACTIVITIES_SHARE_WINDOW_MS }
            ?.let { return@withLock it.result.getOrThrow() }

        val readAt = nowEpochMs()
        val result = try {
            Result.success(json.decodeFromString<TraktLastActivities>(requestText(LAST_ACTIVITIES_URL)))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            Result.failure(error)
        }
        lastAnswer = Answer(account, readAt, result)
        result.getOrNull()?.let { activities ->
            val watched = account to activities.watchedFingerprint
            if (watched != lastWatched) {
                lastWatched = watched
                onWatchedChanged()
            }
        }
        result.getOrThrow()
    }

    /** Forgets the shared answer after a write of our own, so the next check asks Trakt again. */
    suspend fun invalidate() = mutex.withLock { lastAnswer = null }
}

/** The app's shared reader. */
internal val traktActivities = TraktActivitiesReader(
    onWatchedChanged = TraktWatchedShowSnapshotRepository::clear,
)
