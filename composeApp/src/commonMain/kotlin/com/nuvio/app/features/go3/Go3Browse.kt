package com.nuvio.app.features.go3

import com.nuvio.app.Go3Playback
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.PosterShape
import com.nuvio.app.features.tmdb.TmdbMetadataService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlin.math.abs

/** A Go3 film or series as Go3's own rows list it, with Go3's artwork. */
data class Go3Item(
    val id: Long,
    val series: Boolean,
    val slug: String,
    val title: String,
    val originalTitle: String,
    val year: Int?,
    val lead: String? = null,
    val poster: String? = null,
    val landscape: String? = null,
    val banner: String? = null,
    /** Go3's age rating (0 for all ages), or null when Go3 gives none. */
    val age: Int? = null,
    val genres: List<String> = emptyList(),
    /** Go3 marks a title not payable when every account may watch it. */
    val free: Boolean = false,
) {
    val previewId: String get() = "$PREVIEW_PREFIX$id"
    val watchUrl: String get() = "https://go3.lt/watch/$slug,vod-$id"

    companion object {
        const val PREVIEW_PREFIX = "go3:vod:"
    }
}

/** A Go3 competition or sport, with Go3's round badge when it has one. */
data class Go3Category(val id: Long, val title: String, val logo: String? = null)

/** One of Go3's rows: its films and series, or (on Sport) its programmes or its round sport badges. */
data class Go3Section(
    val id: Long,
    val title: String,
    val titles: List<Go3Item> = emptyList(),
    val events: List<Go3Event> = emptyList(),
    val categories: List<Go3Category> = emptyList(),
    /** Go3's whole count for the row, when it says (a row page lists only the first titles). */
    val total: Int? = null,
)

/** One of Go3's pages (Movies, Series, Kids…): its hero titles and rows, in Go3's order. */
data class Go3Page(val hero: List<Go3Item>, val sections: List<Go3Section>)

/** What Go3's whole catalogue grid asks Go3 for; Go3 filters these itself. */
data class Go3CatalogueQuery(
    val series: Boolean,
    val audio: Set<String> = emptySet(),
    val subtitles: Set<String> = emptySet(),
)

/** The desktop's reader of Go3's public catalogue, installed while the Go3 runtime is present. */
interface Go3BrowseSource {
    /** Remembered from the last plan check, so Home knows at start whether to show the Go3 row. */
    val rememberedSignedIn: Boolean?
    fun rememberSignedIn(signedIn: Boolean)
    suspend fun page(slug: String, language: String): Go3Page
    suspend fun section(id: Long, language: String): Go3Section
    suspend fun catalogue(query: Go3CatalogueQuery, language: String): List<Go3Item>
    /** The titles the signed-in account may play; throws [Go3SignedOut] when Go3 says no one is signed in, else [Go3PlanUnknown] when the plan cannot be read. */
    suspend fun owned(): Set<Long>
    fun language(): String
    /** Go3's own "Related competitions" (football's, as Go3's site lists them), with their badges. */
    suspend fun competitions(language: String): List<Go3Category> = emptyList()
    /** How many programmes Go3 lists under a category; 0 hides its badge. */
    suspend fun categoryCount(id: Long): Int = 0
    /** A category's programmes, as Go3 lists them (latest start first). */
    suspend fun categoryEvents(id: Long, language: String): List<Go3Event> = emptyList()
}

/** The account can't be asked which titles it owns: Go3 is signed out, or the helper is missing. */
class Go3PlanUnknown : Exception()

/** Go3's own page says no account is signed in (not merely that the plan could not be read). */
class Go3SignedOut : Exception()

/** The Go3 page's tabs, as Go3's own menu, and the Go3 pages each is filled from. */
enum class Go3Tab(val label: String, val pages: List<String>) {
    All("All", listOf("movies", "series")),
    Movies("Movies", listOf("movies")),
    Shows("Shows", listOf("series")),
    Kids("Kids", listOf("kids_go3")),
    Sport("Sport", listOf("sports", "setanta")),
    HboMax("HBO Max", listOf("HBO")),
    Originals("Go3 Originals", listOf("originals")),
    Paramount("Paramount+", listOf("paramount")),
}

/** A Go3 row as the page draws it: titles already narrowed to what can play somewhere. */
data class Go3Row(
    val id: Long,
    val title: String,
    val items: List<MetaPreview>,
    /** True when Go3 lists more than the row shows; its › opens the whole row. */
    val hasMore: Boolean,
    /** The row's whole list, for a "‹All movies›" row whose grid is the catalogue. */
    val catalogue: Go3CatalogueQuery? = null,
    /** A row of round competition or sport badges, each opening its programmes. */
    val badges: Boolean = false,
)

data class Go3TabContent(val hero: List<MetaPreview>, val rows: List<Go3Row>)

/**
 * Go3's films, series and sport rows for Home's My lists row and the Go3 page. A title the plan
 * includes is shown. One outside the plan stays only when Nuvio matches it, so another source can
 * play it from Details; otherwise it has nowhere to play and is left out.
 */
object Go3Browse {
    var source: Go3BrowseSource? = null
        set(value) {
            field = value
            _signedIn.value = value?.rememberedSignedIn == true
        }

    /** Movies or series search, for matching a Go3 title to Nuvio's; replaced in tests. */
    internal var search: suspend (series: Boolean, query: String) -> List<MetaPreview> = { series, query ->
        TmdbMetadataService.searchDiscoveryPage(television = series, page = 1, filters = emptyMap(), titleQuery = query).items
    }

    private val _signedIn = MutableStateFlow(false)

    /** Whether Nuvio is signed in to Go3, as the last plan check found. Home shows the Go3 row only then. */
    val signedIn: StateFlow<Boolean> = _signedIn.asStateFlow()

    val available: Boolean get() = source != null

    private val lock = Mutex()
    private val guard = SynchronizedObject()
    private var owned: Pair<Long, Set<Long>>? = null
    private val matches = mutableMapOf<Long, MetaPreview?>()
    private val known = mutableMapOf<String, Go3Item>()
    private val tabs = mutableMapOf<String, Pair<Long, Go3TabContent>>()
    private val matchGate = Semaphore(6)

    /** After Go3 is signed in or out in Settings: the plan is read again. */
    fun forgetAccount() {
        owned = null
        synchronized(guard) { tabs.clear() }
    }

    fun signedOut() {
        forgetAccount()
        setSignedIn(false)
    }

    private fun setSignedIn(value: Boolean) {
        if (_signedIn.value != value) _signedIn.value = value
        source?.rememberSignedIn(value)
    }

    /** The plan's titles, or null when Go3 is signed out. */
    suspend fun ownedOrNull(now: Long = nowMs()): Set<Long>? {
        val src = source ?: return null
        lock.withLock { owned?.takeIf { now - it.first < OWNED_TTL_MS }?.let { return it.second } }
        val loaded = try {
            src.owned().takeIf { it.isNotEmpty() }
        } catch (error: Go3SignedOut) {
            setSignedIn(false)
            return null
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            // Unreadable (helper busy or starting, network): the account is not taken as signed
            // out, or one failed check would hide the Go3 row from every later launch.
            return null
        }
        setSignedIn(loaded != null)
        if (loaded != null) lock.withLock { owned = now to loaded }
        return loaded
    }

    /** Checks the plan once, so a session signed in before Nuvio started shows its row. */
    suspend fun checkAccount() {
        ownedOrNull()
    }

    fun item(previewId: String): Go3Item? = synchronized(guard) { known[previewId] }

    /** A Go3 tab's hero and rows. Null when Go3 is signed out. */
    suspend fun tab(tab: Go3Tab, refresh: Boolean = false): Go3TabContent? {
        val src = source ?: return null
        val language = src.language()
        val cacheKey = "${tab.name}|$language"
        val now = nowMs()
        if (!refresh) synchronized(guard) { tabs[cacheKey] }?.takeIf { now - it.first < TAB_TTL_MS }?.let { return it.second }
        val plan = ownedOrNull() ?: return null
        val pages = coroutineScope { tab.pages.map { slug -> async { src.page(slug, language) } }.awaitAll() }
        val sport = tab == Go3Tab.Sport
        val rowsByPage = pages.mapIndexed { index, page -> rows(page.sections, plan, allRowFor(tab, tab.pages[index]), src, sport) }
        val rows = if (sport) listOfNotNull(competitionsRow(src, language)) + rowsByPage.flatten()
        else if (pages.size > 1) interleave(rowsByPage) else rowsByPage.flatten()
        val heroTitles = pages.flatMap { it.hero }.distinctBy { it.id }
        val hero = playable(heroTitles, plan).map { (item, match) ->
            val preview = item.preview()
            // A matched hero title gets Nuvio's logo and ratings, and opens its Details.
            match?.let { preview.copy(id = it.id, type = it.type, logo = it.logo) } ?: preview
        }
        val content = Go3TabContent(hero = interleaveItems(hero, tab), rows = rows.filter { it.items.isNotEmpty() }.distinctBy { it.id })
        synchronized(guard) { tabs[cacheKey] = now to content }
        return content
    }

    /** A row's whole list, for its grid. */
    suspend fun rowItems(id: Long): List<MetaPreview>? {
        val src = source ?: return null
        val plan = ownedOrNull() ?: return null
        val section = src.section(id, src.language())
        return section.events.map { remember(it) } + playable(section.titles, plan).map { it.first.preview() }
    }

    /**
     * A competition's or sport's programmes for its page, as Go3's own site groups them: live
     * now, upcoming (soonest first), then catch-up (newest first). A past programme without a
     * recording can't be watched and is left out. Each preview's status is its group.
     */
    suspend fun categoryItems(id: Long): List<MetaPreview>? {
        val src = source ?: return null
        val events = src.categoryEvents(id, src.language()) // latest start first
        val (live, upcoming, replay) = CATEGORY_GROUPS.map { state -> events.filter { it.state == state } }
        return (live + upcoming.asReversed() + replay).map(::remember)
    }

    /** The competition or sport a badge opens, or null for any other poster. */
    fun categoryId(preview: MetaPreview): Long? =
        preview.id.takeIf { preview.type == CATEGORY_TYPE }?.removePrefix(CATEGORY_PREFIX)?.toLongOrNull()

    /** Sport's first row: Go3's own related competitions, in Go3's order (Champions League, Premier League…). */
    private suspend fun competitionsRow(src: Go3BrowseSource, language: String): Go3Row? = coroutineScope {
        val competitions = try {
            src.competitions(language)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            emptyList()
        }
        val shown = competitions.map { async { it.takeIf { hasEvents(src, it.id) } } }.awaitAll().filterNotNull()
        shown.takeIf { it.isNotEmpty() }?.let {
            Go3Row(COMPETITIONS_ROW_ID, "Competitions", it.map(::badgePreview), hasMore = false, badges = true)
        }
    }

    private suspend fun hasEvents(src: Go3BrowseSource, id: Long): Boolean = try {
        src.categoryCount(id) > 0
    } catch (error: Exception) {
        if (error is CancellationException) throw error
        false
    }

    private fun badgePreview(category: Go3Category) = MetaPreview(
        id = "$CATEGORY_PREFIX${category.id}",
        type = CATEGORY_TYPE,
        name = category.title,
        poster = category.logo,
        posterShape = PosterShape.Square,
    )

    /** Go3's whole catalogue of films or series, as Go3 filters it, narrowed by the plan rule. */
    suspend fun catalogue(query: Go3CatalogueQuery): List<MetaPreview>? {
        val src = source ?: return null
        val plan = ownedOrNull() ?: return null
        val titles = src.catalogue(query, src.language())
        // The catalogue is thousands of titles: outside the plan only those already matched stay,
        // so the grid opens at once; the rest are matched the moment one of their rows shows them.
        return titles.filter { inPlan(it, plan) || synchronized(guard) { matches[it.id] } != null }.map { it.preview() }
    }

    /** Home's My lists row: Go3's Recently added & Trending films and series, interleaved. */
    suspend fun homeRow(): Go3Row? {
        val content = tab(Go3Tab.All) ?: return null
        val leads = content.rows.take(2)
        if (leads.isEmpty()) return null
        val src = source ?: return null
        val plan = ownedOrNull() ?: return null
        val whole = coroutineScope {
            leads.map { row -> async { runCatching { src.section(row.id, src.language()) }.getOrNull() } }.awaitAll()
        }
        val items = whole.mapIndexed { index, section ->
            section?.let { playable(it.titles, plan).map { pair -> pair.first.preview() } } ?: leads[index].items
        }
        return Go3Row(id = HOME_ROW_ID, title = "Go3", items = interleaveLists(items), hasMore = true)
    }

    /**
     * Opens [preview]: Nuvio's Details when the title is matched ([openDetails]), else the Go3
     * window. Returns false when it is not a Go3 title.
     */
    suspend fun open(preview: MetaPreview, openDetails: (MetaPreview) -> Unit): Boolean {
        val item = item(preview.id) ?: return false
        val match = match(item)
        if (match != null) openDetails(match) else watchUrl(item)?.let { Go3Playback.open?.invoke(Go3Playback.Request(it)) }
        return true
    }

    /** The desktop's lookup of a series' first episode link; null where Go3 isn't installed. */
    var firstEpisodeUrl: (suspend (seriesId: Long) -> String?)? = null

    /** Where the Go3 window opens [item]: a film's own link, a series' first episode. */
    suspend fun watchUrl(item: Go3Item): String? =
        if (item.series) firstEpisodeUrl?.invoke(item.id) else item.watchUrl

    /** The plan rule: playable titles in their order, each with Nuvio's match when one was looked up. */
    internal suspend fun playable(titles: List<Go3Item>, plan: Set<Long>): List<Pair<Go3Item, MetaPreview?>> = coroutineScope {
        titles.distinctBy { it.id }.map { item ->
            async {
                if (inPlan(item, plan)) item to synchronized(guard) { matches[item.id] }
                else match(item)?.let { item to it }
            }
        }.awaitAll().filterNotNull()
    }

    internal fun inPlan(item: Go3Item, plan: Set<Long>) = item.free || item.id in plan

    /** Nuvio's film or series for a Go3 title, or null when none is certain. Remembered. */
    suspend fun match(item: Go3Item): MetaPreview? {
        synchronized(guard) { if (item.id in matches) return matches[item.id] }
        val found = matchGate.withPermit {
            try {
                val names = listOf(item.originalTitle, item.title).filter { it.isNotBlank() }.distinct()
                names.firstNotNullOfOrNull { name -> Go3Match.pick(item, search(item.series, name)) }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                return null // A failed lookup is tried again next time.
            }
        }
        synchronized(guard) { matches[item.id] = found }
        return found
    }

    private suspend fun rows(
        sections: List<Go3Section>,
        plan: Set<Long>,
        allRow: Go3Row?,
        src: Go3BrowseSource,
        badges: Boolean,
    ): List<Go3Row> = coroutineScope {
        val loaded = sections.map { section ->
            async {
                if (section.categories.isNotEmpty()) {
                    // Go3's round sport badges, on Sport only; a sport with nothing listed is left out.
                    if (!badges) return@async null
                    val shown = section.categories.map { async { it.takeIf { hasEvents(src, it.id) } } }.awaitAll().filterNotNull()
                    return@async Go3Row(section.id, section.title, shown.map(::badgePreview), hasMore = false, badges = true)
                }
                val items = section.events.map(::remember) + playable(section.titles, plan).map { it.first.preview() }
                Go3Row(section.id, section.title, items, hasMore = section.total?.let { it > items.size } ?: true)
            }
        }.awaitAll().filterNotNull()
        // "All movies" leads with the first row's posters; its › opens the whole catalogue.
        listOfNotNull(allRow?.copy(items = loaded.firstOrNull()?.items.orEmpty())) + loaded
    }

    private fun allRowFor(tab: Go3Tab, page: String): Go3Row? = when {
        tab != Go3Tab.Movies && tab != Go3Tab.Shows -> null
        else -> Go3Row(
            id = if (page == "series") ALL_SERIES_ID else ALL_MOVIES_ID,
            title = if (page == "series") "All series" else "All movies",
            items = emptyList(),
            hasMore = true,
            catalogue = Go3CatalogueQuery(series = page == "series"),
        )
    }

    private fun remember(event: Go3Event): MetaPreview {
        Go3Catalog.remember(listOf(event))
        return event.preview()
    }

    internal fun Go3Item.preview(): MetaPreview {
        synchronized(guard) { known[previewId] = this }
        return MetaPreview(
            id = previewId,
            type = if (series) "series" else "movie",
            name = title.ifBlank { originalTitle },
            poster = poster ?: landscape,
            banner = banner ?: landscape,
            landscapePoster = landscape,
            posterShape = PosterShape.Poster,
            description = lead,
            releaseInfo = year?.toString(),
            ageRating = age?.let(::ageLabel),
            genres = genres,
        )
    }

    private fun interleave(groups: List<List<Go3Row>>): List<Go3Row> = interleaveLists(groups)

    private fun <T> interleaveLists(groups: List<List<T>>): List<T> = buildList {
        val longest = groups.maxOfOrNull { it.size } ?: 0
        for (i in 0 until longest) groups.forEach { group -> group.getOrNull(i)?.let(::add) }
    }

    private fun interleaveItems(items: List<MetaPreview>, tab: Go3Tab): List<MetaPreview> =
        if (tab == Go3Tab.All) interleaveLists(items.partition { it.type == "series" }.toList()) else items

    fun ageLabel(age: Int): String = if (age <= 0) "All ages" else "$age+"

    /** Go3's own logo, from Go3's public artwork host. */
    const val LOGO_URL = "https://static3.go3.tv/file/go3/resources/logos/OM.png"

    const val CATEGORY_TYPE = "go3-category"
    private const val CATEGORY_PREFIX = "go3:category:"
    const val COMPETITIONS_ROW_ID = -10L

    /** A badge page's groups, in order: a programme's state names its group. */
    val CATEGORY_GROUPS = listOf("live", "upcoming", "replay")
    const val HOME_ROW_ID = -1L
    const val ALL_MOVIES_ID = -2L
    const val ALL_SERIES_ID = -3L
    private const val OWNED_TTL_MS = 6 * 60 * 60 * 1000L
    private const val TAB_TTL_MS = 30 * 60 * 1000L

    internal var nowMs: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() }

    /** For tests. */
    internal fun reset() {
        owned = null
        synchronized(guard) { matches.clear() }
        synchronized(guard) { known.clear() }
        synchronized(guard) { tabs.clear() }
        _signedIn.value = false
    }
}

/** Picks Nuvio's search result that is the Go3 title: the same name, and a year that agrees. */
internal object Go3Match {
    fun pick(item: Go3Item, results: List<MetaPreview>): MetaPreview? {
        val names = setOf(Go3TitleMatcher.normalize(item.originalTitle), Go3TitleMatcher.normalize(item.title)) - ""
        val tolerance = if (item.series) 2 else 1
        val wantedType = if (item.series) "series" else "movie"
        val named = results.filter { it.type == wantedType && Go3TitleMatcher.normalize(it.name) in names }
        val year = item.year ?: return named.singleOrNull()
        return named.filter { result -> result.releaseInfo?.take(4)?.toIntOrNull()?.let { abs(it - year) <= tolerance } == true }
            .minByOrNull { result -> abs((result.releaseInfo?.take(4)?.toIntOrNull() ?: year) - year) }
    }
}
