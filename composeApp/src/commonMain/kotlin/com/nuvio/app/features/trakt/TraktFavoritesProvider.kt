package com.nuvio.app.features.trakt

import com.nuvio.app.features.tracking.imdbIdOrNull
import com.nuvio.app.features.tracking.tmdbIdOrNull

import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.tracking.TrackingExternalIds
import com.nuvio.app.features.tracking.TrackingFavoriteEntry
import com.nuvio.app.features.tracking.TrackingFavoritesProvider
import com.nuvio.app.features.tracking.TrackingMediaKind
import com.nuvio.app.features.tracking.TrackingMediaReference
import com.nuvio.app.features.tracking.TrackingProviderId
import com.nuvio.app.features.watchprogress.WatchProgressClock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Trakt favorites (`/sync/favorites`). The user's favorite shows and films are read once, page by
 * page with images, and kept for a few minutes per profile; a change updates that copy, so the ♥
 * never waits on a second listing. Favorites carry Trakt's rank (reorder) and the user's note.
 */
internal object TraktFavoritesProvider : TrackingFavoritesProvider {
    private const val BASE_URL = "https://api.trakt.tv"
    private const val PAGE_LIMIT = 100
    private const val MAX_PAGES = 20
    private const val CACHE_MS = 5 * 60_000L

    override val providerId: TrackingProviderId = TrackingProviderId.TRAKT
    override val supportsRank: Boolean get() = true
    override val supportsNotes: Boolean get() = true

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val mutex = Mutex()
    private var cached: CachedFavorites? = null

    private class CachedFavorites(val profileId: Int, val loadedAt: Long, val entries: List<TrackingFavoriteEntry>, val ids: MutableSet<String>)

    override suspend fun isFavorite(profileId: Int, media: TrackingMediaReference): Boolean? {
        val keys = keysOf(media).ifEmpty { return null }
        val ids = load(profileId)?.ids ?: return null
        return keys.any { it in ids }
    }

    override suspend fun listFavorites(profileId: Int): List<TrackingFavoriteEntry>? = load(profileId, force = true)?.entries

    override suspend fun setFavorite(profileId: Int, media: TrackingMediaReference, favorite: Boolean): Boolean {
        val headers = TraktAuthRepository.authorizedHeaders(profileId) ?: return false
        val ids = FavoriteIds(
            trakt = media.ids.trakt,
            imdb = media.ids.imdb?.takeIf { it.isNotBlank() },
            tmdb = media.ids.tmdb,
        )
        if (ids.trakt == null && ids.imdb == null && ids.tmdb == null) return false
        val item = FavoriteItem(ids)
        val body = if (media.kind == TrackingMediaKind.MOVIE) FavoriteBody(movies = listOf(item)) else FavoriteBody(shows = listOf(item))
        val response = httpRequestRaw(
            method = "POST",
            url = if (favorite) "$BASE_URL/sync/favorites" else "$BASE_URL/sync/favorites/remove",
            headers = jsonHeaders(headers),
            body = json.encodeToString(body),
        )
        if (response.status !in 200..299) return false
        mutex.withLock {
            val current = cached?.takeIf { it.profileId == profileId }
            if (current != null) {
                keysOf(media).forEach { if (favorite) current.ids += it else current.ids -= it }
                // The listing is stale now: the next page load reads Trakt again.
                cached = CachedFavorites(profileId, 0L, current.entries, current.ids)
            }
        }
        return true
    }

    override suspend fun reorder(profileId: Int, listItemIds: List<Long>): Boolean {
        if (listItemIds.isEmpty()) return true
        val headers = TraktAuthRepository.authorizedHeaders(profileId) ?: return false
        val response = httpRequestRaw(
            method = "POST",
            url = "$BASE_URL/sync/favorites/reorder",
            headers = jsonHeaders(headers),
            body = json.encodeToString(ReorderBody(listItemIds)),
        )
        if (response.status !in 200..299) return false
        invalidate(profileId)
        return true
    }

    override suspend fun setNote(profileId: Int, entry: TrackingFavoriteEntry, note: String?): Boolean {
        val itemId = entry.listItemId ?: return false
        val headers = TraktAuthRepository.authorizedHeaders(profileId) ?: return false
        val response = httpRequestRaw(
            method = "PUT",
            url = "$BASE_URL/sync/favorites/$itemId",
            headers = jsonHeaders(headers),
            body = json.encodeToString(NoteBody(note?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_NOTE_LENGTH))),
        )
        if (response.status !in 200..299) return false
        invalidate(profileId)
        return true
    }

    private suspend fun invalidate(profileId: Int) = mutex.withLock {
        cached?.takeIf { it.profileId == profileId }?.let { cached = CachedFavorites(profileId, 0L, it.entries, it.ids) }
    }

    private fun jsonHeaders(headers: Map<String, String>) =
        mapOf("Accept" to "application/json", "Content-Type" to "application/json") + headers

    private suspend fun load(profileId: Int, force: Boolean = false): CachedFavorites? = mutex.withLock {
        val now = WatchProgressClock.nowEpochMs()
        cached?.takeIf { it.profileId == profileId && !force && now - it.loadedAt < CACHE_MS }?.let { return@withLock it }
        val headers = TraktAuthRepository.authorizedHeaders(profileId) ?: return@withLock null
        val entries = mutableListOf<TrackingFavoriteEntry>()
        for ((type, kind) in listOf("movies" to TrackingMediaKind.MOVIE, "shows" to TrackingMediaKind.SHOW)) {
            var page = 1
            while (page <= MAX_PAGES) {
                val response = httpRequestRaw(
                    method = "GET",
                    url = "$BASE_URL/sync/favorites/$type/rank/asc?extended=full,images&page=$page&limit=$PAGE_LIMIT",
                    headers = mapOf("Accept" to "application/json") + headers,
                    body = "",
                )
                if (response.status !in 200..299) return@withLock null
                val items = json.decodeFromString<List<FavoriteEntry>>(response.body.ifBlank { "[]" })
                items.mapNotNullTo(entries) { it.toEntry(kind) }
                val pageCount = response.headers.entries.firstOrNull { it.key.equals("X-Pagination-Page-Count", ignoreCase = true) }
                    ?.value?.trim()?.toIntOrNull() ?: 1
                if (items.isEmpty() || page >= pageCount) break
                page++
            }
        }
        val ids = entries.flatMap { keysOf(it.reference) }.toMutableSet()
        CachedFavorites(profileId, now, entries, ids).also { cached = it }
    }

    private fun FavoriteEntry.toEntry(kind: TrackingMediaKind): TrackingFavoriteEntry? {
        val media = (if (kind == TrackingMediaKind.MOVIE) movie else show) ?: return null
        val ids = media.ids ?: return null
        val title = media.title?.takeIf { it.isNotBlank() } ?: return null
        return TrackingFavoriteEntry(
            kind = kind,
            title = title,
            year = media.year,
            ids = TrackingExternalIds(imdb = ids.imdb?.takeIf { it.isNotBlank() }, tmdb = ids.tmdb, trakt = ids.trakt),
            listItemId = id,
            rank = rank,
            listedAtEpochMs = listedAt?.takeIf { it.isNotBlank() }?.let(TraktPlatformClock::parseIsoDateTimeToEpochMs),
            note = notes?.takeIf { it.isNotBlank() },
            poster = media.images.traktBestPosterUrl(),
            backdrop = media.images.traktBestBackdropUrl(),
            logo = media.images.traktBestLogoUrl(),
            overview = media.overview,
            genres = media.genres.orEmpty(),
            rating = media.rating,
        )
    }

    private fun keysOf(media: TrackingMediaReference): List<String> = listOfNotNull(
        media.ids.trakt?.let { "trakt:$it" },
        media.ids.imdb?.takeIf { it.isNotBlank() }?.let { "imdb:$it" },
        media.ids.tmdb?.let { "tmdb:${if (media.kind == TrackingMediaKind.MOVIE) "movie" else "show"}:$it" },
    )

    /** Trakt's limit for a favorite's note. */
    const val MAX_NOTE_LENGTH = 500

    @Serializable
    private data class FavoriteIds(val trakt: Long? = null, val imdb: String? = null, val tmdb: Long? = null)

    @Serializable
    private data class FavoriteItem(val ids: FavoriteIds)

    @Serializable
    private data class FavoriteBody(val movies: List<FavoriteItem>? = null, val shows: List<FavoriteItem>? = null)

    @Serializable
    private data class ReorderBody(val rank: List<Long>)

    @Serializable
    private data class NoteBody(val notes: String?)

    @Serializable
    private data class FavoriteMedia(
        val title: String? = null,
        val year: Int? = null,
        val ids: FavoriteIds? = null,
        val overview: String? = null,
        val rating: Double? = null,
        val genres: List<String>? = null,
        val images: TraktImagesDto? = null,
    )

    @Serializable
    private data class FavoriteEntry(
        val rank: Int? = null,
        val id: Long? = null,
        @kotlinx.serialization.SerialName("listed_at") val listedAt: String? = null,
        val notes: String? = null,
        val movie: FavoriteMedia? = null,
        val show: FavoriteMedia? = null,
    )
}

/**
 * Trakt's page for a title: its slug page when Trakt resolves the title, else the id search
 * ("trakt.tv/search/imdb/tt…" redirects to the title). The slug is also the Links tile's Trakt row.
 */
internal object TraktTitleLinks : com.nuvio.app.features.tracking.TrackingTitleLinkProvider {
    override val providerId = com.nuvio.app.features.tracking.TrackingProviderId.TRAKT
    override val label = "Trakt"

    override suspend fun id(meta: com.nuvio.app.features.details.MetaDetails): String? =
        if (!TraktAudienceRepository.available) null
        else try {
            TraktAudienceRepository.resolveSlug(meta)
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }

    override suspend fun url(meta: com.nuvio.app.features.details.MetaDetails): String? {
        val type = if (meta.type == "movie") "movie" else "show"
        id(meta)?.let { return "https://trakt.tv/${type}s/$it" }
        meta.imdbIdOrNull()?.let { return "https://trakt.tv/search/imdb/$it?id_type=$type" }
        return meta.tmdbIdOrNull()?.let { "https://trakt.tv/search/tmdb/$it?id_type=$type" }
    }
}
