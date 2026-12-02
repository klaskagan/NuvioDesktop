package com.nuvio.app.features.palette

import androidx.compose.ui.graphics.vector.ImageVector
import com.nuvio.app.AppScreenTab
import com.nuvio.app.features.home.HomeTab
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.search.SearchTitleType
import com.nuvio.app.features.search.releaseYear
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.settings.SettingsSearchTarget

/*
 * The ⌘K command palette (Command palette design, https://claude.ai/artifact/3rhoCagjMPftqFKW4oWKNL).
 * Items come from what the app already has: places from the top bar and Home tabs, collection folders
 * from CollectionRepository, settings from the one registry (`settingsSearchEntries`). Never a second list.
 */

/** What the field searches. ← → switch it while the field is empty and no row is highlighted. */
internal enum class PaletteScope {
    All, Movies, Shows, Settings;

    fun next(): PaletteScope = entries[(ordinal + 1) % entries.size]
    fun previous(): PaletteScope = entries[(ordinal - 1 + entries.size) % entries.size]

    /** The title type a search in this scope asks for (null: both). */
    val titleType: SearchTitleType?
        get() = when (this) {
            Movies -> SearchTitleType.Movies
            Shows -> SearchTitleType.Shows
            else -> null
        }

    /** Settings never searches titles, so it sends no network request. */
    val searchesTitles: Boolean get() = this != Settings
}

/** Result groups, in the order they show (design "Typing · mixed results"). */
internal enum class PaletteGroup { TopHit, Titles, GoTo, Settings, Actions }

internal sealed interface PaletteTarget {
    data class Tab(val tab: AppScreenTab) : PaletteTarget
    data class HomeSection(val tab: HomeTab) : PaletteTarget
    data object Downloads : PaletteTarget
    data class Folder(val collectionId: String, val folderId: String, val title: String) : PaletteTarget
    /** A rail page of Settings. */
    data class SettingsRailPage(val page: SettingsPage) : PaletteTarget
    /** A row of the setting registry: opens the page that holds it. */
    data class Setting(val target: SettingsSearchTarget) : PaletteTarget
    /** A title from Search: opens its Details. */
    data class Title(val meta: MetaPreview) : PaletteTarget
}

internal data class PaletteItem(
    val key: String,
    val label: String,
    val group: PaletteGroup,
    val target: PaletteTarget,
    val subtitle: String? = null,
    val icon: ImageVector? = null,
    /** Other words that find the item (lowercase), searched only after the label. */
    val keywords: String = "",
    /** A title's poster, shown instead of [icon]. */
    val poster: String? = null,
)

/** [loading]: the Titles group while its search runs, drawn as placeholder rows (design "Loading titles"). */
internal data class PaletteSection(val group: PaletteGroup, val items: List<PaletteItem>, val loading: Boolean = false)

/** Titles listed under the Top hit, and the placeholder rows that stand in for them while they load. */
internal const val PaletteTitlesLimit = 5
internal const val PaletteTitlePlaceholders = 3

/** One answer of the palette's title search: Search's ranked results, and whether more are coming. */
internal data class PaletteTitles(val results: List<MetaPreview>, val finished: Boolean)

/** Titles wait this long after the last key before searching (design "Loading titles"). */
internal const val PaletteTitleDebounceMs = 150L

/** Placeholder rows show only when the answer takes longer than this after the last key. */
internal const val PaletteTitlePlaceholderDelayMs = 200L

/** "The Bear (2022)": what ⌘C copies from a highlighted title. */
internal fun MetaPreview.paletteCopyText(): String = releaseYear()?.let { "$name ($it)" } ?: name

/** A title row: poster, then "2022 · Series · ★ 8.5" (design "Typing · titles"). */
internal fun MetaPreview.toPaletteItem(filmLabel: String, seriesLabel: String): PaletteItem {
    val rating = (imdbRating?.toDoubleOrNull() ?: sortRating)?.takeIf { it > 0.0 }
    val subtitle = listOfNotNull(
        releaseYear()?.toString(),
        if (SearchTitleType.Movies.matches(type)) filmLabel else seriesLabel,
        rating?.let { "★ " + (kotlin.math.round(it * 10) / 10).toString() },
    ).joinToString(" · ")
    return PaletteItem(
        key = "title:$type:$id",
        label = name,
        group = PaletteGroup.Titles,
        target = PaletteTarget.Title(this),
        subtitle = subtitle,
        poster = poster,
    )
}

internal const val PaletteGoToLimit = 4
internal const val PaletteSettingsLimit = 6

/**
 * How well [query] matches an item: exact name, then prefix, then a word start, then anywhere in
 * the name, then every word somewhere in its name or [keywords], then the letters in order. Null
 * when it doesn't match at all (design "Decisions and motion", Ranking).
 */
internal fun paletteMatchScore(label: String, query: String, keywords: String = ""): Int? {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return 0
    val name = label.lowercase()
    return when {
        name == q -> 1000
        name.startsWith(q) -> 800
        name.split(' ', '-', '/', '&', '(', '›').any { it.startsWith(q) } -> 600
        name.contains(q) -> 400
        q.split(Regex("\\s+")).all { term -> name.contains(term) || keywords.contains(term) } -> 300
        q.length >= 2 && ' ' !in q && name.containsInOrder(q) -> 150
        else -> null
    }
}

private fun String.containsInOrder(letters: String): Boolean {
    var at = 0
    for (c in this) if (at < letters.length && c == letters[at]) at++
    return at == letters.length
}

/**
 * The typed state: the single best row leads as Top hit, then Titles, Go to, Settings and Actions,
 * each ranked by [paletteMatchScore] (ties keep the given order). Groups with no match are left out.
 * [settingsMatches] are already filtered the way Settings search filters (all words somewhere in
 * the row), so anything Settings search finds, the palette finds too.
 */
internal fun buildPaletteSections(
    query: String,
    scope: PaletteScope,
    goTo: List<PaletteItem>,
    settingsMatches: List<PaletteItem>,
    titles: List<PaletteItem> = emptyList(),
    titlesLoading: Boolean = false,
): List<PaletteSection> {
    if (query.isBlank()) return emptyList()
    fun ranked(items: List<PaletteItem>, limit: Int, keepUnmatched: Boolean = false) = items
        .mapIndexedNotNull { index, item ->
            // A setting found through its page ("Watch › Subtitles") ranks above one found only
            // through its description.
            // Settings are already filtered by Settings search, so their other words only decide
            // whether a row shows, never its place.
            val score = paletteMatchScore(item.label, query, if (keepUnmatched) "" else item.keywords)
                ?: if (!keepUnmatched) null
                else if (item.subtitle.orEmpty().lowercase().contains(query.trim().lowercase())) 250 else 200
            score?.let { Triple(item, it, index) }
        }
        .sortedWith(compareByDescending<Triple<PaletteItem, Int, Int>> { it.second }.thenBy { it.third })
        .take(limit)
    val showTitles = scope.searchesTitles
    val showLocal = scope == PaletteScope.All
    val showSettings = scope == PaletteScope.All || scope == PaletteScope.Settings
    // Titles keep Search's own order; only their Top hit claim uses the name score. One more than
    // the group lists, so five still show under a title that leads as Top hit.
    val titleRows = if (showTitles) titles.take(PaletteTitlesLimit + 1).mapIndexed { index, item ->
        Triple(item, paletteMatchScore(item.label, query, item.keywords) ?: 0, index)
    } else emptyList()
    val goToRows = if (showLocal) ranked(goTo, PaletteGoToLimit) else emptyList()
    val settingRows = if (showSettings) ranked(settingsMatches, PaletteSettingsLimit, keepUnmatched = true) else emptyList()

    // Top hit: exact or prefix matches only, so a weak letters-in-order hit never leads. Ties go to
    // places, then settings, then titles (a page named like the query beats a film called that).
    val topHit = (goToRows + settingRows + titleRows)
        .filter { it.second >= 600 }
        .maxByOrNull { it.second }
        ?.first
        ?.takeIf { scope == PaletteScope.All || scope == PaletteScope.Settings }
    fun group(group: PaletteGroup, rows: List<Triple<PaletteItem, Int, Int>>) =
        rows.map { it.first }.filter { it != topHit }.takeIf { it.isNotEmpty() }?.let { PaletteSection(group, it) }
    val titlesSection = if (showTitles && titlesLoading && titleRows.isEmpty()) {
        PaletteSection(PaletteGroup.Titles, emptyList(), loading = true)
    } else {
        group(PaletteGroup.Titles, titleRows)?.let { it.copy(items = it.items.take(PaletteTitlesLimit)) }
    }
    return listOfNotNull(
        topHit?.let { PaletteSection(PaletteGroup.TopHit, listOf(it)) },
        titlesSection,
        group(PaletteGroup.GoTo, goToRows),
        group(PaletteGroup.Settings, settingRows),
    )
}

/** The flat, keyboard-navigable order of rows. */
internal val List<PaletteSection>.rows: List<PaletteItem> get() = flatMap { it.items }
