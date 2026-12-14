package com.nuvio.app.features.palette

import androidx.compose.ui.graphics.vector.ImageVector
import com.nuvio.app.AppScreenTab
import com.nuvio.app.features.home.HomeTab
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.search.SearchPerson
import com.nuvio.app.features.search.SearchTitleType
import com.nuvio.app.features.search.searchPersonSubtitle
import com.nuvio.app.features.search.releaseYear
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.settings.SettingsSearchTarget
import com.nuvio.app.features.settings.desktop.OverviewControl
import com.nuvio.app.features.settings.desktop.OverviewKeyedControl
import com.nuvio.app.features.watchprogress.ContinueWatchingItem

/*
 * The ⌘K command palette (Command palette design, https://claude.ai/artifact/3rhoCagjMPftqFKW4oWKNL).
 * Items come from what the app already has: places from the top bar and Home tabs, collection folders
 * from CollectionRepository, settings from the one registry (`settingsSearchEntries`). Never a second list.
 */

/** What the field searches. ← → switch it while the field is empty and no row is highlighted. */
internal enum class PaletteScope {
    All, Movies, Shows, Settings;

    /** → stops at Settings and ← at All: no wrapping round (owner, 2 Dec 2026). */
    fun next(): PaletteScope = entries[(ordinal + 1).coerceAtMost(entries.lastIndex)]
    fun previous(): PaletteScope = entries[(ordinal - 1).coerceAtLeast(0)]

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

/**
 * Result groups. Typed: Top hit, Titles, People, Go to, Settings, Actions (design "Typing · mixed results").
 * Empty field: Continue watching, Recent, Recent searches (design "Palette · open").
 */
internal enum class PaletteGroup { TopHit, ContinueWatching, Titles, People, GoTo, Settings, Actions, Recent, RecentSearches }

/** What an action row does (design "Actions"). Each runs at once and closes the palette. */
internal enum class PaletteAction { SwitchProfile, CheckForUpdates, ToggleFullscreen }

internal sealed interface PaletteTarget {
    data class Tab(val tab: AppScreenTab) : PaletteTarget
    data class HomeSection(val tab: HomeTab) : PaletteTarget
    data object Downloads : PaletteTarget
    /** Trailer reels, the feed of official trailers (Home design "Trailer reels"). */
    data object TrailerReels : PaletteTarget
    data class Folder(val collectionId: String, val folderId: String, val title: String) : PaletteTarget
    /** A rail page of Settings. */
    data class SettingsRailPage(val page: SettingsPage) : PaletteTarget
    /**
     * A row of the setting registry: opens the page that holds it and lands on [row] in [section]
     * (`DesktopSettingsRowFocus`). Blank for a recent pick saved before rows were kept: the page just opens.
     */
    data class Setting(val target: SettingsSearchTarget, val row: String = "", val section: String = "") : PaletteTarget
    /** A title from Search: opens its Details. */
    data class Title(val meta: MetaPreview) : PaletteTarget
    /** A person from Search's people: opens the person page the way Search's person card does. */
    data class Person(val person: SearchPerson) : PaletteTarget
    /** A Continue watching item: resumes playback the way Home's card does. */
    data class Resume(val item: ContinueWatchingItem) : PaletteTarget
    data class Action(val action: PaletteAction) : PaletteTarget
    /** Surprise me: opens the Details of a random title from [pool] (`surprisePool`, `SurprisePicker`). */
    data class Surprise(val pool: List<MetaPreview>) : PaletteTarget
    /** A recent search chip: puts the query back in the field, the palette stays open. */
    data class Query(val text: String) : PaletteTarget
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
    /** A title's poster or a person's photo, shown instead of [icon]. */
    val poster: String? = null,
    /** A Continue watching still (64 × 36 with a progress bar), shown instead of [icon]. */
    val still: String? = null,
    val progress: Float? = null,
    /** The Continue watching item behind this row: Resume on its row, ⌘↵ on a title row. */
    val resume: ContinueWatchingItem? = null,
    /** The resume label on a title row, "S3 E2" (design "Typing · titles"). */
    val resumeLabel: String? = null,
    /** Keys an action already has, shown on its row so the palette teaches them. */
    val shortcut: List<String> = emptyList(),
    /** A setting row's current value at its end, and how ⌘↵ changes it (design "Settings hits"). */
    val value: PaletteSettingValue? = null,
)

/**
 * A setting's current value on its palette row. [change] flips a switch or steps a 2 to 4 option
 * choice to the next option, wrapping; null when the row only shows the value (a menu).
 * Equal by what the row shows, so a rebuilt row with a fresh callback doesn't redo the results.
 */
internal class PaletteSettingValue(val label: String, val change: (() -> Unit)? = null) {
    val changeable: Boolean get() = change != null
    override fun equals(other: Any?): Boolean = other is PaletteSettingValue && other.label == label && other.changeable == changeable
    override fun hashCode(): Int = label.hashCode() * 31 + changeable.hashCode()
    override fun toString(): String = "PaletteSettingValue($label, changeable=$changeable)"
}

/** Choices the palette steps through with ⌘↵: more options than this only show their value. */
internal const val PaletteChoiceStepLimit = 4

/**
 * The value an Overview control shows on a palette row (Settings → Overview's own controls, never a
 * second list): a switch says On or Off, a choice its selected label, a menu its selected option.
 * Actions show nothing. [changeable] false (a row hidden behind another setting, or a change that
 * asks first on its page) shows the value without a way to change it.
 */
internal fun OverviewControl.paletteValue(on: String, off: String, changeable: Boolean = true): PaletteSettingValue? = when (this) {
    is OverviewControl.Toggle -> PaletteSettingValue(if (checked) on else off, if (changeable) { { onChange(!checked) } } else null)
    is OverviewControl.Choice -> labels[selected]?.let { label ->
        val step = changeable && options.size in 2..PaletteChoiceStepLimit
        PaletteSettingValue(label, if (step) { { onSelect(options[(options.indexOf(selected) + 1).mod(options.size)]) } } else null)
    }
    is OverviewControl.Menu -> PaletteSettingValue(options.firstOrNull { it.value == selected }?.label ?: label)
    is OverviewControl.Action -> null
}

/**
 * Setting rows (`setting:<registry key>`) take the value of their Overview control. A row hidden
 * behind another setting ([hiddenKeys]) shows none: its page doesn't show it either. Rail page rows
 * and rows without a control are left as they are.
 */
internal fun List<PaletteItem>.withSettingValues(
    controls: Map<String, OverviewKeyedControl>,
    hiddenKeys: Set<String>,
    on: String,
    off: String,
): List<PaletteItem> = map { item ->
    val key = item.key.removePrefix(PaletteSettingKeyPrefix).takeIf { item.key.startsWith(PaletteSettingKeyPrefix) } ?: return@map item
    if (key in hiddenKeys) return@map item
    val keyed = controls[key] ?: return@map item
    item.copy(value = keyed.control.paletteValue(on, off, changeable = !keyed.asksFirst))
}

/** The key prefix of a setting registry row in the palette. */
internal const val PaletteSettingKeyPrefix = "setting:"

/** [loading]: the Titles group while its search runs, drawn as placeholder rows (design "Loading titles"). */
internal data class PaletteSection(val group: PaletteGroup, val items: List<PaletteItem>, val loading: Boolean = false)

/** Titles listed under the Top hit, and the placeholder rows that stand in for them while they load. */
internal const val PaletteTitlesLimit = 5
internal const val PaletteTitlePlaceholders = 3

/**
 * One answer of the palette's title search: Search's ranked results, whether more are coming, and
 * the people the same search found (usually in a later answer than the first titles).
 */
internal data class PaletteTitles(
    val results: List<MetaPreview>,
    val finished: Boolean,
    val people: List<SearchPerson> = emptyList(),
)

/** People listed in All, in Search's own order (Movies, Shows and Settings show none). */
internal const val PalettePeopleLimit = 3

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

/**
 * A person row: photo, then what Search's compact people rows say ("Acting · Known for Dune, Wonka").
 * [knownFor] formats Search's own "Known for …" string (search_person_known_for) with the titles.
 */
internal fun SearchPerson.toPaletteItem(knownFor: (String) -> String): PaletteItem = PaletteItem(
    key = "person:$tmdbId",
    label = name,
    group = PaletteGroup.People,
    target = PaletteTarget.Person(this),
    subtitle = searchPersonSubtitle(department, knownForTitles.takeIf { it.isNotEmpty() }?.let { knownFor(it.joinToString(", ")) }),
    poster = profilePhoto,
)

internal const val PaletteGoToLimit = 4
internal const val PaletteSettingsLimit = 6
internal const val PaletteActionsLimit = 5

/** Empty field: the top 3 of Continue watching, the last 5 picks, and up to 4 recent searches. */
internal const val PaletteContinueWatchingLimit = 3
internal const val PaletteRecentLimit = 5
internal const val PaletteRecentSearchLimit = 4

/** ">" first shows only actions (design "Actions"). */
internal const val PaletteActionsPrefix = '>'

/**
 * The empty field in All (design "Palette · open"): Continue watching, Recent and Recent searches.
 * [lastQuery] leads the chips. A profile with none of these gets the Go to places instead, so the
 * panel is never blank. Other scopes start empty: their placeholder says what they search.
 */
internal fun buildPaletteEmptySections(
    scope: PaletteScope,
    continueWatching: List<PaletteItem>,
    recents: List<PaletteItem>,
    recentSearches: List<String>,
    lastQuery: String?,
    goTo: List<PaletteItem>,
): List<PaletteSection> {
    if (scope != PaletteScope.All) return emptyList()
    val chips = (listOfNotNull(lastQuery?.trim()?.takeIf { it.isNotEmpty() }) + recentSearches.map { it.trim() })
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
        .take(PaletteRecentSearchLimit)
        .map { PaletteItem("search:$it", it, PaletteGroup.RecentSearches, PaletteTarget.Query(it)) }
    val sections = listOfNotNull(
        continueWatching.take(PaletteContinueWatchingLimit).takeIf { it.isNotEmpty() }?.let { PaletteSection(PaletteGroup.ContinueWatching, it) },
        recents.take(PaletteRecentLimit).takeIf { it.isNotEmpty() }?.let { PaletteSection(PaletteGroup.Recent, it) },
        chips.takeIf { it.isNotEmpty() }?.let { PaletteSection(PaletteGroup.RecentSearches, it) },
    )
    return sections.ifEmpty { listOf(PaletteSection(PaletteGroup.GoTo, goTo.filter { it.target !is PaletteTarget.Folder })) }
}

/**
 * Title rows of shows and films in Continue watching say so and carry its item, so ⌘↵ resumes
 * (design "Typing · titles"). Other titles are left as they are: only Continue watching resumes.
 */
internal fun List<PaletteItem>.withContinueWatching(
    continueWatching: List<ContinueWatchingItem>,
    inContinueWatching: String,
    resumeLabel: (ContinueWatchingItem) -> String,
): List<PaletteItem> {
    if (continueWatching.isEmpty()) return this
    val byId = continueWatching.groupBy { it.parentMetaId }.mapValues { it.value.first() }
    return map { item ->
        val meta = (item.target as? PaletteTarget.Title)?.meta ?: return@map item
        val resume = byId[meta.id] ?: return@map item
        item.copy(
            subtitle = listOfNotNull(item.subtitle?.takeIf { it.isNotBlank() }, inContinueWatching).joinToString(" · "),
            resume = resume,
            resumeLabel = resumeLabel(resume),
        )
    }
}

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
 * The typed state: the single best row leads as Top hit, then Titles, People (All only), Go to,
 * Settings and Actions, each ranked by [paletteMatchScore] (ties keep the given order). Groups with
 * no match are left out.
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
    actions: List<PaletteItem> = emptyList(),
    people: List<PaletteItem> = emptyList(),
): List<PaletteSection> {
    if (query.isBlank()) return emptyList()
    // ">" first: actions only, the rest of the text filters them.
    if (query.trimStart().startsWith(PaletteActionsPrefix)) {
        if (scope != PaletteScope.All) return emptyList()
        val rest = query.trimStart().drop(1).trim()
        val rows = if (rest.isEmpty()) actions else actions
            .mapIndexedNotNull { index, item -> paletteMatchScore(item.label, rest, item.keywords)?.let { Triple(item, it, index) } }
            .sortedWith(compareByDescending<Triple<PaletteItem, Int, Int>> { it.second }.thenBy { it.third })
            .map { it.first }
        return listOfNotNull(rows.takeIf { it.isNotEmpty() }?.let { PaletteSection(PaletteGroup.Actions, it) })
    }
    fun ranked(items: List<PaletteItem>, limit: Int, keepUnmatched: Boolean = false) = items
        .mapIndexedNotNull { index, item ->
            // A setting found through its page ("Watch › Subtitles") ranks above one found only
            // through its description.
            // Settings are already filtered by Settings search, so their other words only decide
            // whether a row shows, never its place.
            val score = paletteMatchScore(item.label, query, if (keepUnmatched) "" else item.keywords)
                ?: if (!keepUnmatched) null
                else if (item.rankedSubtitle.lowercase().contains(query.trim().lowercase())) 250 else 200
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
    // People keep Search's order too, in All only (a Movies or Shows search may still find them).
    val peopleRows = if (showLocal) people.take(PalettePeopleLimit + 1).mapIndexed { index, item ->
        Triple(item, paletteMatchScore(item.label, query, item.keywords) ?: 0, index)
    } else emptyList()
    val goToRows = if (showLocal) ranked(goTo, PaletteGoToLimit) else emptyList()
    val settingRows = if (showSettings) ranked(settingsMatches, PaletteSettingsLimit, keepUnmatched = true) else emptyList()
    val actionRows = if (showLocal) ranked(actions, PaletteActionsLimit) else emptyList()

    // Top hit: exact or prefix matches only, so a weak letters-in-order hit never leads. Ties go to
    // places, then settings, then titles, then people (a page named like the query beats a film
    // called that, and a film beats a person of the same name).
    val topHit = (goToRows + settingRows + actionRows + titleRows + peopleRows)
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
        group(PaletteGroup.People, peopleRows)?.let { it.copy(items = it.items.take(PalettePeopleLimit)) },
        group(PaletteGroup.GoTo, goToRows),
        group(PaletteGroup.Settings, settingRows),
        group(PaletteGroup.Actions, actionRows),
    )
}

/**
 * The part of a row's subtitle that ranks it: a setting's crumb only, never its "Turn on … to see it"
 * line, so changing a setting from the palette (which can hide or show other rows) never moves rows.
 */
private val PaletteItem.rankedSubtitle: String
    get() = subtitle.orEmpty().let { if (target is PaletteTarget.Setting) it.substringBefore(" · ") else it }

/** The flat, keyboard-navigable order of rows. */
internal val List<PaletteSection>.rows: List<PaletteItem> get() = flatMap { it.items }
