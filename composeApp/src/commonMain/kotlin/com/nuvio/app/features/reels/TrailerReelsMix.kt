package com.nuvio.app.features.reels

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Trailer reels' daily mix (Home design, "Reel · playing"). Pure: the sources hand in candidates,
 * this decides what plays and in which order, so a fixed seed always gives the same feed.
 */

/** Where a reel came from. Every block of [ReelsMixQuota.blockSize] reels blends the first four. */
@Serializable
internal enum class ReelSource {
    /** Upcoming, now playing and today's trending films whose trailer was posted in the last two weeks. */
    New,

    /** TMDB recommendations for films in the recent watch history. */
    BecauseYouWatched,

    /** Films in the loaded Home rows and the Library Save list. */
    YourLists,

    /** This week's trending, outside the user's usual genres. */
    Wildcard,

    /** The featured title the feed was opened on. */
    Featured,

    /** Pulled in by watching a reel to the end, Watchlist or Play. */
    MoreLikeThis,
}

/** One film the feed may play. [trailerKey] is known only for films whose videos were already read. */
@Serializable
internal data class ReelCandidate(
    val tmdbId: Int,
    val title: String,
    val source: ReelSource,
    val genreIds: List<Int> = emptyList(),
    val backdrop: String? = null,
    val poster: String? = null,
    val overview: String? = null,
    val releaseDate: String? = null,
    val voteAverage: Double? = null,
    val voteCount: Int? = null,
    val trailerKey: String? = null,
    /** For [ReelSource.BecauseYouWatched] and [ReelSource.MoreLikeThis]: the film it is like. */
    val becauseOf: String? = null,
)

/** About 4 new, 3 because you watched, 2 from your lists and 1 wildcard in every 10 reels. */
internal object ReelsMixQuota {
    const val blockSize = 10
    val perBlock: List<Pair<ReelSource, Int>> = listOf(
        ReelSource.New to 4,
        ReelSource.BecauseYouWatched to 3,
        ReelSource.YourLists to 2,
        ReelSource.Wildcard to 1,
    )

    /** Films whose trailer is newer than this count as new. */
    const val newTrailerDays = 14
}

/** What never comes back, and what counts against similar titles. */
internal data class ReelsExclusions(
    val watchedTmdbIds: Set<Int> = emptySet(),
    /** Film → the trailer already seen as a reel. A film is skipped while that is still its trailer. */
    val seenTrailers: Map<Int, String> = emptyMap(),
    val notInterestedTmdbIds: Set<Int> = emptySet(),
    /** Genres of the titles marked Not interested, with how many such titles had each. */
    val notInterestedGenres: Map<Int, Int> = emptyMap(),
) {
    fun excludes(candidate: ReelCandidate): Boolean =
        candidate.tmdbId in watchedTmdbIds ||
            candidate.tmdbId in notInterestedTmdbIds ||
            seenTrailers[candidate.tmdbId]?.let { seen -> candidate.trailerKey == null || candidate.trailerKey == seen } == true

    /** How strongly Not interested counts against [candidate]: shared genres, weighted by how often they were rejected. */
    fun dislike(candidate: ReelCandidate): Int =
        candidate.genreIds.sumOf { notInterestedGenres[it] ?: 0 }
}

/**
 * The seed for [day] (`yyyy-MM-dd`) and [profileId]: the same all day, so a second visit continues the
 * same order, and new the next day.
 */
internal fun reelsDailySeed(day: String, profileId: Int): Long {
    var hash = 1125899906842597L
    "$day#$profileId".forEach { hash = 31 * hash + it.code }
    return hash
}

/** True when [publishedAt] (TMDB's ISO time) is within [ReelsMixQuota.newTrailerDays] of [today] (`yyyy-MM-dd`). */
internal fun isRecentTrailer(publishedAt: String?, today: String, days: Int = ReelsMixQuota.newTrailerDays): Boolean {
    val published = publishedAt?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return false
    val now = runCatching { LocalDate.parse(today) }.getOrNull() ?: return false
    return published <= now && published >= now.minus(DatePeriod(days = days))
}

/** The genres the user watches most (the wildcard avoids them): the [limit] most frequent among [seedGenres]. */
internal fun usualGenres(seedGenres: List<List<Int>>, limit: Int = 3): Set<Int> =
    seedGenres.flatten().groupingBy { it }.eachCount().entries
        .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
        .take(limit).mapTo(LinkedHashSet()) { it.key }

/**
 * Builds the day's feed. Each source is shuffled with [seed], titles that count against Not interested
 * sink to the end of their source, and blocks of [ReelsMixQuota.blockSize] take each source's quota;
 * a source that runs out leaves its places to the others, in [ReelsMixQuota.perBlock] order. A film
 * appears once, under the first source that offers it. Wildcards must avoid [usual] genres.
 */
internal fun buildReelsMix(
    candidates: Map<ReelSource, List<ReelCandidate>>,
    exclusions: ReelsExclusions,
    seed: Long,
    usual: Set<Int> = emptySet(),
    limit: Int = 60,
): List<ReelCandidate> {
    val random = Random(seed)
    val used = HashSet<Int>()
    val queues = ReelsMixQuota.perBlock.associate { (source, _) ->
        val eligible = candidates[source].orEmpty()
            .filterNot(exclusions::excludes)
            .filter { source != ReelSource.Wildcard || it.genreIds.none { genre -> genre in usual } }
            .distinctBy { it.tmdbId }
            .shuffled(random)
            // Stable: within the same dislike the shuffle decides.
            .sortedBy { exclusions.dislike(it) }
        source to ArrayDeque(eligible)
    }

    fun take(source: ReelSource): ReelCandidate? {
        val queue = queues.getValue(source)
        while (queue.isNotEmpty()) {
            val next = queue.removeFirst()
            if (used.add(next.tmdbId)) return next
        }
        return null
    }

    val feed = mutableListOf<ReelCandidate>()
    while (feed.size < limit) {
        val block = mutableListOf<ReelCandidate>()
        ReelsMixQuota.perBlock.forEach { (source, quota) ->
            repeat(quota) { take(source)?.let(block::add) }
        }
        // Sources that ran out leave their places to the others.
        while (block.size < ReelsMixQuota.blockSize) {
            val extra = ReelsMixQuota.perBlock.firstNotNullOfOrNull { (source, _) -> take(source) } ?: break
            block += extra
        }
        if (block.isEmpty()) break
        // The last block keeps its best picks when it doesn't fit whole, then is shuffled.
        feed += block.take(limit - feed.size).shuffled(random)
    }
    return feed
}

/**
 * Puts [more] (pulled in by a reel watched to the end, Watchlist or Play) into [feed] a little after
 * [position], skipping films already in the feed or excluded.
 */
internal fun insertMoreLikeThis(
    feed: List<ReelCandidate>,
    position: Int,
    more: List<ReelCandidate>,
    exclusions: ReelsExclusions,
    count: Int = 2,
): List<ReelCandidate> {
    val present = feed.mapTo(HashSet()) { it.tmdbId }
    val picks = more.asSequence()
        .filterNot(exclusions::excludes)
        .filter { present.add(it.tmdbId) }
        .sortedBy { exclusions.dislike(it) }
        .take(count)
        .toList()
    if (picks.isEmpty()) return feed
    val at = (position + 2).coerceIn(0, feed.size)
    return feed.subList(0, at) + picks + feed.subList(at, feed.size)
}
