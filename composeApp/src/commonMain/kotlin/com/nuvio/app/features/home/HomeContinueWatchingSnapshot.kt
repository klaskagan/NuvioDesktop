package com.nuvio.app.features.home

import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The Continue watching list Home shows, in Home's order, for other surfaces (the ⌘K palette)
 * that offer Resume. Home builds it (progress, Up next, shuffle, custom posters) and publishes it
 * here instead of anyone computing a second list. Home stays composed on desktop once visited.
 */
internal object HomeContinueWatchingSnapshot {
    /** The profile the list belongs to, and the list. Empty while Continue watching is hidden. */
    data class Shelf(val profileId: Int, val items: List<ContinueWatchingItem>)

    private val _shelf = MutableStateFlow<Shelf?>(null)
    val shelf: StateFlow<Shelf?> = _shelf.asStateFlow()

    fun publish(profileId: Int, items: List<ContinueWatchingItem>) {
        _shelf.value = Shelf(profileId, items)
    }
}
