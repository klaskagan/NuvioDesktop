package com.nuvio.app.core.ui

import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The item [LazyListState.firstVisibleItemIndex] names. `visibleItemsInfo.first()` is not it while a
 * sticky header is pinned: the header leads that list wherever the page is scrolled.
 */
private fun LazyListState.anchorItem(): LazyListItemInfo? {
    val index = firstVisibleItemIndex
    return layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
}

/** How many rows above can have gone for good (the last Continue watching title) and still be found. */
private const val AnchorLookBehind = 2

/**
 * Scrolls to the row with [key], which can have moved while the page was covered: a new row above
 * (Continue watching after playing something) pushes it down, a removed one pulls it up. Falls back
 * to [index]. Each step measures at once, so only the last one is drawn.
 */
private suspend fun LazyListState.scrollToAnchor(key: String, index: Int, offset: Int) {
    scrollToItem(index, offset)
    if (anchorItem()?.key?.toString() == key) return
    layoutInfo.visibleItemsInfo.firstOrNull { it.key.toString() == key && it.index > firstVisibleItemIndex }?.let {
        return scrollToItem(it.index, offset)
    }
    for (above in index - 1 downTo (index - AnchorLookBehind).coerceAtLeast(0)) {
        scrollToItem(above, offset)
        if (layoutInfo.visibleItemsInfo.firstOrNull { it.index == above }?.key?.toString() == key) return
    }
    scrollToItem(index, offset)
}

/**
 * A page rebuilt on Back restores its list by index, but conditional items above (Continue
 * watching, the hero slot, a seasonal row) can be missing for the first frames and appear a moment
 * later. The index then points one row too far. This also saves the first visible item's key and
 * re-applies the saved index and offset until that key is on top at that offset again, the user scrolls, or [settleMillis]
 * passes.
 */
@Composable
internal fun KeepScrollAnchorOnRebuild(listState: LazyListState, settleMillis: Long = 3_000) {
    var anchorKey by rememberSaveable { mutableStateOf<String?>(null) }
    var anchorIndex by rememberSaveable { mutableIntStateOf(0) }
    var anchorOffset by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(listState) {
        val savedKey = anchorKey
        if (savedKey != null) {
            val index = anchorIndex
            val offset = anchorOffset
            var appliedFor: Pair<Int, Int>? = null // item count, visible content size
            var applying = false
            withTimeoutOrNull(settleMillis) {
                snapshotFlow { listState.isScrollInProgress to listState.layoutInfo }.first { (scrolling, info) ->
                    val first = listState.anchorItem()
                    when {
                        scrolling && !applying -> true // the user took over
                        first == null -> false
                        first.key.toString() == savedKey && listState.firstVisibleItemScrollOffset == offset -> true
                        else -> {
                            // Re-apply once per item count and anchor size: a late item above changes the
                            // count, and an item that fills in later (Details' tab content) is first
                            // too short to hold the saved offset, so the offset was clamped.
                            // scrollToItem, not requestScrollToItem: nothing else triggers a remeasure.
                            val state = info.totalItemsCount to info.visibleItemsInfo.sumOf { it.size }
                            if (state != appliedFor) {
                                appliedFor = state
                                applying = true
                                // Layout info arrives during measure; scroll on the next frame instead.
                                try {
                                    androidx.compose.runtime.withFrameNanos { }
                                    listState.scrollToAnchor(savedKey, index, offset)
                                } finally { applying = false }
                            }
                            false
                        }
                    }
                }
            }
        }
        snapshotFlow {
            val first = listState.anchorItem()
            Triple(first?.key?.toString(), listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }.collect { (key, index, offset) ->
            if (key != null) {
                anchorKey = key
                anchorIndex = index
                anchorOffset = offset
            }
        }
    }
}
