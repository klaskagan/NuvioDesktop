package com.nuvio.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshotFlow
import androidx.navigation3.runtime.NavEntryDecorator

/**
 * Navigation 3's saveable-state decorator drops a page's saved state (scroll, selected tab) as soon
 * as the page leaves the back stack. Desktop history can still return to such a page (leave Details
 * through the top bar, then Back), so this keeps the state while the page's key is in [returnableKeys]
 * and drops it once history forgets the page. Without a history it behaves like the stock decorator.
 */
internal class HistorySavedStateDecorator<T : Any> private constructor(
    private val retention: SavedStateRetention,
    holder: SaveableStateHolder,
    isFreshOpen: (contentKey: Any) -> Boolean,
) : NavEntryDecorator<T>(
    onPop = retention::onPop,
    decorate = { entry ->
        // A page opened anew (a poster click) starts fresh even if history still holds its state.
        if (isFreshOpen(entry.contentKey)) retention.forget(entry.contentKey)
        holder.SaveableStateProvider(entry.contentKey) { entry.Content() }
    },
) {
    constructor(
        holder: SaveableStateHolder,
        returnableKeys: () -> Set<Any>,
        isFreshOpen: (contentKey: Any) -> Boolean = { false },
    ) : this(SavedStateRetention(holder::removeState, returnableKeys), holder, isFreshOpen)

    fun purge() = retention.purge()
}

/**
 * [returnableKeys] is worked out once per call and looked up per page: checking each kept page against
 * the whole history again made a long session's cleanup grow quadratically (NUVIO-BUG-171).
 */
internal class SavedStateRetention(
    private val removeState: (Any) -> Unit,
    private val returnableKeys: () -> Set<Any>,
) {
    private val retained = mutableSetOf<Any>()

    fun onPop(contentKey: Any) {
        if (contentKey in returnableKeys()) retained += contentKey else {
            retained -= contentKey
            removeState(contentKey)
        }
    }

    fun forget(contentKey: Any) {
        if (retained.remove(contentKey)) removeState(contentKey)
    }

    fun purge() {
        val returnable = returnableKeys()
        retained.filterNot { it in returnable }.forEach {
            retained -= it
            removeState(it)
        }
    }
}

/** Navigation 3's default content key for a route (`NavEntry.contentKey`). */
internal fun AppRoute.navContentKey(): Any = "$this:${this::class}"

@Composable
internal fun <T : Any> rememberHistorySavedStateDecorator(history: DesktopNavigationHistory?): HistorySavedStateDecorator<T> {
    val holder = rememberSaveableStateHolder()
    val decorator = remember(holder, history) {
        HistorySavedStateDecorator<T>(
            holder,
            returnableKeys = { history?.returnableContentKeys().orEmpty() },
            isFreshOpen = { contentKey ->
                val fresh = history?.freshlyOpened
                if (fresh != null && fresh.navContentKey() == contentKey) {
                    history.freshlyOpened = null
                    true
                } else false
            },
        )
    }
    if (history != null) {
        LaunchedEffect(decorator) { snapshotFlow { history.returnableRoutes() }.collect { decorator.purge() } }
    }
    return decorator
}
