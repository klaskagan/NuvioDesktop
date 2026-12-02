package com.nuvio.app.features.catalog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The whole size of a list whose source reports it on its first page (TMDB's total_results, Trakt's
 * item-count header), for rows that show "58 titles" while holding only that page (Collage banner).
 * Lists are not paged through to count them: that held up the banners' artwork (1 Dec 2026). A source
 * without a total (addon catalogs) keeps "40+".
 */
internal object CatalogTotals {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val totals = mutableStateMapOf<CatalogTarget, Int>()
    // Touched on the main thread only (rows call [request] from composition effects).
    private val started = mutableSetOf<CatalogTarget>()

    fun of(target: CatalogTarget): Int? = totals[target]

    fun request(target: CatalogTarget) {
        if (target is CatalogTarget.Library || !started.add(target)) return
        scope.launch {
            val total = try {
                withContext(Dispatchers.Default) { fetchCatalogTargetPage(target, skip = 0).totalCount }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            if (total != null) totals[target] = total else started.remove(target)
        }
    }
}

/** The row's count text: exact when known, else the loaded count with "+" ("40+"). */
internal fun catalogCountLabel(known: Int, sourceTotal: Int?, hasMore: Boolean): String = when {
    !hasMore -> known.toString()
    sourceTotal != null -> maxOf(sourceTotal, known).toString()
    else -> "$known+"
}

/**
 * The row's size label: its loaded count when that is the whole list, the source's own total when
 * it reports one, else "40+". Hidden-unreleased lists keep "40+": the source total counts those too.
 */
@Composable
internal fun rememberCatalogCountLabel(section: HomeCatalogSection, loaded: Int): String {
    val known = maxOf(section.availableItemCount, loaded)
    val hideUnreleased = HomeCatalogSettingsRepository.snapshot().hideUnreleasedContent
    val askSource = section.hasMore && !hideUnreleased
    LaunchedEffect(section.target, askSource) { if (askSource) CatalogTotals.request(section.target) }
    return catalogCountLabel(known, CatalogTotals.of(section.target).takeIf { askSource }, section.hasMore)
}
