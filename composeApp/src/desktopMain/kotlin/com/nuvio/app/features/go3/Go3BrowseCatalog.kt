package com.nuvio.app.features.go3

import com.nuvio.app.core.storage.DesktopStorage
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Go3's own rows for the Go3 page and Home's My lists row, from Go3's public, credential-free API:
 * `products/sections/{page}` (a page's rows), `products/sections/{id}` (one row's whole list) and
 * `products/vods/filtering` (the catalogue, filtered by Go3 by audio and subtitle language).
 */
internal class Go3BrowseCatalog(
    private val api: Go3Api = Go3Api(),
    private val accountProducts: suspend () -> Set<Long>,
    private val language: () -> String = Go3VodCatalog::appGo3Language,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val store: DesktopStorage.Store? = runCatching { DesktopStorage.store("nuvio_go3") }.getOrNull(),
) : Go3BrowseSource {
    private val cache = mutableMapOf<String, Pair<Long, Any>>()

    override val rememberedSignedIn: Boolean? get() = store?.getBoolean(SIGNED_IN_KEY)

    override fun rememberSignedIn(signedIn: Boolean) {
        if (store?.getBoolean(SIGNED_IN_KEY) != signedIn) store?.putBoolean(SIGNED_IN_KEY, signedIn)
    }

    override fun language(): String = language.invoke()

    override suspend fun owned(): Set<Long> = try {
        accountProducts()
    } catch (error: Exception) {
        if (error is kotlinx.coroutines.CancellationException || error is Go3SignedOut) throw error
        throw Go3PlanUnknown()
    }

    override suspend fun page(slug: String, language: String): Go3Page = cached("page|$slug|$language") {
        require(SLUG.matches(slug))
        val rows = api.get("products/sections/$slug", UNAVAILABLE, maxBytes = 6_000_000L, language = language) as? JsonArray
            ?: throw IOException(UNAVAILABLE)
        decodePage(rows, Instant.ofEpochMilli(nowMs()))
    }

    override suspend fun section(id: Long, language: String): Go3Section = cached("section|$id|$language") {
        val row = api.get("products/sections/$id", UNAVAILABLE, maxBytes = 8_000_000L, language = language) as? JsonObject
            ?: throw IOException(UNAVAILABLE)
        decodeSection(row, Instant.ofEpochMilli(nowMs())) ?: Go3Section(id, row.text("title"))
    }

    override suspend fun catalogue(query: Go3CatalogueQuery, language: String): List<Go3Item> {
        val key = "catalogue|${query.series}|${query.audio.sorted()}|${query.subtitles.sorted()}|$language"
        return cached(key) {
            coroutineScope {
                val first = cataloguePage(query, language, 0)
                val total = ((first["meta"] as? JsonObject)?.long("totalCount") ?: 0L).toInt().coerceAtMost(MAX_CATALOGUE)
                val gate = Semaphore(4)
                val rest = (PAGE_SIZE until total step PAGE_SIZE).map { offset ->
                    async { gate.withPermit { cataloguePage(query, language, offset) } }
                }.awaitAll()
                (listOf(first) + rest).flatMap { (it["items"] as? JsonArray).orEmpty() }
                    .mapNotNull { (it as? JsonObject)?.let(::decodeItem) }
                    .distinctBy { it.id }
            }
        }
    }

    /** The "Related competitions" row of Go3's football page, the badges Go3's own site shows. */
    override suspend fun competitions(language: String): List<Go3Category> = cached("competitions|$language") {
        val rows = api.get("products/sections/v2/category_detail_sport", UNAVAILABLE, language = language) {
            addQueryParameter("categoryId", FOOTBALL_CATEGORY.toString())
        } as? JsonArray ?: throw IOException(UNAVAILABLE)
        rows.mapNotNull { it as? JsonObject }.filter { it.text("layout") == ROUND_LAYOUT }
            .firstNotNullOfOrNull(::decodeBadges)?.categories.orEmpty()
    }

    override suspend fun categoryCount(id: Long): Int = cached("category-count|$id") {
        val root = api.get("products/lives/programmes/catalog", UNAVAILABLE) {
            addQueryParameter("categoryId[]", id.toString())
            addQueryParameter("firstResult", "0")
            addQueryParameter("maxResults", "1")
        } as? JsonObject ?: throw IOException(UNAVAILABLE)
        (root["meta"] as? JsonObject)?.int("totalCount") ?: 0
    }

    /** Not cached: a programme's live, upcoming or replay state is read at the moment the grid opens. */
    override suspend fun categoryEvents(id: Long, language: String): List<Go3Event> {
        val at = Instant.ofEpochMilli(nowMs())
        val events = linkedMapOf<String, Go3Event>()
        var offset = 0
        repeat(MAX_EVENT_PAGES) {
            val root = api.get("products/lives/programmes/catalog", UNAVAILABLE, maxBytes = 6_000_000L, language = language) {
                addQueryParameter("categoryId[]", id.toString())
                addQueryParameter("firstResult", offset.toString())
                addQueryParameter("maxResults", EVENT_PAGE.toString())
                addQueryParameter("sort", "since")
                addQueryParameter("order", "DESC")
            } as? JsonObject ?: throw IOException(UNAVAILABLE)
            val rows = (root["items"] as? JsonArray).orEmpty()
            rows.mapNotNull { row -> (row as? JsonObject)?.let { (it["item"] as? JsonObject) ?: it } }
                .mapNotNull { Go3PublicCatalog.decodeProgramme(it, at) }
                .forEach { events.putIfAbsent(it.id, it) }
            offset += rows.size
            val total = (root["meta"] as? JsonObject)?.int("totalCount")
            if (rows.isEmpty() || (total?.let { offset >= it } ?: (rows.size < EVENT_PAGE))) return events.values.toList()
        }
        return events.values.toList()
    }

    private suspend fun cataloguePage(query: Go3CatalogueQuery, language: String, offset: Int): JsonObject =
        api.get("products/vods/filtering", UNAVAILABLE, maxBytes = 8_000_000L, language = language) {
            addQueryParameter("type[]", if (query.series) "SERIAL" else "VOD")
            query.audio.filter(LANGUAGE::matches).sorted().forEach { addQueryParameter("audioLanguage[]", it) }
            query.subtitles.filter(LANGUAGE::matches).sorted().forEach { addQueryParameter("subtitleLanguage[]", it) }
            addQueryParameter("firstResult", offset.toString())
            addQueryParameter("maxResults", PAGE_SIZE.toString())
        } as? JsonObject ?: throw IOException(UNAVAILABLE)

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> cached(key: String, load: suspend () -> T): T {
        val now = nowMs()
        synchronized(cache) { cache[key] }?.takeIf { now - it.first < TTL_MS }?.let { return it.second as T }
        val loaded = load()
        synchronized(cache) { cache[key] = now to loaded }
        return loaded
    }

    companion object {
        const val UNAVAILABLE = "Go3 catalogue unavailable. Retry."
        private const val SIGNED_IN_KEY = "signed_in"
        private const val TTL_MS = 30 * 60 * 1000L
        private const val PAGE_SIZE = 500
        private const val MAX_CATALOGUE = 10_000
        private const val EVENT_PAGE = 100
        private const val FOOTBALL_CATEGORY = 4699682L
        private const val MAX_EVENT_PAGES = 5
        private val SLUG = Regex("""[A-Za-z0-9_]{1,40}""")
        private val ITEM_SLUG = Regex("""[a-z0-9][a-z0-9-]*""")
        private val LANGUAGE = Regex("""[a-z]{3}""")

        /** Layouts that are rows of titles; banners, logo strips, round shortcuts and the guide are left out. */
        private val ROW_LAYOUTS = setOf("COLLECTION", "ONE_LINE", "LIVE")

        /** Go3's round shortcuts; on the sports page these are its sports, each a category. */
        private const val ROUND_LAYOUT = "ONE_LINE_ROUND"

        internal fun decodePage(rows: JsonArray, at: Instant): Go3Page {
            val sections = rows.mapNotNull { it as? JsonObject }
            val hero = sections.filter { it.text("layout") == "HERO" }
                .flatMap { it.elements() }.mapNotNull(::decodeItem)
            return Go3Page(
                hero = hero.distinctBy { it.id },
                sections = sections.mapNotNull { row ->
                    when (row.text("layout")) {
                        in ROW_LAYOUTS -> decodeSection(row, at)
                        ROUND_LAYOUT -> decodeBadges(row)
                        else -> null
                    }
                },
            )
        }

        internal fun decodeSection(row: JsonObject, at: Instant): Go3Section? {
            val id = row.long("id") ?: return null
            val title = row.text("title").filterNot(Char::isISOControl).trim().take(120)
            if (title.isBlank()) return null
            val elements = row.elements()
            val titles = elements.mapNotNull(::decodeItem).distinctBy { it.id }
            val events = elements.mapNotNull { Go3PublicCatalog.decodeProgramme(it, at) }.distinctBy { it.id }
            if (titles.isEmpty() && events.isEmpty()) return null
            val total = (row["meta"] as? JsonObject)?.long("totalCount")?.toInt()
            return Go3Section(id, title, titles, events, total = total)
        }

        /** A round row of Go3 categories (sports), each with its 1:1 badge. */
        internal fun decodeBadges(row: JsonObject): Go3Section? {
            val id = row.long("id") ?: return null
            val title = row.text("title").filterNot(Char::isISOControl).trim().take(120)
            val categories = row.elements().mapNotNull(::decodeCategory).distinctBy { it.id }
            if (title.isBlank() || categories.isEmpty()) return null
            return Go3Section(id, title, categories = categories)
        }

        internal fun decodeCategory(item: JsonObject): Go3Category? {
            if (item.text("type") != "DETAIL") return null
            val id = item.long("id") ?: return null
            val title = item.text("title").ifBlank { item.text("name") }.filterNot(Char::isISOControl).trim().take(80)
            if (title.isBlank()) return null
            val badge = (item["images"] as? JsonObject).image("1x1")?.let { sized(it, 320, 320) }
            return Go3Category(id, title, badge)
        }

        private fun JsonObject.elements(): List<JsonObject> =
            (get("elements") as? JsonArray).orEmpty().mapNotNull { element ->
                val wrapper = element as? JsonObject ?: return@mapNotNull null
                (wrapper["item"] as? JsonObject) ?: wrapper
            }

        internal fun decodeItem(item: JsonObject): Go3Item? {
            val type = item.text("type")
            if (type != "VOD" && type != "SERIAL") return null
            val id = item.long("id") ?: return null
            val slug = item.text("slug").takeIf { it.length <= 200 && ITEM_SLUG.matches(it) } ?: return null
            val title = item.text("title").filterNot(Char::isISOControl).trim().take(250)
            val original = item.text("originalTitle").filterNot(Char::isISOControl).trim().take(250)
            if (title.isBlank() && original.isBlank()) return null
            val images = item["images"] as? JsonObject
            val wide = images.image("16x9")
            return Go3Item(
                id = id,
                series = type == "SERIAL",
                slug = slug,
                title = title,
                originalTitle = original,
                year = item.int("year")?.takeIf { it in 1880..2100 },
                lead = item.text("lead").filterNot(Char::isISOControl).trim().take(600).ifBlank { null },
                poster = images.image("3x4"),
                landscape = wide?.let { sized(it, 960, 540) },
                banner = wide,
                age = item.int("rating")?.takeIf { it in 0..21 },
                genres = (item["genres"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.text("name")?.trim()?.takeIf(String::isNotBlank) }
                    .filterNot { it.equals("Disney", true) }.take(6),
                free = item.bool("payable") == false,
            )
        }

        private fun JsonObject?.image(ratio: String): String? =
            (this?.get(ratio) as? JsonArray).orEmpty().asSequence().mapNotNull { it as? JsonObject }
                .flatMap { sequenceOf(it.text("mainUrl"), it.text("miniUrl")) }
                .mapNotNull(Go3PublicCatalog::artworkUrl).firstOrNull()

        /** Go3's scaler serves any size; rows don't need the 1920 px original. */
        private fun sized(url: String, width: Int, height: Int): String =
            url.toHttpUrlOrNull()?.newBuilder()
                ?.setQueryParameter("dstw", width.toString())
                ?.setQueryParameter("dsth", height.toString())
                ?.build()?.toString() ?: url

        private fun JsonObject.primitive(key: String) = get(key) as? JsonPrimitive
        private fun JsonObject.text(key: String) = primitive(key)?.contentOrNull.orEmpty()
        private fun JsonObject.long(key: String) = primitive(key)?.longOrNull
        private fun JsonObject.int(key: String) = primitive(key)?.intOrNull
        private fun JsonObject.bool(key: String) = primitive(key)?.booleanOrNull
    }
}
