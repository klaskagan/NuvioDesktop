package com.nuvio.app.features.collection

import com.nuvio.app.features.home.MetaPreview
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * NUVIO-BUG-174: a folder or service page loads its source tabs in parallel. Each finished tab used to
 * update its tab, then rebuild the All tab from a separate read of the state and write the whole state
 * back: that write could undo another tab's update that landed in between, and the lost tab kept
 * spinning with no titles. Here four tabs finish at the same moment, many times over, and every tab
 * must end loaded with the All tab holding all their titles.
 */
class FolderTabsParallelLoadTest {
    private val repo = FolderDetailRepository
    private val cls = FolderDetailRepository::class.java

    @Suppress("UNCHECKED_CAST")
    private val state: MutableStateFlow<FolderDetailUiState>
        get() = cls.getDeclaredField("_uiState").apply { isAccessible = true }.get(repo) as MutableStateFlow<FolderDetailUiState>

    // What loadTabPage runs when a tab's page arrives: updateTab, and before the fix a separate rebuildAllTab.
    private val updateTab = cls.getDeclaredMethod("updateTab", Int::class.javaPrimitiveType, Function1::class.java)
        .apply { isAccessible = true }
    private val rebuildAllTab = cls.declaredMethods.firstOrNull { it.name == "rebuildAllTab" && it.parameterCount == 0 }
        ?.apply { isAccessible = true }

    private fun items(tab: Int) = List(100) { MetaPreview(id = "tt$tab-$it", type = "movie", name = "Title $tab-$it") }

    @Test
    fun tabsFinishingTogetherAllEndLoaded() {
        val sourceTabs = 4
        val trials = 500
        val pool = Executors.newFixedThreadPool(sourceTabs)
        val payloads = (1..sourceTabs).associateWith { items(it) }
        var stuckTrials = 0
        var incompleteAllTabs = 0
        try {
            repeat(trials) {
                state.value = FolderDetailUiState(
                    tabs = listOf(FolderTab(label = "All", isAllTab = true)) +
                        (1..sourceTabs).map { FolderTab(label = "Source $it") },
                    showAllTab = true,
                    isLoading = true,
                )
                val barrier = CyclicBarrier(sourceTabs)
                val futures = (1..sourceTabs).map { index ->
                    pool.submit {
                        barrier.await()
                        val done: (FolderTab) -> FolderTab = { it.copy(items = payloads.getValue(index), isLoading = false) }
                        updateTab.invoke(repo, index, done)
                        rebuildAllTab?.invoke(repo)
                    }
                }
                futures.forEach { it.get(30, TimeUnit.SECONDS) }
                val finished = state.value
                if (finished.tabs.any { !it.isAllTab && (it.isLoading || it.items.isEmpty()) } || finished.isLoading) stuckTrials++
                val all = finished.tabs.first { it.isAllTab }
                if (all.isLoading || all.items.size != sourceTabs * 100) incompleteAllTabs++
            }
        } finally {
            pool.shutdownNow()
            repo.clear()
        }
        assertEquals(0, stuckTrials, "folder opens that left a tab loading with no titles, of $trials")
        assertEquals(0, incompleteAllTabs, "folder opens whose All tab missed a source or kept loading, of $trials")
    }
}
