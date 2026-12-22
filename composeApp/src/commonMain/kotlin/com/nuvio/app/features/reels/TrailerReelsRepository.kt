package com.nuvio.app.features.reels

import co.touchlab.kermit.Logger
import com.nuvio.app.core.cache.BoundedCacheMap
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaTrailer
import com.nuvio.app.features.details.rankDesktopHeroTrailers
import com.nuvio.app.features.details.youtubePlaybackUrl
import com.nuvio.app.features.home.HomeRepository
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.tmdb.TmdbMetadataService
import com.nuvio.app.features.tmdb.TmdbMovieListItem
import com.nuvio.app.features.tmdb.TmdbService
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.features.trailer.HeroTrailerRendition
import com.nuvio.app.features.trailer.TrailerPlaybackResolver
import com.nuvio.app.features.trailer.TrailerPlaybackTarget
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watched.watchedItemKeys
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import com.nuvio.app.features.details.MetaExternalRating
import com.nuvio.app.features.mdblist.MdbListMetadataService
import kotlinx.serialization.json.Json

/** A film ready to play as a reel: its trailers (best first), TMDB details and the id addons know. */
internal data class PreparedReel(
    val candidate: ReelCandidate,
    /** Ranked with `rankDesktopHeroTrailers`; the first is the reel's one trailer. */
    val trailers: List<MetaTrailer>,
    val meta: MetaDetails? = null,
    val imdbId: String? = null,
) {
    val trailer: MetaTrailer? get() = trailers.firstOrNull()

    /** The id Details, Play and the library use: IMDb when known (what addons answer), else TMDB's. */
    val contentId: String get() = imdbId ?: "tmdb:${candidate.tmdbId}"

    private fun tmdbFallbackRating(): List<MetaExternalRating> {
        if (!meta?.imdbRating.isNullOrBlank()) return emptyList()
        val average = candidate.voteAverage?.takeIf { it > 0.0 } ?: return emptyList()
        return listOf(MetaExternalRating(MdbListMetadataService.PROVIDER_TMDB, average * 10, votes = candidate.voteCount?.takeIf { it > 0 }?.toLong()))
    }

    /** The title as a Home item, for Home's meta rows, Details, Play and the library toggle. */
    fun preview(): MetaPreview = MetaPreview(
        id = contentId,
        type = "movie",
        name = meta?.name?.takeUnless { it.startsWith("TMDB ") } ?: candidate.title,
        poster = meta?.poster ?: candidate.poster,
        banner = meta?.background ?: candidate.backdrop,
        logo = meta?.logo,
        description = meta?.description ?: candidate.overview,
        releaseInfo = (meta?.releaseInfo ?: candidate.releaseDate)?.take(4),
        rawReleaseDate = candidate.releaseDate,
        // Never a TMDB score under the IMDb label: without an IMDb rating, TMDB's average shows with
        // its own TMDB label (Home's meta rows draw it through the ratings row).
        imdbRating = meta?.imdbRating,
        externalRatings = tmdbFallbackRating(),
        genres = meta?.genres.orEmpty(),
        runtime = meta?.runtime,
        ageRating = meta?.ageRating,
        alternateIds = setOf("tmdb:${candidate.tmdbId}"),
        tmdbGenreIds = candidate.genreIds,
    )
}

/** What the TMDB side of the feed does; tests hand in a fake ([TrailerReelsRepository.backendOverride]). */
internal interface TrailerReelsBackend {
    /** Candidates per source for [context]; called once a day. */
    suspend fun sources(context: ReelsSourceContext): Map<ReelSource, List<ReelCandidate>>

    /** Trailers and details for one film, or null when it can't be read. */
    suspend fun prepare(candidate: ReelCandidate): PreparedReel?

    /** The playable renditions of [trailer], as the Details hero resolves them. */
    suspend fun resolve(trailer: MetaTrailer): List<HeroTrailerRendition>

    /** Films like [tmdbId] (TMDB recommendations), for Watch to the end, Watchlist and Play. */
    suspend fun moreLike(tmdbId: Int, title: String): List<ReelCandidate>

    /** The TMDB id of a Home item (the featured title), or null. */
    suspend fun tmdbIdOf(item: MetaPreview): Int?

    /**
     * More candidates for a feed that is running out: page [page] (2, 3, …) of the lists behind each
     * source, so the feed keeps going as long as TMDB has films. Empty when there is nothing more.
     */
    suspend fun moreSources(context: ReelsSourceContext, page: Int): Map<ReelSource, List<ReelCandidate>> = emptyMap()
}

/** The user's own titles the mix starts from. */
internal data class ReelsSourceContext(
    val today: String,
    /** Recently watched films, newest first. */
    val recentlyWatched: List<MetaPreview> = emptyList(),
    /** Films in the loaded Home rows and the Library Save list. */
    val listed: List<MetaPreview> = emptyList(),
)

/** The day's feed and how far the user got, saved per profile. */
@Serializable
internal data class ReelsDayState(
    val day: String,
    val feed: List<ReelCandidate> = emptyList(),
    val position: Int = 0,
    /** How many pages of the sources the feed holds: 1 for the day's mix, one more for each [TrailerReelsRepository.extend]. */
    val pages: Int = 1,
)

/** What the user told the feed, kept across days per profile. */
@Serializable
internal data class ReelsMemory(
    /** Film → trailer key seen as a reel (newest last). */
    val seen: Map<Int, String> = emptyMap(),
    /** Film → its genres, for titles marked Not interested. */
    val notInterested: Map<Int, List<Int>> = emptyMap(),
    val muted: Boolean = false,
) {
    fun exclusions(watchedTmdbIds: Set<Int>): ReelsExclusions = ReelsExclusions(
        watchedTmdbIds = watchedTmdbIds,
        seenTrailers = seen,
        notInterestedTmdbIds = notInterested.keys,
        notInterestedGenres = notInterested.values.flatten().groupingBy { it }.eachCount(),
    )
}

/**
 * Trailer reels' feed (Home design, "Trailer reels"): the daily mix built once a day and cached per
 * profile, what was seen and marked Not interested, and the films ready to play.
 */
internal object TrailerReelsRepository {
    private val log = Logger.withTag("TrailerReels")
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private const val DayKey = "day"
    private const val MemoryKey = "memory"
    private const val SeenLimit = 3_000

    /** A day's feed stops growing after this many pages (several hundred films, hours of trailers). */
    internal const val MaxPages = 15

    /** Tests: the TMDB side of the feed. */
    internal var backendOverride: TrailerReelsBackend? = null
    private val backend: TrailerReelsBackend get() = backendOverride ?: TmdbTrailerReelsBackend

    /** Tests: today's date (`yyyy-MM-dd`). */
    internal var todayOverride: (() -> String)? = null
    private fun today(): String = todayOverride?.invoke() ?: CurrentDateProvider.todayIsoDate()

    private var loadedFor: Int? = null
    private var day: ReelsDayState? = null
    private var memory = ReelsMemory()
    private val prepared = BoundedCacheMap<Int, PreparedReel>(120)

    /** Bound to the profile it was loaded for; a profile switch reloads. */
    private fun ensureLoaded(profile: Int) {
        if (loadedFor == profile) return
        loadedFor = profile
        day = TrailerReelsStorage.load(profile, DayKey)?.let { runCatching { json.decodeFromString<ReelsDayState>(it) }.getOrNull() }
        memory = TrailerReelsStorage.load(profile, MemoryKey)?.let { runCatching { json.decodeFromString<ReelsMemory>(it) }.getOrNull() }
            ?: ReelsMemory()
    }

    /** Profile delete: a new profile at this index reads its own saved feed, not the one in memory. */
    fun forgetProfile(profileId: Int) {
        if (loadedFor != profileId) return
        loadedFor = null
        day = null
        memory = ReelsMemory()
    }

    fun muted(): Boolean {
        ensureLoaded(ProfileRepository.activeProfileId)
        return memory.muted
    }

    fun setMuted(muted: Boolean) = updateMemory { it.copy(muted = muted) }

    /**
     * Today's feed and where to start in it: built once a day, then continued from the saved position.
     * [startOver] replays it from the top, seen trailers included.
     */
    suspend fun today(startOver: Boolean = false): ReelsDayState = mutex.withLock {
        val profile = ProfileRepository.activeProfileId
        ensureLoaded(profile)
        val today = today()
        val current = day
        val state = if (current != null && current.day == today && current.feed.isNotEmpty()) {
            current
        } else {
            val context = sourceContext(today)
            val sources = runCatching { backend.sources(context) }
                .onFailure { if (it is CancellationException) throw it; log.w { "Trailer reels sources failed: ${it.message}" } }
                .getOrDefault(emptyMap())
            val watched = watchedTmdbIds(sources)
            val usual = usualGenres(sources[ReelSource.BecauseYouWatched].orEmpty().map { it.genreIds })
            val feed = buildReelsMix(sources, memory.exclusions(watched), reelsDailySeed(today, profile), usual)
            ReelsDayState(day = today, feed = feed, position = 0)
        }
        val result = if (startOver) state.copy(position = 0) else state
        saveDay(profile, result)
        result
    }

    /**
     * Grows today's feed when the user nears its end: the next page of every source, mixed like the day's
     * mix (same quotas, a seed of its own) without anything already in the feed. Returns the films added,
     * empty once the sources have nothing more (the end card then shows), or after [MaxPages] pages.
     */
    suspend fun extend(): List<ReelCandidate> = mutex.withLock {
        val profile = ProfileRepository.activeProfileId
        ensureLoaded(profile)
        var current = day ?: return@withLock emptyList()
        // A page whose films are all watched, seen or already in the feed moves on to the next one.
        while (current.pages < MaxPages) {
            val page = current.pages + 1
            val sources = runCatching { backend.moreSources(sourceContext(current.day), page) }
                .onFailure { if (it is CancellationException) throw it; log.w { "Trailer reels page $page failed: ${it.message}" } }
                .getOrNull()
            // Nothing came back (offline, or TMDB has no such page): stop here, a later visit tries again.
            if (sources.isNullOrEmpty() || sources.values.all { it.isEmpty() }) return@withLock emptyList()
            val inFeed = current.feed.mapTo(HashSet()) { it.tmdbId }
            val fresh = sources.mapValues { (_, list) -> list.filter { it.tmdbId !in inFeed } }
            val watched = watchedTmdbIds(fresh)
            val usual = usualGenres(current.feed.filter { it.source == ReelSource.BecauseYouWatched }.map { it.genreIds })
            val added = buildReelsMix(fresh, memory.exclusions(watched), reelsDailySeed(current.day, profile) + page, usual)
            current = current.copy(feed = current.feed + added, pages = page)
            saveDay(profile, current)
            if (added.isNotEmpty()) return@withLock added
        }
        emptyList()
    }

    /** Remembers [position] in today's feed, so a second visit today carries on there. */
    fun savePosition(position: Int) {
        val profile = ProfileRepository.activeProfileId
        ensureLoaded(profile)
        val current = day ?: return
        if (current.position == position) return
        saveDay(profile, current.copy(position = position.coerceIn(0, current.feed.size)))
    }

    /** Replaces today's feed (films pulled in by Watchlist, Play or a trailer watched to the end). */
    fun saveFeed(feed: List<ReelCandidate>) {
        val profile = ProfileRepository.activeProfileId
        ensureLoaded(profile)
        val current = day ?: return
        saveDay(profile, current.copy(feed = feed))
    }

    private fun saveDay(profile: Int, state: ReelsDayState) {
        day = state
        TrailerReelsStorage.save(profile, DayKey, json.encodeToString(state))
    }

    private fun updateMemory(change: (ReelsMemory) -> ReelsMemory) {
        val profile = ProfileRepository.activeProfileId
        ensureLoaded(profile)
        val updated = change(memory)
        if (updated == memory) return
        memory = updated
        TrailerReelsStorage.save(profile, MemoryKey, json.encodeToString(updated))
    }

    fun markSeen(tmdbId: Int, trailerKey: String) = updateMemory { current ->
        val seen = LinkedHashMap(current.seen).apply { remove(tmdbId); put(tmdbId, trailerKey) }
        while (seen.size > SeenLimit) seen.remove(seen.keys.first())
        current.copy(seen = seen)
    }

    fun markNotInterested(candidate: ReelCandidate, genreIds: List<Int>) = updateMemory { current ->
        current.copy(notInterested = current.notInterested + (candidate.tmdbId to genreIds.ifEmpty { candidate.genreIds }))
    }

    fun exclusions(): ReelsExclusions {
        ensureLoaded(ProfileRepository.activeProfileId)
        return memory.exclusions(emptySet())
    }

    /** The featured title as the feed's first reel. */
    suspend fun featuredCandidate(item: MetaPreview): ReelCandidate? {
        val tmdbId = runCatching { backend.tmdbIdOf(item) }.getOrNull() ?: return null
        return ReelCandidate(
            tmdbId = tmdbId,
            title = item.name,
            source = ReelSource.Featured,
            backdrop = item.banner,
            poster = item.poster,
            overview = item.description,
            releaseDate = item.rawReleaseDate ?: item.releaseInfo,
            genreIds = item.tmdbGenreIds,
        )
    }

    /**
     * Trailers and details for [candidate], cached. Null when the film has no trailer, was watched or
     * its only trailer was already seen (unless [allowSeen], for the featured title and Start over).
     */
    suspend fun prepare(candidate: ReelCandidate, allowSeen: Boolean = false): PreparedReel? {
        val reel = prepared[candidate.tmdbId] ?: runCatching { backend.prepare(candidate) }
            .onFailure { if (it is CancellationException) throw it }
            .getOrNull()
            ?.also { prepared[candidate.tmdbId] = it }
            ?: return null
        val trailer = reel.trailer ?: return null
        if (!allowSeen && memory.seen[candidate.tmdbId] == trailer.key) return null
        if (candidate.source != ReelSource.Featured && isWatched(reel)) return null
        return reel.copy(candidate = candidate)
    }

    suspend fun resolve(trailer: MetaTrailer): List<HeroTrailerRendition> =
        runCatching { backend.resolve(trailer) }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())

    suspend fun moreLike(candidate: ReelCandidate): List<ReelCandidate> =
        runCatching { backend.moreLike(candidate.tmdbId, candidate.title) }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())

    private fun isWatched(reel: PreparedReel): Boolean {
        val keys = WatchedRepository.uiState.value.watchedKeys
        if (keys.isEmpty()) return false
        return listOfNotNull(reel.imdbId, "tmdb:${reel.candidate.tmdbId}")
            .any { id -> watchedItemKeys("movie", id).any { it in keys } }
    }

    /** Watched films the sources already know by TMDB id (most are matched later, by IMDb id, in [prepare]). */
    private fun watchedTmdbIds(sources: Map<ReelSource, List<ReelCandidate>>): Set<Int> {
        val keys = WatchedRepository.uiState.value.watchedKeys
        if (keys.isEmpty()) return emptySet()
        return sources.values.flatten().filter { candidate -> watchedItemKeys("movie", "tmdb:${candidate.tmdbId}").any { it in keys } }
            .mapTo(HashSet()) { it.tmdbId }
    }

    private fun sourceContext(today: String): ReelsSourceContext {
        val watched = WatchedRepository.uiState.value.items
            .filter { it.type.equals("movie", ignoreCase = true) }
            .sortedByDescending { it.markedAtEpochMs }
            .distinctBy { it.id }
            .take(8)
            .map { MetaPreview(id = it.id, type = "movie", name = it.name, poster = it.poster, releaseInfo = it.releaseInfo) }
        val home = HomeRepository.uiState.value
        val homeFilms = (home.heroItems + home.movieHeroItems + home.sections.flatMap { it.items.take(12) })
            .filter { it.type.equals("movie", ignoreCase = true) }
        val saved = runCatching { LibraryRepository.saveList().items }.getOrDefault(emptyList())
            .filter { it.type.equals("movie", ignoreCase = true) }
            .map { MetaPreview(id = it.id, type = "movie", name = it.name, poster = it.poster, banner = it.banner, releaseInfo = it.releaseInfo) }
        return ReelsSourceContext(
            today = today,
            recentlyWatched = watched,
            listed = (saved.take(20) + homeFilms).distinctBy { it.id }.take(40),
        )
    }

    /** Tests: forget the loaded profile, cached films and what the active profile saved. */
    internal fun resetForTests() {
        val profile = ProfileRepository.activeProfileId
        TrailerReelsStorage.save(profile, DayKey, "")
        TrailerReelsStorage.save(profile, MemoryKey, "")
        loadedFor = null
        day = null
        memory = ReelsMemory()
        prepared.clear()
    }
}

/** The real feed: TMDB lists, videos and recommendations, and the Details hero's stream resolver. */
internal object TmdbTrailerReelsBackend : TrailerReelsBackend {
    private val requests = Semaphore(6)

    override suspend fun sources(context: ReelsSourceContext): Map<ReelSource, List<ReelCandidate>> = coroutineScope {
        val newFilms = async { newTrailers(context.today) }
        val because = async { becauseYouWatched(context.recentlyWatched) }
        val listed = async { listed(context.listed) }
        val wildcard = async { list("trending/movie/week").map { it.toCandidate(ReelSource.Wildcard) } }
        mapOf(
            ReelSource.New to newFilms.await(),
            ReelSource.BecauseYouWatched to because.await(),
            ReelSource.YourLists to listed.await(),
            ReelSource.Wildcard to wildcard.await(),
        )
    }

    /**
     * The next page of each source. New takes the next page of now playing and upcoming films (their newest
     * trailer, however old), Because you watched the next page of each seed's recommendations, and the
     * wildcard this week's trending and the popular list. Your lists has no more pages.
     */
    override suspend fun moreSources(context: ReelsSourceContext, page: Int): Map<ReelSource, List<ReelCandidate>> = coroutineScope {
        val newFilms = async {
            listOf("movie/now_playing", "movie/upcoming").map { async { list(it, page) } }.awaitAll().flatten()
                .distinctBy { it.tmdbId }.map { it.toCandidate(ReelSource.New) }
        }
        val because = async {
            context.recentlyWatched.map { film ->
                async {
                    val tmdbId = requests.withPermit { TmdbService.ensureTmdbId(film.id, "movie") }?.toIntOrNull() ?: return@async emptyList()
                    list("movie/$tmdbId/recommendations", page).map { it.toCandidate(ReelSource.BecauseYouWatched, becauseOf = film.name) }
                }
            }.awaitAll().flatten()
        }
        val wildcard = async {
            listOf("trending/movie/week", "movie/popular").map { async { list(it, page) } }.awaitAll().flatten()
                .map { it.toCandidate(ReelSource.Wildcard) }
        }
        mapOf(
            ReelSource.New to newFilms.await(),
            ReelSource.BecauseYouWatched to because.await(),
            ReelSource.Wildcard to wildcard.await(),
        )
    }

    /** Upcoming, now playing and today's trending films with a trailer posted in the last two weeks. */
    private suspend fun newTrailers(today: String): List<ReelCandidate> = coroutineScope {
        val films = listOf("movie/upcoming", "movie/now_playing", "trending/movie/day")
            .map { endpoint -> async { list(endpoint) } }.awaitAll().flatten().distinctBy { it.tmdbId }
        films.map { film ->
            async {
                val recent = requests.withPermit { TmdbMetadataService.movieTrailers(film.tmdbId) }
                    .filter { isRecentTrailer(it.publishedAt, today) }
                val trailer = rankDesktopHeroTrailers(recent).firstOrNull() ?: return@async null
                film.toCandidate(ReelSource.New).copy(trailerKey = trailer.key)
            }
        }.awaitAll().filterNotNull()
    }

    private suspend fun becauseYouWatched(watched: List<MetaPreview>): List<ReelCandidate> = coroutineScope {
        watched.map { film ->
            async {
                val tmdbId = requests.withPermit { TmdbService.ensureTmdbId(film.id, "movie") }?.toIntOrNull() ?: return@async emptyList()
                list("movie/$tmdbId/recommendations").take(8).map { it.toCandidate(ReelSource.BecauseYouWatched, becauseOf = film.name) }
            }
        }.awaitAll().flatten()
    }

    private suspend fun listed(items: List<MetaPreview>): List<ReelCandidate> = coroutineScope {
        items.map { item ->
            async {
                val tmdbId = tmdbIdOf(item) ?: return@async null
                ReelCandidate(
                    tmdbId = tmdbId,
                    title = item.name,
                    source = ReelSource.YourLists,
                    backdrop = item.banner,
                    poster = item.poster,
                    overview = item.description,
                    releaseDate = item.rawReleaseDate ?: item.releaseInfo,
                    genreIds = item.tmdbGenreIds,
                )
            }
        }.awaitAll().filterNotNull()
    }

    override suspend fun tmdbIdOf(item: MetaPreview): Int? {
        (listOf(item.id) + item.alternateIds).firstOrNull { it.startsWith("tmdb:") }
            ?.removePrefix("tmdb:")?.substringBefore(':')?.toIntOrNull()?.let { return it }
        return requests.withPermit { TmdbService.ensureTmdbId(item.id, "movie") }?.toIntOrNull()
    }

    override suspend fun prepare(candidate: ReelCandidate): PreparedReel? = coroutineScope {
        val trailers = async { requests.withPermit { TmdbMetadataService.movieTrailers(candidate.tmdbId) } }
        val meta = async {
            requests.withPermit {
                runCatching { TmdbMetadataService.fetchStandaloneMeta("movie", "tmdb:${candidate.tmdbId}", TmdbSettingsRepository.snapshot()) }
                    .onFailure { if (it is CancellationException) throw it }.getOrNull()
            }
        }
        val imdb = async { requests.withPermit { TmdbService.tmdbToImdb(candidate.tmdbId, "movie") } }
        val all = trailers.await()
        // New films play the trailer that made them new; the rest the Details hero's pick.
        val ranked = rankDesktopHeroTrailers(all).let { ranked ->
            val pinned = candidate.trailerKey?.let { key -> ranked.firstOrNull { it.key == key } }
            if (pinned != null) listOf(pinned) + (ranked - pinned) else ranked
        }
        PreparedReel(candidate, ranked, meta.await(), imdb.await())
    }

    override suspend fun resolve(trailer: MetaTrailer): List<HeroTrailerRendition> =
        TrailerPlaybackResolver.resolveFromYouTubeUrl(trailer.youtubePlaybackUrl(), target = TrailerPlaybackTarget.DESKTOP_DETAILS_HERO)
            ?.heroRenditions.orEmpty()

    override suspend fun moreLike(tmdbId: Int, title: String): List<ReelCandidate> =
        list("movie/$tmdbId/recommendations").take(10).map { it.toCandidate(ReelSource.MoreLikeThis, becauseOf = title) }

    private suspend fun list(endpoint: String, page: Int = 1): List<TmdbMovieListItem> =
        requests.withPermit { TmdbMetadataService.movieListPage(endpoint, page) }

    private fun TmdbMovieListItem.toCandidate(source: ReelSource, becauseOf: String? = null) = ReelCandidate(
        tmdbId = tmdbId,
        title = title,
        source = source,
        genreIds = genreIds,
        backdrop = backdrop,
        poster = poster,
        overview = overview,
        releaseDate = releaseDate,
        voteAverage = voteAverage,
        voteCount = voteCount,
        becauseOf = becauseOf,
    )
}

/** Per-profile storage for Trailer reels' day and memory (desktop only; other platforms keep nothing). */
internal expect object TrailerReelsStorage {
    fun load(profileId: Int, key: String): String?
    fun save(profileId: Int, key: String, payload: String)
}
