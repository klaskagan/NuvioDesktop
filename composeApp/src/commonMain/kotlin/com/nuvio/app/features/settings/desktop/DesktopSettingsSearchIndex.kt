package com.nuvio.app.features.settings.desktop

import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.settings.SettingsSearchEntry
import com.nuvio.app.features.settings.SettingsSearchTarget

/*
 * Settings search over the setting registry (`settingsSearchEntries` in SettingsSearch.kt: id, page,
 * label, section, search words). The same registry feeds the rail search here, and later Overview's
 * Add popover and card ids (design doc "Overview data"). Don't keep a second list.
 */

/** The rail page a registry entry lives on. */
internal val SettingsSearchEntry.desktopDestination: DesktopSettingsDestination
    get() = when (val target = target) {
        is SettingsSearchTarget.Page -> target.page.desktopDestination
        SettingsSearchTarget.Collections -> DesktopSettingsDestination.CatalogsDiscovery
        SettingsSearchTarget.SwitchProfile -> DesktopSettingsDestination.Profiles
        SettingsSearchTarget.CheckForUpdates -> DesktopSettingsDestination.About
    }

/** One rail page's matching rows, in rail order. */
internal data class DesktopSettingsSearchGroup(
    val destination: DesktopSettingsDestination,
    val entries: List<SettingsSearchEntry>,
)

/** Results for a query: settings grouped by rail page, and installed addons counted separately. */
internal data class DesktopSettingsSearchResults(
    val groups: List<DesktopSettingsSearchGroup>,
    val addons: List<ManagedAddon>,
) {
    val settingCount: Int get() = groups.sumOf { it.entries.size }
    val isEmpty: Boolean get() = groups.isEmpty() && addons.isEmpty()
}

internal fun settingsSearchTerms(query: String): List<String> =
    query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }

/**
 * Every registry entry whose label, description, page, section or rail page name contains all of
 * the query's words. Only pages in [destinations] (the rail as shown) count. Rows whose label
 * matches come first inside their page.
 */
internal fun desktopSettingsSearch(
    query: String,
    entries: List<SettingsSearchEntry>,
    destinations: List<DesktopSettingsDestination>,
    railTitles: Map<DesktopSettingsDestination, String>,
    addons: List<ManagedAddon> = emptyList(),
): DesktopSettingsSearchResults {
    val terms = settingsSearchTerms(query)
    if (terms.isEmpty()) return DesktopSettingsSearchResults(emptyList(), emptyList())
    val shown = destinations.toSet()
    val byDestination = entries
        .filter { it.desktopDestination in shown }
        .filter { entry ->
            val text = entry.searchableText + " " + railTitles[entry.desktopDestination].orEmpty().lowercase()
            terms.all { text.contains(it) }
        }
        .distinctBy { it.key }
        .groupBy { it.desktopDestination }
    val groups = railOrder(destinations).mapNotNull { destination ->
        val rows = byDestination[destination] ?: return@mapNotNull null
        val sorted = rows.sortedBy { entry -> if (terms.all { entry.title.lowercase().contains(it) }) 0 else 1 }
        DesktopSettingsSearchGroup(destination, sorted)
    }
    val addonHits = if (DesktopSettingsDestination.Addons !in shown) emptyList() else addons.filter { addon ->
        val text = (addon.displayTitle + " " + addon.manifest?.description.orEmpty()).lowercase()
        terms.all { text.contains(it) }
    }
    return DesktopSettingsSearchResults(groups, addonHits)
}

/** Rail order: Overview, then the six groups in order, each in its listed order. */
internal fun railOrder(destinations: List<DesktopSettingsDestination>): List<DesktopSettingsDestination> =
    destinations.sortedWith(compareBy({ it.group?.ordinal ?: -1 }, { it.ordinal }))

/**
 * Close spellings for a query with no matches (design frame "Settings search, no matches"): the
 * query with each unknown word replaced by its nearest word from the registry's labels, then up to
 * two short labels holding that word. At most three, never the query itself.
 */
internal fun settingsSearchSuggestions(
    query: String,
    entries: List<SettingsSearchEntry>,
    railTitles: Collection<String>,
): List<String> {
    val terms = settingsSearchTerms(query)
    if (terms.isEmpty()) return emptyList()
    val labels = (entries.map { it.title } + railTitles).map { it.lowercase() }
    val vocabulary = labels.flatMap { label -> label.split(Regex("[^\\p{L}\\p{N}]+")) }
        .filter { it.length >= 3 }
        .toSet()
    var corrected = false
    val fixed = terms.map { term ->
        if (vocabulary.any { it.startsWith(term) }) return@map term
        val limit = if (term.length <= 5) 1 else 2
        val best = vocabulary
            .map { word -> word to editDistance(term, word) }
            .filter { it.second <= limit }
            .minWithOrNull(compareBy({ it.second }, { it.first.length }, { it.first }))
            ?.first
        if (best != null) corrected = true
        best ?: term
    }
    if (!corrected) return emptyList()
    val first = fixed.joinToString(" ")
    val phrases = if (fixed.size != 1) emptyList() else labels
        .filter { label -> label != first && label.split(' ').size <= 4 && label.contains(first) }
        .distinct()
        .sortedWith(compareBy({ it.length }, { it }))
        .take(2)
    return (listOf(first) + phrases).distinct().take(3)
}

private fun editDistance(a: String, b: String): Int {
    if (a == b) return 0
    var previous = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val current = IntArray(b.length + 1)
        current[0] = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
        }
        previous = current
    }
    return previous[b.length]
}
