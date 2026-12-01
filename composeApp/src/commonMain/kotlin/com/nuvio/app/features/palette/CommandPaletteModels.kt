package com.nuvio.app.features.palette

import androidx.compose.ui.graphics.vector.ImageVector
import com.nuvio.app.AppScreenTab
import com.nuvio.app.features.home.HomeTab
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
)

internal data class PaletteSection(val group: PaletteGroup, val items: List<PaletteItem>)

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
    val showTitles = scope != PaletteScope.Settings
    val showLocal = scope == PaletteScope.All
    val showSettings = scope == PaletteScope.All || scope == PaletteScope.Settings
    // Titles keep Search's own order; only their Top hit claim uses the name score.
    val titleRows = if (showTitles) titles.take(5).mapIndexed { index, item ->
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
    return listOfNotNull(
        topHit?.let { PaletteSection(PaletteGroup.TopHit, listOf(it)) },
        group(PaletteGroup.Titles, titleRows),
        group(PaletteGroup.GoTo, goToRows),
        group(PaletteGroup.Settings, settingRows),
    )
}

/** The flat, keyboard-navigable order of rows. */
internal val List<PaletteSection>.rows: List<PaletteItem> get() = flatMap { it.items }
