package com.nuvio.app.features.go3

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.LocalDetailTopBarState
import com.nuvio.app.OverlayEscapeHandler
import com.nuvio.app.core.ui.BackdropFocusController
import com.nuvio.app.core.ui.DesktopMergedTopBarHeight
import com.nuvio.app.core.ui.LocalBackdropContentStartInset
import com.nuvio.app.core.ui.LocalBackdropFocusController
import com.nuvio.app.core.ui.LocalNuvioShelfHeaderStyle
import com.nuvio.app.core.ui.NuvioShelfSectionHeader
import com.nuvio.app.core.ui.LocalRedesignMenuSurface
import com.nuvio.app.core.ui.LocalScreenActive
import com.nuvio.app.core.ui.LocalShellBackdropMode
import com.nuvio.app.core.ui.NavLayer
import com.nuvio.app.core.ui.NavSide
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioShelfHeaderStyle
import com.nuvio.app.core.ui.NuvioViewAllPillSize
import com.nuvio.app.core.ui.PinnedBarBackground
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignTabs
import com.nuvio.app.core.ui.RedesignTypography
import com.nuvio.app.core.ui.ShellBackdrop
import com.nuvio.app.core.ui.ShellBackdropMode
import com.nuvio.app.core.ui.desktopPageHorizontalPaddingForWidth
import com.nuvio.app.core.ui.navTransitionLayer
import com.nuvio.app.core.ui.nuvioConsumePointerEvents
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.core.ui.rememberPosterCardStyleUiState
import com.nuvio.app.core.ui.rememberRedesignMenuSurface
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.details.components.DetailPosterRailSection
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.HomeHeroMetaStore
import com.nuvio.app.features.home.HomeReorderableRow
import com.nuvio.app.features.home.HomeRowStyle
import com.nuvio.app.features.home.HomeRowStyleChoice
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.COLLAGE_BACKDROP_CHOICES
import com.nuvio.app.features.home.components.HomeCatalogRowSection
import com.nuvio.app.features.home.components.HomeRowBottomPill
import com.nuvio.app.features.home.components.HomeRowHideState
import com.nuvio.app.features.home.components.HomeRowReorderEffects
import com.nuvio.app.features.home.components.HomeRowReorderState
import com.nuvio.app.features.home.components.PosterGridRow
import com.nuvio.app.features.home.components.PosterGridSkeletonRow
import com.nuvio.app.features.home.components.RowStyleBinding
import com.nuvio.app.features.home.components.rememberRowReorderDim
import com.nuvio.app.features.home.homeRowStyleSupplies
import com.nuvio.app.features.search.GridBarMenus
import com.nuvio.app.features.search.GridFilterMenu
import com.nuvio.app.features.search.GridMenuOption
import com.nuvio.app.features.search.GridWatch
import com.nuvio.app.features.search.SearchPillButton
import com.nuvio.app.features.search.ServiceTabsBar
import com.nuvio.app.features.search.StreamingGridBar
import com.nuvio.app.features.search.StreamingRowLayout
import com.nuvio.app.features.search.StreamingRowLayoutRepository
import com.nuvio.app.features.search.StreamingServiceLogo
import com.nuvio.app.features.search.decadeOf
import com.nuvio.app.features.search.gridDecadeOptions
import com.nuvio.app.features.search.releaseYear
import com.nuvio.app.features.search.rememberTagTabsPinState
import com.nuvio.app.features.search.searchGridColumns
import com.nuvio.app.features.search.tagHero
import com.nuvio.app.features.search.tagRowPlacementSpec
import com.nuvio.app.features.search.tagTabsFillItem
import com.nuvio.app.features.search.TagTabsSettleEffect
import com.nuvio.app.features.search.TAG_TABS_KEY
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watching.application.WatchingState
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.isDesktop
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.go3_all_ages
import nuvio.composeapp.generated.resources.go3_any_language
import nuvio.composeapp.generated.resources.go3_empty
import nuvio.composeapp.generated.resources.go3_filter_age
import nuvio.composeapp.generated.resources.go3_hidden_rows_show
import nuvio.composeapp.generated.resources.go3_language_english
import nuvio.composeapp.generated.resources.go3_language_estonian
import nuvio.composeapp.generated.resources.go3_language_latvian
import nuvio.composeapp.generated.resources.go3_language_lithuanian
import nuvio.composeapp.generated.resources.go3_language_russian
import nuvio.composeapp.generated.resources.go3_sign_in
import nuvio.composeapp.generated.resources.go3_signed_out
import nuvio.composeapp.generated.resources.go3_unavailable
import nuvio.composeapp.generated.resources.page_bar_sort_catalog
import nuvio.composeapp.generated.resources.search_discovery_retry
import nuvio.composeapp.generated.resources.search_row_hide
import nuvio.composeapp.generated.resources.search_rows_hidden_title
import nuvio.composeapp.generated.resources.seasonal_all_genres
import nuvio.composeapp.generated.resources.seasonal_all_years
import nuvio.composeapp.generated.resources.seasonal_any_watch_state
import nuvio.composeapp.generated.resources.seasonal_genre_filter
import nuvio.composeapp.generated.resources.seasonal_sort_filter
import nuvio.composeapp.generated.resources.seasonal_sort_newest
import nuvio.composeapp.generated.resources.seasonal_sort_oldest
import nuvio.composeapp.generated.resources.seasonal_sort_title
import nuvio.composeapp.generated.resources.seasonal_watched_filter
import nuvio.composeapp.generated.resources.seasonal_year_filter
import nuvio.composeapp.generated.resources.settings_dest_audio
import nuvio.composeapp.generated.resources.settings_dest_subtitles
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import sh.calvin.reorderable.rememberReorderableLazyListState

/** What a Go3 grid shows: one row's whole list, Go3's catalogue of films or series, or a competition's or sport's programmes. */
@Immutable
internal data class Go3GridTarget(
    val rowId: Long,
    val title: String,
    val catalogue: Go3CatalogueQuery? = null,
    val categoryId: Long? = null,
)

/** The Go3 page's tab, open grid and loaded tabs, kept while the app runs so Back from a title returns to them. */
internal object Go3PageSession {
    var tab by mutableStateOf(Go3Tab.All)
    var grid by mutableStateOf<Go3GridTarget?>(null)
    val contents = mutableStateMapOf<Go3Tab, Go3TabContent>()
    val heroMeta = HomeHeroMetaStore()
}

/** Go3's own headings for a competition's live, upcoming and replay programmes. */
private val Go3EventGroupTitles = listOf("Live now", "Upcoming", "Catch-up")

internal enum class Go3Sort(val label: StringResource) {
    Go3(Res.string.page_bar_sort_catalog),
    Newest(Res.string.seasonal_sort_newest),
    Oldest(Res.string.seasonal_sort_oldest),
    Title(Res.string.seasonal_sort_title),
}

/** Go3's age groups: All ages, 7+, 13+, 16+, 18+ (Go3 rates by the youngest allowed age). */
internal val Go3AgeGroups = listOf(0, 7, 13, 16, 18)

internal fun go3AgeGroup(age: Int): Int = Go3AgeGroups.last { it <= age }

/** Go3's audio and subtitle languages, by the codes Go3's filter takes (it names English "usa"). */
internal val Go3Languages: List<Pair<String, StringResource>> = listOf(
    "ltu" to Res.string.go3_language_lithuanian,
    "lva" to Res.string.go3_language_latvian,
    "est" to Res.string.go3_language_estonian,
    "rus" to Res.string.go3_language_russian,
    "usa" to Res.string.go3_language_english,
)

/**
 * The Go3 grid's menus (Home design "Go3 · browse grid"): Sort, Genre, Year, Age, Audio, Subtitles
 * and Watch status. Audio and subtitles are Go3's own filtering; the rest narrow the loaded titles.
 */
@Immutable
internal data class Go3GridFilters(
    val sort: Go3Sort = Go3Sort.Go3,
    val genres: Set<String> = emptySet(),
    val decades: Set<Int> = emptySet(),
    val age: Int? = null,
    val audio: Set<String> = emptySet(),
    val subtitles: Set<String> = emptySet(),
    val watch: Set<GridWatch> = emptySet(),
) {
    val narrows: Boolean get() = genres.isNotEmpty() || decades.isNotEmpty() || age != null || audio.isNotEmpty() || subtitles.isNotEmpty() || watch.isNotEmpty()
    val active: Boolean get() = narrows || sort != Go3Sort.Go3

    fun apply(items: List<MetaPreview>, watchOf: (MetaPreview) -> GridWatch): List<MetaPreview> {
        val kept = items.filter { item ->
            (genres.isEmpty() || item.genres.any(genres::contains)) &&
                (decades.isEmpty() || item.releaseYear()?.let { decadeOf(it) in decades } == true) &&
                (age == null || Go3Browse.item(item.id)?.age?.let { go3AgeGroup(it) == age } == true) &&
                (watch.isEmpty() || watchOf(item) in watch)
        }
        return when (sort) {
            Go3Sort.Go3 -> kept
            Go3Sort.Newest -> kept.sortedByDescending { it.releaseYear() ?: -1 }
            Go3Sort.Oldest -> kept.sortedBy { it.releaseYear() ?: 9999 }
            Go3Sort.Title -> kept.sortedBy { it.name.lowercase() }
        }
    }
}

private sealed interface Go3Load {
    data object Loading : Go3Load
    data object SignedOut : Go3Load
    data object Failed : Go3Load
    data class Ready(val items: List<MetaPreview>) : Go3Load
}

/**
 * Go3's page (Home design "Go3 · service page"), opened from My lists' Go3 row. It is the streaming
 * service page with Go3's own content: Go3's logo above the hero, Back in the hero's corner, Go3's
 * menu as tabs (pinning like Details' tabs row), then Go3's rows in Go3's order with Home's editorial
 * header and ⋯. A row's › opens its whole list as a grid under the shared pinned bar ("Go3 · browse grid").
 */
@Composable
fun Go3ServiceScreen(
    isTopRoute: Boolean = true,
    onBack: () -> Unit,
    onPosterClick: (MetaPreview) -> Unit,
    onPosterLongClick: ((MetaPreview) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val session = Go3PageSession
    val tab = session.tab
    val grid = session.grid
    val active = LocalScreenActive.current
    val scope = rememberCoroutineScope()
    val signedIn by Go3Browse.signedIn.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { WatchedRepository.ensureLoaded() }
    val watchedUiState by WatchedRepository.uiState.collectAsStateWithLifecycle()
    val fullyWatchedSeriesKeys by WatchedRepository.fullyWatchedSeriesKeys.collectAsStateWithLifecycle()
    val rowLayout by remember {
        StreamingRowLayoutRepository.ensureLoaded()
        StreamingRowLayoutRepository.layout
    }.collectAsStateWithLifecycle()

    // The tab's rows: kept per tab, so switching back and returning from a title shows them at once.
    var reload by remember { mutableIntStateOf(0) }
    var tabLoad by remember(tab) {
        mutableStateOf<Go3Load>(if (session.contents[tab] != null) Go3Load.Ready(emptyList()) else Go3Load.Loading)
    }
    LaunchedEffect(tab, reload, signedIn, active) {
        if (!active) return@LaunchedEffect
        val refresh = reload > 0
        if (session.contents[tab] != null && !refresh) return@LaunchedEffect
        if (session.contents[tab] == null) tabLoad = Go3Load.Loading
        tabLoad = try {
            val content = Go3Browse.tab(tab, refresh = refresh)
            if (content == null) Go3Load.SignedOut else {
                session.contents[tab] = content
                Go3Load.Ready(emptyList())
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            if (session.contents[tab] != null) Go3Load.Ready(emptyList()) else Go3Load.Failed
        }
    }
    val content = session.contents[tab]

    // A grid's titles, and Go3's own audio and subtitle filtering for the catalogue grids.
    var filters by remember(grid) { mutableStateOf(Go3GridFilters()) }
    var gridLoad by remember(grid) { mutableStateOf<Go3Load>(Go3Load.Loading) }
    val catalogue = grid?.catalogue?.copy(audio = filters.audio, subtitles = filters.subtitles)
    LaunchedEffect(grid, catalogue, reload) {
        val target = grid ?: return@LaunchedEffect
        gridLoad = Go3Load.Loading
        gridLoad = try {
            val items = when {
                target.categoryId != null -> Go3Browse.categoryItems(target.categoryId)
                catalogue != null -> Go3Browse.catalogue(catalogue)
                else -> Go3Browse.rowItems(target.rowId)
            }
            items?.let { Go3Load.Ready(it) } ?: Go3Load.SignedOut
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            Go3Load.Failed
        }
    }
    val progress by remember {
        WatchProgressRepository.ensureLoaded()
        WatchProgressRepository.uiState
    }.collectAsStateWithLifecycle()
    val inProgressIds = remember(progress.entries) { progress.entries.filter { !it.isCompleted }.map { it.parentMetaId }.toSet() }
    val watchOf: (MetaPreview) -> GridWatch = { item ->
        when {
            WatchingState.isPosterWatched(watchedUiState.watchedKeys, item, fullyWatchedSeriesKeys) -> GridWatch.Watched
            item.id in inProgressIds -> GridWatch.InProgress
            else -> GridWatch.Unwatched
        }
    }
    val gridItems = (gridLoad as? Go3Load.Ready)?.items.orEmpty()
    val shownItems = remember(gridItems, filters, watchedUiState.watchedKeys, inProgressIds) { filters.apply(gridItems, watchOf) }

    val listState = rememberLazyListState()
    var lastGrid by remember { mutableStateOf<Go3GridTarget?>(null) }
    if (grid != null && lastGrid != grid) lastGrid = grid
    // Leaving the grid returns to the row it was opened from, not to the top of the page.
    var rowsPosition by remember { mutableStateOf(0 to 0) }
    val closeGrid = {
        session.grid = null
        listState.requestScrollToItem(rowsPosition.first, rowsPosition.second)
    }
    val goBack = { if (session.grid != null) closeGrid() else onBack() }
    PlatformBackHandler(enabled = grid != null, onBack = goBack)
    OverlayEscapeHandler(enabled = grid != null && isTopRoute) { closeGrid() }
    val rowControls = rememberGo3RowControls(listState, rowLayout, resetKey = tab to (grid != null))

    val backdropMode = LocalShellBackdropMode.current
    val backdrop = remember(backdropMode == ShellBackdropMode.Solid) {
        if (backdropMode != ShellBackdropMode.Solid) BackdropFocusController() else null
    }
    val backdropArt = content?.hero?.firstOrNull()?.let { it.banner ?: it.poster }
    LaunchedEffect(backdrop, backdropArt) { backdrop?.base = backdropArt }

    val headerScrolled by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }
    val tabsPin = rememberTagTabsPinState(listState, "go3")
    TagTabsSettleEffect(tabsPin, tab)
    val hazeState = rememberHazeState()
    val topBarState = LocalDetailTopBarState.current
    LaunchedEffect(topBarState, backdrop) {
        if (topBarState == null) return@LaunchedEffect
        snapshotFlow { (headerScrolled || tabsPin.holding) to backdrop?.tint }.collect { (scrolled, tint) ->
            topBarState.scrolled = scrolled
            topBarState.tint = tint
        }
    }

    Box(
        modifier.fillMaxSize()
            .then(if (backdrop == null) Modifier.background(MaterialTheme.colorScheme.background) else Modifier)
            .testTag("go3_service_page"),
    ) {
        if (backdrop != null) {
            Box(Modifier.fillMaxSize().navTransitionLayer(NavLayer.Background, NavSide.Above)) {
                ShellBackdrop(backdrop, showArtwork = backdropMode == ShellBackdropMode.Ambient)
            }
        }
        BoxWithConstraints(
            Modifier.fillMaxSize().navTransitionLayer(NavLayer.Content, NavSide.Above)
                .padding(start = LocalBackdropContentStartInset.current),
        ) {
            val gutter = desktopPageHorizontalPaddingForWidth((maxWidth + LocalBackdropContentStartInset.current).value)
            val posterCardStyle = rememberPosterCardStyleUiState()
            // A competition's or sport's programmes are wide cards, as on Sport's rows.
            val eventGrid = grid?.categoryId != null
            val columns = remember(maxWidth, posterCardStyle.widthDp, eventGrid) {
                searchGridColumns(maxWidth - gutter * 2, posterCardStyle.widthDp, landscape = eventGrid)
            }
            val topBarLayout = topBarState != null
            val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val headerTop = if (topBarLayout) statusBar + DesktopMergedTopBarHeight else statusBar + 8.dp
            val surfaceTop = if (topBarLayout) headerTop else 0.dp
            val onTabChange: (Go3Tab) -> Unit = { next ->
                if (next != tab) tabsPin.beforeTabChange()
                session.tab = next
            }
            CompositionLocalProvider(
                LocalBackdropFocusController provides backdrop,
                LocalRedesignMenuSurface provides rememberRedesignMenuSurface(backdrop),
                LocalNuvioShelfHeaderStyle provides NuvioShelfHeaderStyle.Editorial,
            ) {
            RedesignTypography(enabled = true) {
                NuvioScreen(
                    horizontalPadding = 0.dp,
                    topPadding = 0.dp,
                    listState = listState,
                    modifier = Modifier.fillMaxSize().padding(top = headerTop),
                    drawBackground = backdrop == null,
                ) {
                    val itemModifier: LazyItemScope.() -> Modifier = {
                        Modifier.animateItem(fadeInSpec = tween(220), placementSpec = tagRowPlacementSpec(), fadeOutSpec = tween(160)).hazeSource(hazeState)
                    }
                    if (grid == null) {
                        // Go3's logo alone, top-left above the hero.
                        item(key = "go3-logo") {
                            Box(itemModifier().fillMaxWidth().height(Go3LogoBand).padding(horizontal = gutter), contentAlignment = Alignment.CenterStart) {
                                StreamingServiceLogo(Go3Browse.LOGO_URL, "Go3", height = 28.dp, maxWidth = 220.dp, textSize = 26.sp)
                            }
                        }
                        tagHero(
                            heroItems = content?.hero.orEmpty(),
                            loading = tabLoad == Go3Load.Loading,
                            heroMeta = session.heroMeta,
                            gutter = gutter,
                            itemModifier = itemModifier,
                            heroTopPadding = 0.dp,
                            onPosterClick = onPosterClick,
                            onHeroBack = goBack,
                        )
                        stickyHeader(key = TAG_TABS_KEY, contentType = "tag-tabs") {
                            ServiceTabsBar(
                                pinned = tabsPin.pinned,
                                logoUrl = Go3Browse.LOGO_URL,
                                serviceName = "Go3",
                                onBack = goBack,
                                horizontalPadding = gutter,
                                hazeState = hazeState,
                                tint = backdrop?.tint,
                                plainBackground = MaterialTheme.colorScheme.background.takeIf { backdrop == null },
                                tabs = { tabsModifier ->
                                    RedesignTabs(
                                        items = Go3Tab.entries,
                                        selected = tab,
                                        label = { it.label },
                                        onSelect = onTabChange,
                                        modifier = tabsModifier.testTag("go3_tabs"),
                                    )
                                },
                                trailing = { Go3HiddenRowsMenu(rowLayout, content?.rows.orEmpty()) },
                            )
                        }
                        item(key = "go3-tabs-gap") { Spacer(Modifier.height(12.dp)) }
                        go3Rows(
                            rows = content?.rows.orEmpty(),
                            layout = rowLayout,
                            controls = rowControls,
                            gutter = gutter,
                            itemModifier = itemModifier,
                            watchedKeys = watchedUiState.watchedKeys,
                            fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                            onPosterClick = { item ->
                                // A competition or sport badge opens its programmes in the page's grid.
                                val category = Go3Browse.categoryId(item)
                                if (category == null) onPosterClick(item) else {
                                    rowsPosition = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                                    session.grid = Go3GridTarget(Go3Browse.COMPETITIONS_ROW_ID, item.name, categoryId = category)
                                    listState.requestScrollToItem(0)
                                }
                            },
                            onPosterLongClick = onPosterLongClick?.let { open -> { item -> if (Go3Browse.categoryId(item) == null) open(item) } },
                            onOpenRow = { row ->
                                rowsPosition = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                                session.grid = Go3GridTarget(row.id, row.title, row.catalogue)
                                listState.requestScrollToItem(0)
                            },
                        )
                        go3Status(
                            load = tabLoad,
                            empty = content != null && content.rows.isEmpty(),
                            gutter = gutter,
                            itemModifier = itemModifier,
                            onRetry = { reload++ },
                        )
                        tagTabsFillItem(listState) { tabsPin.holding }
                    } else {
                        item(key = "go3-grid-space") { Spacer(Modifier.height(Go3HeaderHeight + 16.dp)) }
                        if (gridLoad == Go3Load.Loading) {
                            items(2, key = { "go3-grid-skeleton:$it" }) {
                                PosterGridSkeletonRow(columns = columns, modifier = itemModifier().padding(horizontal = gutter), aspectRatio = if (eventGrid) com.nuvio.app.core.ui.PosterLandscapeAspectRatio else 0.68f)
                            }
                        }
                        // A competition's or sport's page is grouped as on Go3's site: Live now, Upcoming, Catch-up.
                        val groups = if (eventGrid) {
                            Go3Browse.CATEGORY_GROUPS.zip(Go3EventGroupTitles).map { (state, title) ->
                                title to shownItems.filter { it.status == state }
                            }.filter { it.second.isNotEmpty() }
                        } else listOf(null to shownItems)
                        groups.forEach { (title, groupItems) ->
                            if (title != null) item(key = "go3-grid-group:$title") {
                                NuvioShelfSectionHeader(
                                    title = title,
                                    showViewAll = false,
                                    modifier = itemModifier().padding(horizontal = gutter).padding(top = 8.dp, bottom = 12.dp),
                                )
                            }
                            val rows = (groupItems.size + columns - 1) / columns
                            items(count = rows, key = { "go3-grid-row:${title.orEmpty()}:$it" }) { rowIndex ->
                                val first = rowIndex * columns
                                PosterGridRow(
                                    items = groupItems.subList(first, minOf(first + columns, groupItems.size)),
                                    columns = columns,
                                    modifier = itemModifier().padding(horizontal = gutter).padding(bottom = 18.dp),
                                    watchedKeys = watchedUiState.watchedKeys,
                                    fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                                    onPosterClick = onPosterClick,
                                    onPosterLongClick = onPosterLongClick,
                                )
                            }
                        }
                        go3Status(load = gridLoad, empty = false, gutter = gutter, itemModifier = itemModifier, onRetry = { reload++ }, skeleton = false)
                    }
                }
                // The grid's bar, shown at once (there is no hero over a grid), as on a service row's grid.
                AnimatedVisibility(grid != null, enter = fadeIn(tween(200)), exit = fadeOut(tween(140))) {
                    Box(
                        Modifier.padding(top = surfaceTop).fillMaxWidth()
                            .height(headerTop - surfaceTop + Go3HeaderHeight)
                            .nuvioConsumePointerEvents(),
                    ) {
                        PinnedBarBackground(
                            scrolled = true,
                            hazeState = hazeState,
                            tint = backdrop?.tint,
                            plainBackground = MaterialTheme.colorScheme.background.takeIf { backdrop == null },
                        )
                        val shownGrid = grid ?: lastGrid
                        if (shownGrid != null) {
                            StreamingGridBar(
                                rowName = shownGrid.title,
                                shown = shownItems.size,
                                loaded = gridItems.size,
                                filters = null,
                                loadedItems = gridItems,
                                onFiltersChange = {},
                                onBack = goBack,
                                logo = { StreamingServiceLogo(Go3Browse.LOGO_URL, "Go3", height = 20.dp, maxWidth = 130.dp, textSize = 18.sp) },
                                // A competition's programmes keep Go3's live, upcoming, replay order: no film filters.
                                menus = if (shownGrid.categoryId != null) null else GridBarMenus(
                                    narrows = filters.narrows,
                                    active = filters.active,
                                    onClear = { filters = Go3GridFilters() },
                                ) {
                                    Go3GridMenus(filters, gridItems, catalogue = shownGrid.catalogue != null) { filters = it }
                                },
                                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().height(Go3HeaderHeight).padding(horizontal = gutter),
                            )
                        }
                    }
                }
                HomeRowBottomPill(
                    reorder = rowControls.reorder,
                    hide = rowControls.hide,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp),
                )
            }
            }
        }
        // Signed out from Settings while the page is open: the page shows the sign-in state.
        LaunchedEffect(signedIn) { if (!signedIn) session.contents.clear() }
    }
}

/** Row ⋯ on Go3's rows: Reorder row, Row style and Hide, saved in the shared tag-page layout. */
@androidx.compose.runtime.Stable
private class Go3RowControls(val reorder: HomeRowReorderState, val hide: HomeRowHideState) {
    var dragState: sh.calvin.reorderable.ReorderableLazyListState? = null
    val lazyKeyById = HashMap<String, Any>()
    val idByLazyKey = HashMap<Any, String>()
}

@Composable
private fun rememberGo3RowControls(
    listState: androidx.compose.foundation.lazy.LazyListState,
    layout: StreamingRowLayout,
    resetKey: Any?,
): Go3RowControls {
    val controls = remember {
        Go3RowControls(
            reorder = HomeRowReorderState { keys -> StreamingRowLayoutRepository.applyGo3Order(keys) },
            hide = HomeRowHideState { key, hidden -> StreamingRowLayoutRepository.setGo3Hidden(key, hidden) },
        )
    }
    LaunchedEffect(layout) { controls.reorder.settled() }
    LaunchedEffect(resetKey) { controls.reorder.finish(save = true) }
    DisposableEffect(controls) { onDispose { controls.reorder.finish(save = true) } }
    controls.dragState = rememberReorderableLazyListState(listState) { _, to ->
        controls.idByLazyKey[to.key]?.let(controls.reorder::moveOnto)
    }
    HomeRowReorderEffects(controls.reorder, listState, { controls.lazyKeyById[it] })
    return controls
}

private fun LazyListScope.go3Rows(
    rows: List<Go3Row>,
    layout: StreamingRowLayout,
    controls: Go3RowControls,
    gutter: Dp,
    itemModifier: LazyItemScope.() -> Modifier,
    watchedKeys: Set<String>,
    fullyWatchedSeriesKeys: Set<String>,
    onPosterClick: (MetaPreview) -> Unit,
    onPosterLongClick: ((MetaPreview) -> Unit)?,
    onOpenRow: (Go3Row) -> Unit,
) {
    val keyOf: (Go3Row) -> String = { StreamingRowLayout.go3Key(it.id) }
    val visible = rows.filterNot { keyOf(it) in layout.go3Hidden }
    // While a row is moved the page draws the moved order; it is saved once, on Done.
    val arranged = controls.reorder.arrange(layout.arrangeGo3(visible, keyOf), keyOf)
    val movableKeys = arranged.map(keyOf)
    controls.lazyKeyById.clear()
    controls.idByLazyKey.clear()
    arranged.forEach { row ->
        val lazyKey = "go3-row:${row.id}"
        controls.lazyKeyById[keyOf(row)] = lazyKey
        controls.idByLazyKey[lazyKey] = keyOf(row)
    }
    arranged.forEach { row ->
        item(key = "go3-row:${row.id}") {
            val key = keyOf(row)
            val style = layout.styleOf(key)
            val section = remember(row) { row.section() }
            val viewAll = { onOpenRow(row) }.takeIf { row.hasMore || row.catalogue != null }
            val body: @Composable (Modifier) -> Unit = { rowModifier ->
                if (row.badges) {
                    // Competitions and sports are always service-style cards: Row style doesn't apply.
                    Go3BadgeRow(
                        title = row.title,
                        items = row.items,
                        sectionPadding = gutter,
                        onClick = onPosterClick,
                        sports = row.id != Go3Browse.COMPETITIONS_ROW_ID,
                        modifier = rowModifier,
                    )
                } else if (style == HomeRowStyle.Automatic) {
                    DetailPosterRailSection(
                        title = row.title,
                        items = row.items,
                        watchedKeys = watchedKeys,
                        fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                        headerHorizontalPadding = gutter,
                        onPosterClick = onPosterClick,
                        onPosterLongClick = onPosterLongClick,
                        onViewAllClick = viewAll,
                        viewAllPillSize = NuvioViewAllPillSize.Compact,
                        eyebrow = "Go3",
                        modifier = rowModifier,
                    )
                } else {
                    HomeCatalogRowSection(
                        section = section,
                        entries = row.items,
                        modifier = rowModifier,
                        watchedKeys = watchedKeys,
                        fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                        sectionPadding = gutter,
                        onViewAllClick = viewAll,
                        onPosterClick = onPosterClick,
                        onPosterLongClick = onPosterLongClick,
                        rowStyle = style,
                        eyebrow = "Go3",
                    )
                }
            }
            val dragState = controls.dragState
            if (dragState != null && isDesktop) {
                val supplies = remember(row.items) { homeRowStyleSupplies(row.items, CurrentDateProvider.todayIsoDate()) }
                HomeReorderableRow(
                    dragState = dragState,
                    lazyKey = "go3-row:${row.id}",
                    settingsKey = key,
                    title = row.title,
                    reorder = controls.reorder,
                    hide = controls.hide,
                    movableKeys = movableKeys,
                    rowStyle = style.takeUnless { row.badges },
                    sidePadding = gutter,
                    animation = itemModifier(),
                    dimModifier = rememberRowReorderDim(controls.reorder),
                    styleBinding = if (row.badges) null else RowStyleBinding(
                        current = style,
                        onStyle = { StreamingRowLayoutRepository.setStyle(key, it) },
                        supplies = supplies,
                        excluded = setOf(HomeRowStyleChoice.EditorialBand),
                        backdropKey = section.key,
                        backdropChoices = remember(row.items) { row.items.take(COLLAGE_BACKDROP_CHOICES) },
                    ),
                    hideLabel = stringResource(Res.string.search_row_hide),
                ) { body(Modifier.padding(top = 14.dp)) }
            } else {
                body(itemModifier().padding(top = 14.dp))
            }
        }
    }
}

private fun Go3Row.section() = HomeCatalogSection(
    key = StreamingRowLayout.go3Key(id),
    title = title,
    subtitle = "Go3",
    addonName = "",
    target = CatalogTarget.Go3(id, contentType = items.firstOrNull()?.type ?: "movie"),
    items = items,
    availableItemCount = items.size,
    hasMore = false,
)

private fun LazyListScope.go3Status(
    load: Go3Load,
    empty: Boolean,
    gutter: Dp,
    itemModifier: LazyItemScope.() -> Modifier,
    onRetry: () -> Unit,
    /** Off on a grid, which draws its own skeleton in its own card shape. */
    skeleton: Boolean = true,
) {
    if (load == Go3Load.Loading && !empty) {
        if (!skeleton) return
        items(3, key = { "go3-skeleton-row:$it" }) {
            com.nuvio.app.features.home.components.HomeSkeletonRow(modifier = itemModifier().padding(top = 12.dp), horizontalPadding = gutter)
        }
        return
    }
    val message = when {
        load == Go3Load.SignedOut -> Res.string.go3_signed_out
        load == Go3Load.Failed -> Res.string.go3_unavailable
        empty -> Res.string.go3_empty
        else -> return
    }
    item(key = "go3-status") {
        Column(
            itemModifier().fillMaxWidth().padding(horizontal = gutter).padding(top = 48.dp).testTag("go3_status"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(message), style = redesignText(15.sp, color = RedesignColors.textSecondary), textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            when (load) {
                Go3Load.SignedOut -> SearchPillButton(stringResource(Res.string.go3_sign_in), primary = true, onClick = { Go3Catalog.action("signin") })
                Go3Load.Failed -> SearchPillButton(stringResource(Res.string.search_discovery_retry), primary = true, onClick = onRetry)
                else -> Unit
            }
        }
    }
}

/** Rows hidden with ⋯ → Hide, listed in the tabs row so each can be shown again. */
@Composable
private fun Go3HiddenRowsMenu(layout: StreamingRowLayout, rows: List<Go3Row>) {
    val hidden = rows.filter { StreamingRowLayout.go3Key(it.id) in layout.go3Hidden }
    if (hidden.isEmpty()) return
    GridFilterMenu(
        name = stringResource(Res.string.search_rows_hidden_title),
        badge = hidden.size,
        active = false,
        options = hidden.map { row ->
            GridMenuOption(stringResource(Res.string.go3_hidden_rows_show, row.title), selected = false) {
                StreamingRowLayoutRepository.setGo3Hidden(StreamingRowLayout.go3Key(row.id), false)
            }
        },
        tag = "go3_hidden_rows",
    )
}

@Composable
private fun Go3GridMenus(filters: Go3GridFilters, items: List<MetaPreview>, catalogue: Boolean, onChange: (Go3GridFilters) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        GridFilterMenu(
            name = stringResource(Res.string.seasonal_sort_filter),
            badge = if (filters.sort != Go3Sort.Go3) 1 else null,
            active = filters.sort != Go3Sort.Go3,
            options = Go3Sort.entries.map { sort -> GridMenuOption(stringResource(sort.label), filters.sort == sort) { onChange(filters.copy(sort = sort)) } },
            tag = "grid_menu_sort",
        )
        // Go3's own genre names, A–Z, from the titles loaded.
        val genres = remember(items) { items.flatMap { it.genres }.distinct().sortedBy { it.lowercase() } }
        GridFilterMenu(
            name = stringResource(Res.string.seasonal_genre_filter),
            badge = filters.genres.size,
            active = filters.genres.isNotEmpty(),
            options = listOf(GridMenuOption(stringResource(Res.string.seasonal_all_genres), filters.genres.isEmpty()) { onChange(filters.copy(genres = emptySet())) }) +
                genres.map { genre -> GridMenuOption(genre, genre in filters.genres) { onChange(filters.copy(genres = filters.genres.toggle(genre))) } },
            tag = "grid_menu_genre",
            keepOpen = true,
        )
        val decades = remember(items) { gridDecadeOptions(items) }
        GridFilterMenu(
            name = stringResource(Res.string.seasonal_year_filter),
            badge = filters.decades.size,
            active = filters.decades.isNotEmpty(),
            options = listOf(GridMenuOption(stringResource(Res.string.seasonal_all_years), filters.decades.isEmpty()) { onChange(filters.copy(decades = emptySet())) }) +
                decades.map { decade -> GridMenuOption("${decade}s", decade in filters.decades) { onChange(filters.copy(decades = filters.decades.toggle(decade))) } },
            tag = "grid_menu_year",
            keepOpen = true,
        )
        val allAges = stringResource(Res.string.go3_all_ages)
        GridFilterMenu(
            name = stringResource(Res.string.go3_filter_age),
            badge = if (filters.age != null) 1 else null,
            active = filters.age != null,
            options = listOf(GridMenuOption(stringResource(Res.string.go3_any_language), filters.age == null) { onChange(filters.copy(age = null)) }) +
                Go3AgeGroups.map { group -> GridMenuOption(if (group == 0) allAges else "$group+", filters.age == group) { onChange(filters.copy(age = group)) } },
            tag = "grid_menu_age",
        )
        // Audio and Subtitles are Go3's own filtering, so they are on the catalogue grids (All movies, All series).
        if (catalogue) {
            Go3LanguageMenu(Res.string.settings_dest_audio, filters.audio, "grid_menu_audio") { onChange(filters.copy(audio = it)) }
            Go3LanguageMenu(Res.string.settings_dest_subtitles, filters.subtitles, "grid_menu_subtitles") { onChange(filters.copy(subtitles = it)) }
        }
        GridFilterMenu(
            name = stringResource(Res.string.seasonal_watched_filter),
            badge = filters.watch.size,
            active = filters.watch.isNotEmpty(),
            options = listOf(GridMenuOption(stringResource(Res.string.seasonal_any_watch_state), filters.watch.isEmpty()) { onChange(filters.copy(watch = emptySet())) }) +
                GridWatch.entries.map { state -> GridMenuOption(stringResource(state.label), state in filters.watch) { onChange(filters.copy(watch = filters.watch.toggle(state))) } },
            tag = "grid_menu_watch",
            keepOpen = true,
        )
    }
}

@Composable
private fun Go3LanguageMenu(name: StringResource, chosen: Set<String>, tag: String, onChange: (Set<String>) -> Unit) {
    GridFilterMenu(
        name = stringResource(name),
        badge = chosen.size,
        active = chosen.isNotEmpty(),
        options = listOf(GridMenuOption(stringResource(Res.string.go3_any_language), chosen.isEmpty()) { onChange(emptySet()) }) +
            Go3Languages.map { (code, label) -> GridMenuOption(stringResource(label), code in chosen) { onChange(chosen.toggle(code)) } },
        tag = tag,
        keepOpen = true,
    )
}

private fun <T> Set<T>.toggle(value: T): Set<T> = if (value in this) this - value else this + value

private val Go3HeaderHeight = 64.dp
private val Go3LogoBand = 64.dp
