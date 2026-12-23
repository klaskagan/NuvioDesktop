package com.nuvio.app.features.go3

import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.features.streams.StreamItem
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Go3 films and series for the Sources sheet. The title list, seasons and film details come from
 * Go3's public API. Which titles the account may play comes from [accountProducts], the product IDs
 * the signed-in Go3 window reports. A title outside the account's plan is never offered.
 */
internal class Go3VodCatalog(
    private val api: Go3Api = Go3Api(),
    private val accountProducts: suspend () -> Set<Long>,
    private val nowMs: () -> Long = System::currentTimeMillis,
    /** Go3's text language ("LT", "EN" or "RU"), read on every request so a change in Settings applies. */
    private val language: () -> String = ::appGo3Language,
) {
    private val titlesLock = Mutex()
    private val productsLock = Mutex()
    private var titles: CachedTitles? = null
    private var products: Pair<Long, Set<Long>>? = null
    private val seasons = mutableMapOf<Long, Map<Int, Long>>()
    private val episodes = mutableMapOf<Long, Map<Int, Episode>>()

    private data class CachedTitles(val at: Long, val language: String, val titles: List<Go3Title>)
    private data class Episode(val id: Long, val slug: String, val free: Boolean)
    private data class Film(val audio: List<String>, val subtitles: List<String>, val quality: String?)

    suspend fun find(request: Go3TitleRequest): List<StreamItem> {
        val title = Go3TitleMatcher.match(request, titles()) ?: return emptyList()
        val target: Pair<Long, String> // product id, watch URL
        val free: Boolean
        if (title.series) {
            val season = request.season ?: return emptyList()
            val number = request.episode ?: return emptyList()
            val episode = episodes(title.id, season)?.get(number) ?: return emptyList()
            target = episode.id to "https://go3.lt/watch/${episode.slug},episode-${episode.id}"
            free = episode.free || title.free
        } else {
            target = title.id to "https://go3.lt/watch/${title.slug},vod-${title.id}"
            free = title.free
        }
        val owned = try {
            free || target.first in products()
        } catch (_: Go3PlanUnknown) {
            null
        }
        if (owned == false) return emptyList()
        val film = if (title.series) null else film(title.id)
        return listOf(stream(title, request, target.second, film, planChecked = owned == true))
    }

    private fun stream(title: Go3Title, request: Go3TitleRequest, url: String, film: Film?, planChecked: Boolean): StreamItem {
        val heading = buildString {
            append(title.title.ifBlank { title.originalTitle })
            if (title.series) append(" · S${request.season}E${request.episode}")
            else title.year?.let { append(" ($it)") }
        }
        val description = listOfNotNull(
            heading,
            "Opens in the Go3 window",
            film?.audio?.takeIf { it.isNotEmpty() }?.let { "Audio ${it.joinToString(" ")}" },
            film?.subtitles?.takeIf { it.isNotEmpty() }?.let { "Subs (${it.joinToString(" ")})" },
            "Sign in to Go3 in Settings to check your plan".takeUnless { planChecked },
        ).joinToString("\n")
        return StreamItem(
            name = listOfNotNull(Go3Streams.GROUP_NAME, film?.quality).joinToString(" "),
            description = description,
            externalUrl = url,
            sourceName = Go3Streams.GROUP_NAME,
            addonName = Go3Streams.GROUP_NAME,
            addonId = Go3Streams.GROUP_ID,
        )
    }

    suspend fun titles(): List<Go3Title> = titlesLock.withLock {
        val wanted = language()
        titles?.takeIf { it.language == wanted && nowMs() - it.at < TITLES_TTL_MS }?.titles?.let { return it }
        val loaded = try {
            loadTitles(wanted)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            // A failed refresh keeps the list it already has, even in another language, rather than hiding Go3.
            titles?.titles ?: throw error
        }
        titles = CachedTitles(nowMs(), wanted, loaded)
        loaded
    }

    private suspend fun loadTitles(language: String): List<Go3Title> = coroutineScope {
        val first = page(0, language)
        val total = ((first["meta"] as? JsonObject)?.long("totalCount") ?: 0L).toInt().coerceAtMost(MAX_TITLES)
        val gate = Semaphore(4)
        val rest = (PAGE_SIZE until total step PAGE_SIZE).map { offset ->
            async { gate.withPermit { page(offset, language) } }
        }.awaitAll()
        (listOf(first) + rest).flatMap { page -> (page["items"] as? JsonArray).orEmpty() }
            .mapNotNull { (it as? JsonObject)?.toTitle() }
            .distinctBy { it.id }
    }

    private suspend fun page(offset: Int, language: String): JsonObject =
        api.get("products/vods", UNAVAILABLE, maxBytes = 4_000_000L, language = language) {
            addQueryParameter("type[]", "VOD")
            addQueryParameter("type[]", "SERIAL")
            addQueryParameter("firstResult", offset.toString())
            addQueryParameter("maxResults", PAGE_SIZE.toString())
        } as? JsonObject ?: throw IOException(UNAVAILABLE)

    /**
     * The watch link of a series' first episode. Go3 has no watch link for a series as a whole
     * (`watch/…,vod-<series id>` is its error page), so a series Nuvio doesn't know opens there.
     */
    suspend fun firstEpisodeUrl(seriesId: Long): String? = try {
        seasonIds(seriesId).keys.sorted().firstNotNullOfOrNull { season ->
            episodes(seriesId, season)?.minByOrNull { it.key }?.value
        }?.let { "https://go3.lt/watch/${it.slug},episode-${it.id}" }
    } catch (error: Exception) {
        if (error is CancellationException) throw error
        null
    }

    private suspend fun seasonIds(seriesId: Long): Map<Int, Long> =
        synchronized(seasons) { seasons[seriesId] }
            ?: (api.get("products/vods/serials/$seriesId/seasons", UNAVAILABLE) as? JsonArray).orEmpty()
                .mapNotNull { row -> (row as? JsonObject)?.let { it.int("number") to it.long("id") } }
                .mapNotNull { (number, id) -> if (number != null && id != null) number to id else null }
                .toMap().also { synchronized(seasons) { seasons[seriesId] = it } }

    private suspend fun episodes(seriesId: Long, season: Int): Map<Int, Episode>? {
        val id = seasonIds(seriesId)[season] ?: return null
        synchronized(episodes) { episodes[id] }?.let { return it }
        return (api.get("products/vods/serials/$seriesId/seasons/$id/episodes", UNAVAILABLE) as? JsonArray).orEmpty()
            .mapNotNull { row ->
                val item = row as? JsonObject ?: return@mapNotNull null
                val number = item.int("episode") ?: return@mapNotNull null
                val episodeId = item.long("id") ?: return@mapNotNull null
                val slug = item.text("slug").takeIf(::isSlug) ?: return@mapNotNull null
                number to Episode(episodeId, slug, item.bool("payable") == false)
            }
            .toMap().also { synchronized(episodes) { episodes[id] = it } }
    }

    private suspend fun film(id: Long): Film? = try {
        val item = api.get("products/vods/$id", UNAVAILABLE, language = language()) as? JsonObject
        item?.let {
            Film(
                audio = it.languages("audioLanguages"),
                subtitles = it.languages("subtitleLanguages"),
                quality = when {
                    it.bool("uhd") == true -> "4K"
                    it.bool("hd") == true -> "1080p"
                    else -> null
                },
            )
        }
    } catch (error: Exception) {
        if (error is CancellationException) throw error
        null // Languages are a nicety: the source is offered without them.
    }

    private suspend fun products(): Set<Long> = productsLock.withLock {
        products?.takeIf { nowMs() - it.first < PRODUCTS_TTL_MS }?.second?.let { return it }
        val loaded = try {
            accountProducts()
        } catch (error: Exception) {
            if (error is CancellationException || error is Go3SignedOut) throw error
            throw Go3PlanUnknown()
        }
        if (loaded.isEmpty()) throw Go3PlanUnknown()
        products = nowMs() to loaded
        loaded
    }

    /** The titles the signed-in account may play, shared with the Go3 page; throws [Go3PlanUnknown]. */
    suspend fun owned(): Set<Long> = products()

    /** Forgets the account's titles, after a sign-in or sign-out. */
    fun forgetAccount() {
        products = null
    }

    companion object {
        /** Nuvio's language as Go3 understands it; the device language is the JVM's start-up one. */
        fun appGo3Language(): String {
            ThemeSettingsRepository.ensureLoaded()
            return Go3Language.of(ThemeSettingsRepository.selectedAppLanguage.value, System.getProperty("user.language"))
        }

        const val UNAVAILABLE = "Go3 catalogue unavailable. Retry."
        private const val PAGE_SIZE = 500
        private const val MAX_TITLES = 20_000
        private const val TITLES_TTL_MS = 12 * 60 * 60 * 1000L
        private const val PRODUCTS_TTL_MS = 6 * 60 * 60 * 1000L
        private val SLUG = Regex("""[a-z0-9][a-z0-9-]*""")
        private fun isSlug(value: String) = value.length <= 200 && SLUG.matches(value)

        // Go3 names an audio track by its country in places ("usa").
        private val LANGUAGE_CODES = mapOf(
            "eng" to "EN", "usa" to "EN", "gbr" to "EN", "rus" to "RU", "ltu" to "LT", "lit" to "LT",
            "lva" to "LV", "lav" to "LV", "est" to "ET", "ukr" to "UK", "pol" to "PL", "deu" to "DE",
            "ger" to "DE", "fra" to "FR", "fre" to "FR", "spa" to "ES", "esp" to "ES", "ita" to "IT",
        )

        internal fun JsonObject.toTitle(): Go3Title? {
            val type = text("type")
            if (type != "VOD" && type != "SERIAL") return null
            val id = long("id") ?: return null
            val slug = text("slug").takeIf(::isSlug) ?: return null
            val title = text("title").filterNot(Char::isISOControl).trim().take(250)
            val original = text("originalTitle").filterNot(Char::isISOControl).trim().take(250)
            if (title.isBlank() && original.isBlank()) return null
            return Go3Title(
                id = id,
                series = type == "SERIAL",
                slug = slug,
                title = title,
                originalTitle = original,
                year = int("year")?.takeIf { it in 1880..2100 },
                durationSeconds = int("duration")?.takeIf { it > 0 },
                free = bool("payable") == false,
            )
        }

        private fun JsonObject.languages(key: String): List<String> =
            (get(key) as? JsonArray).orEmpty().mapNotNull { row ->
                val code = (row as? JsonObject)?.text("key")?.lowercase() ?: return@mapNotNull null
                LANGUAGE_CODES[code] ?: code.takeIf { it.length == 2 }?.uppercase()
            }.distinct()

        private fun JsonObject.primitive(key: String) = get(key) as? JsonPrimitive
        private fun JsonObject.text(key: String) = primitive(key)?.contentOrNull.orEmpty()
        private fun JsonObject.long(key: String) = primitive(key)?.longOrNull
        private fun JsonObject.int(key: String) = primitive(key)?.intOrNull
        private fun JsonObject.bool(key: String) = primitive(key)?.booleanOrNull
    }
}
