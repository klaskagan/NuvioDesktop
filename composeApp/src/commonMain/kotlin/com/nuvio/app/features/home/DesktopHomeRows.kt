package com.nuvio.app.features.home

import com.nuvio.app.features.catalog.CatalogPage
import com.nuvio.app.features.catalog.mergeCatalogItems

/**
 * A desktop Home row holds up to [DESKTOP_HOME_ROW_ITEM_LIMIT] titles, which can take several catalog
 * pages, each asked for after the one before. The row is shown with its first page, and the other
 * pages are added once every row has its first one.
 */
internal const val DESKTOP_HOME_ROW_ITEM_LIMIT = 64
internal const val DESKTOP_HOME_ROW_MAX_PAGES = 4

/** Where a row shown with its first page goes on. */
internal data class DesktopRowContinuation(
    val nextSkip: Int,
    val forceRefresh: Boolean,
)

internal fun desktopRowContinuation(
    supportsPagination: Boolean,
    firstPage: CatalogPage,
    forceRefresh: Boolean,
): DesktopRowContinuation? {
    val nextSkip = firstPage.nextSkip
    if (!supportsPagination || nextSkip == null || firstPage.items.size >= DESKTOP_HOME_ROW_ITEM_LIMIT) return null
    return DesktopRowContinuation(nextSkip, forceRefresh)
}

/** This row with its later pages added after the titles already shown, which keep their places. */
internal fun HomeCatalogSection.extendedWith(laterPages: CatalogPage): HomeCatalogSection = copy(
    items = mergeCatalogItems(items, laterPages.items).take(DESKTOP_HOME_ROW_ITEM_LIMIT),
    availableItemCount = availableItemCount + laterPages.rawItemCount,
    hasMore = laterPages.nextSkip != null,
)
