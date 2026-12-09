package com.nuvio.app.features.mdblist

import co.touchlab.kermit.Logger
import com.nuvio.app.core.i18n.userError
import com.nuvio.app.features.tracking.TrackingExternalIds
import com.nuvio.app.features.tracking.TrackingFavoriteEntry
import com.nuvio.app.features.tracking.TrackingFavoritePerson
import com.nuvio.app.features.tracking.TrackingFavoritesProvider
import com.nuvio.app.features.tracking.TrackingMediaKind
import com.nuvio.app.features.tracking.TrackingMediaReference
import com.nuvio.app.features.tracking.TrackingProviderId
import com.nuvio.app.features.watchprogress.WatchProgressClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.mdblist_favorite_people_limit
import nuvio.composeapp.generated.resources.mdblist_favorite_people_limit_count
import nuvio.composeapp.generated.resources.settings_tracking_favorites_mdblist_library
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

/**
 * MDBList favorites. People are MDBList's own favorite people (`/people/{tmdbid}/favorite`,
 * `/people/favorites`). MDBList keeps no favorite films or shows, so those are the MDBList
 * collection, which mdblist.com shows as "In Library" (`/sync/collection`, decided 9 Dec 2026).
 * Nuvio's own Library button keeps writing the MDBList watchlist and lists, never the collection.
 *
 * Both lists are kept per profile for [CACHE_MS]; after that the collection is fetched again only
 * when `collected_at` in `/sync/last_activities` moved. A saved change updates the cached copy.
 */
internal class MdbListFavoritesProvider(
    private val api: MdbListApiClient,
    private val store: MdbListAuthStore,
    private val now: () -> Long = { WatchProgressClock.nowEpochMs() },
    private val limitMessage: suspend (Int?) -> String = { max ->
        if (max != null) getString(Res.string.mdblist_favorite_people_limit_count, max)
        else getString(Res.string.mdblist_favorite_people_limit)
    },
) : TrackingFavoritesProvider {
    override val providerId = TrackingProviderId.MDBLIST
    override val supportsTitles: Boolean get() = true
    override val supportsPeople: Boolean get() = true
    override val supportsRank: Boolean get() = false
    override val supportsNotes: Boolean get() = false
    override val titlesStorage: StringResource get() = Res.string.settings_tracking_favorites_mdblist_library

    private val mutex = Mutex()
    private var titles: TitleCache? = null
    private var people: PeopleCache? = null
    private val log = Logger.withTag("MdbListFavorites")

    override fun supports(media: TrackingMediaReference): Boolean =
        media.episode == null && media.wholeSeason == null && media.ids.toMdbListIds() != null

    // ---------------------------------------------------------------- films and shows (collection)

    override suspend fun isFavorite(profileId: Int, media: TrackingMediaReference): Boolean? {
        val keys = keysOf(media.kind, media.ids.toMdbListIds() ?: return null).ifEmpty { return null }
        val cache = titleCache(profileId) ?: return null
        return keys.any { it in cache.keys }
    }

    override suspend fun setFavorite(profileId: Int, media: TrackingMediaReference, favorite: Boolean): Boolean {
        val scope = scope(profileId) ?: return false
        val ids = media.ids.toMdbListIds() ?: return false
        val body = buildJsonObject {
            put(media.kind.bucket, buildJsonArray { add(buildJsonObject { put("ids", ids.requestIds()) }) })
        }.toString()
        val ok = try {
            val response = api.post(if (favorite) "/sync/collection" else "/sync/collection/remove", body, scope)
            mdbListRatingFailures(response.body) == 0
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log.w { "Collection ${if (favorite) "add" else "remove"} failed: ${error::class.simpleName}" }
            false
        }
        if (ok) mutex.withLock {
            titles = titles?.takeIf { it.matches(scope) }?.let { cache ->
                val keys = keysOf(media.kind, ids)
                val kept = cache.entries.filterNot { entry -> keysOf(entry.kind, entry.ids.toMdbListIds() ?: return@filterNot false).any(keys::contains) }
                val entries = if (favorite) listOf(media.toEntry(now())) + kept else kept
                // Our own write moved collected_at: keep the copy and expect that value to change.
                // An added title is only a stub (Details passes no poster and often no TMDB id, so
                // Favorites can't fill artwork): the ♥ answers from it at once, the listing reloads.
                cache.copy(
                    entries = entries,
                    keys = entries.flatMap { keysOf(it.kind, it.ids.toMdbListIds() ?: return@flatMap emptyList()) }.toSet(),
                    collectedAt = null,
                    listingStale = cache.listingStale || favorite,
                )
            }
        }
        return ok
    }

    override suspend fun listFavorites(profileId: Int): List<TrackingFavoriteEntry>? = titleCache(profileId, listing = true)?.entries

    private suspend fun titleCache(profileId: Int, listing: Boolean = false): TitleCache? = mutex.withLock {
        val scope = scope(profileId) ?: return@withLock null
        val cached = titles?.takeIf { it.matches(scope) && !(listing && it.listingStale) }
        val time = now()
        if (cached != null && time - cached.checkedAt in 0 until CACHE_MS) return@withLock cached
        try {
            val collectedAt = collectedAt(scope)
            if (cached != null && collectedAt != null && collectedAt == cached.collectedAt) {
                return@withLock cached.copy(checkedAt = time).also { titles = it }
            }
            val entries = listOf(TrackingMediaKind.MOVIE, TrackingMediaKind.SHOW)
                .flatMap { collection(scope, it) }
                .sortedByDescending { it.listedAtEpochMs ?: Long.MIN_VALUE }
            val keys = entries.flatMap { keysOf(it.kind, it.ids.toMdbListIds() ?: return@flatMap emptyList()) }.toSet()
            TitleCache(scope, time, collectedAt, entries, keys).also { titles = it }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log.w { "Collection read failed: ${error::class.simpleName}" }
            null
        }
    }

    private suspend fun collectedAt(scope: MdbListAuthScope): String? {
        val body = api.get("/sync/last_activities", scope = scope).body
        return mdbListResponseElement(body).objectValue().text("collected_at")
    }

    private suspend fun collection(scope: MdbListAuthScope, kind: TrackingMediaKind): List<TrackingFavoriteEntry> {
        val type = if (kind == TrackingMediaKind.MOVIE) "movie" else "show"
        val base = mapOf("mediatype" to type, "append_to_response" to "poster", "limit" to "1000")
        val entries = mutableListOf<TrackingFavoriteEntry>()
        val visited = mutableSetOf<String>()
        var cursor: String? = null
        repeat(MAX_PAGES) {
            val query = cursor?.let { base + ("cursor" to it) } ?: base
            val page = mdbListResponseElement(api.get("/sync/collection", query, scope).body).objectValue()
            entries += decodeMdbListCollection(page, kind)
            cursor = page.objectValue("pagination")?.text("next_cursor") ?: return entries
            if (!visited.add(cursor!!)) return entries
        }
        return entries
    }

    // ---------------------------------------------------------------- people

    override suspend fun isPersonFavorite(profileId: Int, tmdbPersonId: Int): Boolean? =
        peopleCache(profileId)?.people?.any { it.tmdbId == tmdbPersonId }

    override suspend fun setPersonFavorite(
        profileId: Int,
        tmdbPersonId: Int,
        favorite: Boolean,
        person: TrackingFavoritePerson?,
    ): Boolean {
        val scope = scope(profileId) ?: return false
        val path = "/people/$tmdbPersonId/favorite"
        val response = try {
            if (favorite) api.put(path, mdbListFavoritePersonBody(person), scope, acceptedStatuses = setOf(403))
            else api.delete(path, scope)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log.w { "Favorite person ${if (favorite) "add" else "remove"} failed: ${error::class.simpleName}" }
            return false
        }
        if (response.status == 403) {
            // The account's tier allows only so many favorite people.
            val max = runCatching { mdbListResponseElement(response.body).objectValue().integer("favorite_max") }.getOrNull()
            userError(limitMessage(max?.takeIf { it > 0 }))
        }
        mutex.withLock {
            people = people?.takeIf { it.matches(scope) }?.let { cache ->
                val kept = cache.people.filterNot { it.tmdbId == tmdbPersonId }
                cache.copy(people = if (favorite) listOf((person ?: TrackingFavoritePerson(tmdbPersonId)).copy(tmdbId = tmdbPersonId, listedAtEpochMs = now())) + kept else kept)
            }
        }
        return true
    }

    override suspend fun listFavoritePeople(profileId: Int): List<TrackingFavoritePerson>? = peopleCache(profileId)?.people

    private suspend fun peopleCache(profileId: Int): PeopleCache? = mutex.withLock {
        val scope = scope(profileId) ?: return@withLock null
        val cached = people?.takeIf { it.matches(scope) }
        val time = now()
        if (cached != null && time - cached.checkedAt in 0 until CACHE_MS) return@withLock cached
        try {
            val rows = mutableListOf<TrackingFavoritePerson>()
            var offset = 0
            var pages = 0
            while (pages++ < MAX_PAGES) {
                val body = api.get("/people/favorites", mapOf("limit" to PEOPLE_PAGE.toString(), "offset" to offset.toString()), scope).body
                val page = mdbListResponseElement(body).objectValue()
                val batch = page.arrayValue("people")
                rows += decodeMdbListFavoritePeople(page)
                val more = page.objectValue("pagination")?.flag("has_more") ?: (batch.size >= PEOPLE_PAGE)
                if (!more || batch.isEmpty()) break
                offset += batch.size
            }
            PeopleCache(scope, time, rows.distinctBy { it.tmdbId }).also { people = it }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log.w { "Favorite people read failed: ${error::class.simpleName}" }
            null
        }
    }

    // ---------------------------------------------------------------- shared

    /** The account's scope for [profileId], or null when it is another profile's or signed out. */
    private fun scope(profileId: Int): MdbListAuthScope? =
        store.scope().takeIf { it.profileId == profileId && store.state.value.isAuthenticated }

    private data class TitleCache(
        val scope: MdbListAuthScope,
        val checkedAt: Long,
        val collectedAt: String?,
        val entries: List<TrackingFavoriteEntry>,
        val keys: Set<String>,
        /** An add put a stub (no poster) in [entries]: the next listing reads MDBList again. */
        val listingStale: Boolean = false,
    ) {
        fun matches(other: MdbListAuthScope) = scope == other
    }

    private data class PeopleCache(
        val scope: MdbListAuthScope,
        val checkedAt: Long,
        val people: List<TrackingFavoritePerson>,
    ) {
        fun matches(other: MdbListAuthScope) = scope == other
    }

    companion object {
        const val CACHE_MS = 5 * 60_000L
        private const val MAX_PAGES = 50
        private const val PEOPLE_PAGE = 100
    }
}

private val TrackingMediaKind.bucket: String get() = if (this == TrackingMediaKind.MOVIE) "movies" else "shows"

private fun keysOf(kind: TrackingMediaKind, ids: MdbListIds): List<String> {
    val type = if (kind == TrackingMediaKind.MOVIE) "movie" else "show"
    return ids.aliases().filterNot { it == ids.imdb }.map { "$type:$it" }
}

private fun TrackingMediaReference.toEntry(at: Long) = TrackingFavoriteEntry(
    kind = kind, title = title.orEmpty(), year = year, ids = ids, listedAtEpochMs = at, poster = posterUrl,
)

/** The PUT body: name, TMDB profile path and role, which MDBList stores when it has no record of the person. */
internal fun mdbListFavoritePersonBody(person: TrackingFavoritePerson?): String = buildJsonObject {
    person?.name?.takeIf(String::isNotBlank)?.let { put("name", it) }
    person?.profilePhoto?.let(::tmdbImagePath)?.let { put("profile", it) }
    put("role", if (person?.department.equals("Directing", ignoreCase = true)) "director" else "actor")
}.toString()

/** "/abc.jpg" from a TMDB image URL (or a bare path). */
private fun tmdbImagePath(value: String): String? {
    val path = if (value.startsWith('/')) value else value.substringAfter("image.tmdb.org/t/p/", "").substringAfter('/', "").let { if (it.isEmpty()) "" else "/$it" }
    return path.takeIf { it.length > 1 && !it.startsWith("//") }
}

/** Rows of `GET /sync/collection` for one kind: the title under "movie" / "show", or flat. */
internal fun decodeMdbListCollection(page: JsonObject, kind: TrackingMediaKind): List<TrackingFavoriteEntry> {
    val name = if (kind == TrackingMediaKind.MOVIE) "movie" else "show"
    return page.arrayValue("${name}s").mapNotNull { element ->
        val row = element as? JsonObject ?: return@mapNotNull null
        val media = runCatching { row.objectValue(name) }.getOrNull() ?: row
        val decoded = runCatching { decodeMdbListMedia(media) }.getOrNull() ?: return@mapNotNull null
        val title = decoded.title ?: return@mapNotNull null
        TrackingFavoriteEntry(
            kind = kind,
            title = title,
            year = decoded.year ?: media.text("release_date", "released", "first_air_date")?.take(4)?.toIntOrNull(),
            ids = TrackingExternalIds(
                imdb = decoded.ids.imdb, tmdb = decoded.ids.tmdb, tvdb = decoded.ids.tvdb?.toString(),
                trakt = decoded.ids.trakt, mdblist = decoded.ids.mdblist,
            ),
            listedAtEpochMs = row.text("collected_at")?.let { runCatching { mdbListTimestamp(it) }.getOrNull() },
            poster = decoded.poster ?: mdbListImageUrl(row.text("poster"), "w500"),
            backdrop = decoded.backdrop,
        )
    }
}

/**
 * Rows of `GET /people/favorites`. The row fields are undocumented, so each is read under every
 * likely name: flat or under "person", tmdb / tmdb_id / tmdbid / ids.tmdb / id, profile /
 * profile_path, favorited_at / created_at.
 */
internal fun decodeMdbListFavoritePeople(page: JsonObject): List<TrackingFavoritePerson> =
    page.arrayValue("people").mapNotNull { element ->
        val row = element as? JsonObject ?: return@mapNotNull null
        val person = (row["person"] as? JsonObject) ?: row
        val ids = person["ids"] as? JsonObject
        val tmdbId = person.integer("tmdb", "tmdb_id", "tmdbid") ?: ids?.integer("tmdb")
            ?: row.integer("tmdb", "tmdb_id", "tmdbid") ?: person.integer("id")
        TrackingFavoritePerson(
            tmdbId = tmdbId?.takeIf { it > 0 } ?: return@mapNotNull null,
            name = person.text("name") ?: row.text("name"),
            profilePhoto = (person.text("profile", "profile_path") ?: row.text("profile", "profile_path"))
                ?.let { mdbListImageUrl(it, "w342") },
            listedAtEpochMs = (row.text("favorited_at", "created_at", "added_at") ?: person.text("favorited_at", "created_at"))
                ?.let { runCatching { mdbListTimestamp(it) }.getOrNull() },
            department = person.text("known_for_department", "department"),
        )
    }
