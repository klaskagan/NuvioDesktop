package com.nuvio.app.features.palette

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.isReleasedBy
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.library.toMetaPreview
import com.nuvio.app.features.watching.application.WatchingState
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import kotlin.random.Random

/**
 * Surprise me: the palette action that opens the Details of a random title from the list the
 * Library's Save adds to (`LibraryRepository.saveList()`, so it follows the Library source and
 * names no tracker).
 *
 * The titles it can land on are the released ones you have neither watched nor started: a started
 * title is Continue watching's, and an unreleased one is Calendar's. When that leaves nothing (all
 * watched), every released title is in again, so the action still answers with a rewatch.
 */
internal fun surprisePool(
    saved: List<LibraryItem>,
    continueWatching: List<ContinueWatchingItem>,
    watchedKeys: Set<String>,
    fullyWatchedSeriesKeys: Set<String>,
    todayIsoDate: String,
): List<MetaPreview> {
    val released = saved.asSequence()
        .filter { it.isReleasedBy(todayIsoDate) }
        .distinctBy { it.id }
        .map { it.toMetaPreview() }
        .toList()
    val started = continueWatching.mapTo(HashSet()) { it.parentMetaId }
    val fresh = released.filter { it.id !in started && !WatchingState.isPosterWatched(watchedKeys, it, fullyWatchedSeriesKeys) }
    return fresh.ifEmpty { released }
}

/**
 * The Actions row, or null while there is nothing to land on. [about] says what it does, and
 * [listTitle] names the list it picks from after it (null or blank for Nuvio's own library).
 * Its other words are English, like every action's.
 */
internal fun surpriseActionItem(pool: List<MetaPreview>, label: String, about: String, listTitle: String?): PaletteItem? {
    if (pool.isEmpty()) return null
    return PaletteItem(
        key = "action:surprise",
        label = label,
        group = PaletteGroup.Actions,
        target = PaletteTarget.Surprise(pool),
        subtitle = listOfNotNull(about, listTitle?.takeIf { it.isNotBlank() }).joinToString(" · "),
        icon = Icons.Rounded.Casino,
        keywords = "random shuffle pick dice lucky roll watchlist what to watch tonight",
    )
}

/**
 * Picks for this run of the app, never saved. Every title in the pool has its turn before one comes
 * round again, and the same title never comes up twice in a row, so asking again always answers
 * with something else while there is something else. Each profile starts its own round: what one
 * profile was shown never counts for another.
 */
internal class SurprisePicker(private val random: Random = Random.Default) {
    private val shown = HashSet<String>()
    private var last: String? = null
    private var owner: Int? = null

    fun pick(pool: List<MetaPreview>, profileId: Int? = null): MetaPreview? {
        if (profileId != owner) {
            owner = profileId
            shown.clear()
            last = null
        }
        if (pool.isEmpty()) return null
        var choices = pool.filter { it.id !in shown }
        if (choices.isEmpty()) {
            shown.clear()
            choices = pool.filter { it.id != last }.ifEmpty { pool }
        }
        return choices.random(random).also {
            shown += it.id
            last = it.id
        }
    }
}

/** The app's one picker: the palette's row and anything else that asks share what was already shown. */
internal val PaletteSurprise = SurprisePicker()
