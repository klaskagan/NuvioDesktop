package com.nuvio.app.core.ui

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
 * A page rebuilt on Back restores its list by index, but conditional items above (Continue
 * watching, the hero slot, a seasonal row) can be missing for the first frames and appear a moment
 * later. The index then points one row too far. This also saves the first visible item's key and
 * re-applies the saved index until that key is on top again, the user scrolls, or [settleMillis]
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
            var appliedForCount = -1
            var applying = false
            withTimeoutOrNull(settleMillis) {
                snapshotFlow { listState.isScrollInProgress to listState.layoutInfo }.first { (scrolling, info) ->
                    val first = info.visibleItemsInfo.firstOrNull()
                    when {
                        scrolling && !applying -> true // the user took over
                        first == null -> false
                        first.key.toString() == savedKey -> true
                        else -> {
                            // Re-apply once per item count: a late item above changes the count.
                            // scrollToItem, not requestScrollToItem: nothing else triggers a remeasure.
                            if (info.totalItemsCount != appliedForCount) {
                                appliedForCount = info.totalItemsCount
                                applying = true
                                // Layout info arrives during measure; scroll on the next frame instead.
                                try {
                                    androidx.compose.runtime.withFrameNanos { }
                                    listState.scrollToItem(index, offset)
                                } finally { applying = false }
                            }
                            false
                        }
                    }
                }
            }
        }
        snapshotFlow {
            val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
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
