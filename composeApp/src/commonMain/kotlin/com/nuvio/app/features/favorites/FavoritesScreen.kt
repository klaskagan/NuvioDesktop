package com.nuvio.app.features.favorites

import com.nuvio.app.core.ui.RedesignLoadProblem
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.HomeRowStyleChoice
import com.nuvio.app.features.home.homeRowStyleSupplies
import com.nuvio.app.features.home.components.HomeRowHideState
import com.nuvio.app.features.home.components.HomeRowReorderState
import com.nuvio.app.features.home.components.LocalHomeRowHeader
import com.nuvio.app.features.home.components.RowStyleBinding
import com.nuvio.app.features.home.components.homeRowHeader
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.nuvioDesktopDragScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.Crossfade
import com.nuvio.app.core.ui.skeleton
import com.nuvio.app.features.home.components.HomeSkeletonRow
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.nuvio.app.OverlayEscapeHandler
import com.nuvio.app.core.ui.LocalBackdropFocusController
import com.nuvio.app.core.ui.LocalNuvioShelfHeaderStyle
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.NuvioDesktopVerticalScrollbar
import com.nuvio.app.core.ui.NuvioShelfHeaderStyle
import com.nuvio.app.core.ui.NuvioShelfSectionHeader
import com.nuvio.app.core.ui.ProvideRedesignMenuSurface
import com.nuvio.app.core.ui.RedesignAction
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignContextMenu
import com.nuvio.app.core.ui.RedesignIconButton
import com.nuvio.app.core.ui.RedesignMenuButton
import com.nuvio.app.core.ui.RedesignMenuOption
import com.nuvio.app.core.ui.RedesignPillButton
import com.nuvio.app.core.ui.RedesignPillGroup
import com.nuvio.app.core.ui.RedesignTightTracking
import com.nuvio.app.core.ui.RedesignTypography
import com.nuvio.app.core.ui.ScreenActivityEffect
import com.nuvio.app.core.ui.desktopPageHorizontalPaddingForWidth
import com.nuvio.app.core.ui.nuvioSafeBottomPadding
import com.nuvio.app.core.ui.redesignContextMenuTrigger
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.collection.FolderGridGap
import com.nuvio.app.features.collection.FolderPosterMinCell
import com.nuvio.app.features.collection.PageStateCard
import com.nuvio.app.features.collection.folderHeroHeight
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.HomeHeroMetaLoadEffect
import com.nuvio.app.features.home.HomeRowStyle
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.BottomPill
import com.nuvio.app.features.home.components.HomeCatalogRowSection
import com.nuvio.app.features.home.components.HomeHeroSection
import com.nuvio.app.features.home.components.HomePageFilterRow
import com.nuvio.app.features.home.components.HomePageFilterRowHeight
import com.nuvio.app.features.home.components.HomePosterCard
import com.nuvio.app.features.home.components.Keycap
import com.nuvio.app.features.home.components.LocalHomeHeroHeightCap
import com.nuvio.app.features.home.components.PillDivider
import com.nuvio.app.features.home.components.PillText
import com.nuvio.app.features.home.components.bleedHorizontally
import com.nuvio.app.features.home.components.rememberFilterRowPinned
import com.nuvio.app.features.home.rememberHomeHeroState
import com.nuvio.app.features.home.stableKey
import com.nuvio.app.features.tracking.TrackingMediaKind
import com.nuvio.app.features.trakt.TraktFavoritesProvider
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watching.application.WatchingState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.time.TimeSource
import nuvio.composeapp.generated.resources.action_clear
import nuvio.composeapp.generated.resources.page_bar_count_of
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

private const val FilterRowKey = "favorites_filter_row"
private val Heart = Color(0xFFFF6B81)

/**
 * One key and content type for a favorite's grid cell, while browsing and while reordering, so
 * Enter / Done keeps the same items (and the scroll position) instead of swapping the whole grid.
 */
private const val PosterCellType = "favorite_poster"
private fun FavoriteTitle.cellKey(): String = "${entry.kind}:${preview.stableKey()}"


private enum class WatchFilter { Any, Unwatched, Watched }

/** A removed favorite waiting out its 5 s Undo. */
/** The last removal, for the Undo toast: a title or a person. */
private class Removed(val title: FavoriteTitle?, val person: FavoritePersonCard?, val id: Long) {
    val name: String get() = title?.entry?.title ?: person?.name.orEmpty()
}

/**
 * The Favorites page (Home design, Favorites section): the name with a heart above Home's hero tile
 * cycling your top 10, a filter row that pins like Details' tabs row (All · Films · Shows · People,
 * Sort, Genre, Watch status, the count, ↑↓ Reorder and Grid / Rows), then rows or a grid.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun FavoritesScreen(
    topChromePadding: Dp?,
    onPosterClick: (MetaPreview) -> Unit,
    onPersonClick: (tmdbId: Int, name: String, photo: String?) -> Unit,
    onConnectTracking: () -> Unit,
    onBrowseHome: () -> Unit,
) {
    LaunchedEffect(Unit) { FavoritesRepository.ensureLoaded() }
    val state by FavoritesRepository.uiState.collectAsState()
    val watched by WatchedRepository.uiState.collectAsState()
    val fullyWatched by WatchedRepository.fullyWatchedSeriesKeys.collectAsState()
    val isWatched: (MetaPreview) -> Boolean = { WatchingState.isPosterWatched(watched.watchedKeys, it, fullyWatched) }
    val scope = rememberCoroutineScope()

    var filter by rememberSaveable { mutableStateOf(FavoritesFilter.All) }
    var sortChoice by rememberSaveable { mutableStateOf<FavoritesSort?>(null) }
    // A sort the current source can't do (Your rank, after switching to WeTrakr) falls back to the default.
    val defaultSort = if (state.canRank) FavoritesSort.Rank else FavoritesSort.Added
    val sort = sortChoice?.takeIf { it != FavoritesSort.Rank || state.canRank } ?: defaultSort
    var genre by rememberSaveable { mutableStateOf<String?>(null) }
    var watchFilter by rememberSaveable { mutableStateOf(WatchFilter.Any) }
    var rows by rememberSaveable { mutableStateOf(true) }
    var reordering by remember { mutableStateOf(false) }
    var removed by remember { mutableStateOf<Removed?>(null) }
    var failed by remember { mutableStateOf(false) }
    var noteFor by remember { mutableStateOf<FavoriteTitle?>(null) }
    var removeCount by remember { mutableStateOf(0L) }

    val sourceName = state.titlesSource?.displayName ?: ""
    val top = remember(state.titles) { topFavorites(state.titles) }
    val heroItems = remember(top) {
        top.map { it.preview.copy(description = it.entry.note?.let { n -> "“$n”" } ?: it.preview.description) }
            .filter { !it.banner.isNullOrBlank() }.ifEmpty { top.map { it.preview } }
    }
    val sorted = remember(state.titles, filter, sort) { sortedFavorites(state.titles, filter, sort) }
    val genres = remember(sorted) { sorted.flatMap { it.entry.genres }.distinct().sorted() }
    val shown = remember(sorted, genre, watchFilter, watched, fullyWatched) {
        sorted.filter { t ->
            (genre == null || genre in t.entry.genres) && when (watchFilter) {
                WatchFilter.Any -> true
                WatchFilter.Unwatched -> !isWatched(t.preview)
                WatchFilter.Watched -> isWatched(t.preview)
            }
        }
    }
    val genreCounts = remember(sorted) { sorted.flatMap { it.entry.genres.distinct() }.groupingBy { it }.eachCount() }
    val watchedCount = remember(sorted, watched, fullyWatched) { sorted.count { isWatched(it.preview) } }
    val rowsMode = rows && filter == FavoritesFilter.All && !reordering

    // The page's ambient light is the hero's first artwork, as on Home; only the active tab steers it.
    val backdrop = LocalBackdropFocusController.current
    ScreenActivityEffect(backdrop, heroItems.firstOrNull()?.banner) { active ->
        if (active) heroItems.firstOrNull()?.let { backdrop?.base = it.banner ?: it.poster }
    }

    val remove: (FavoriteTitle) -> Unit = { title ->
        scope.launch {
            if (FavoritesRepository.remove(title)) removed = Removed(title, null, ++removeCount) else failed = true
        }
    }
    val removePerson: (FavoritePersonCard) -> Unit = { card ->
        scope.launch {
            if (FavoritesRepository.removePerson(card)) removed = Removed(null, card, ++removeCount) else failed = true
        }
    }
    val moveToTop: (FavoriteTitle) -> Unit = { title ->
        scope.launch {
            val all = sortedFavorites(state.titles, FavoritesFilter.All, FavoritesSort.Rank)
            val order = listOf(title) + all.filterNot { it.entry == title.entry }
            if (!FavoritesRepository.saveOrder(order)) failed = true
        }
    }
    // Trakt ranks films and shows as one list, so reorder always edits the whole list.
    val startReorder: () -> Unit = {
        filter = FavoritesFilter.All
        sortChoice = FavoritesSort.Rank
        genre = null
        watchFilter = WatchFilter.Any
        reordering = true
    }
    val menuFor: (FavoriteTitle) -> List<RedesignAction> = { title -> titleActions(title, state, onPosterClick, { noteFor = it }, moveToTop, { startReorder() }, remove) }

    ProvideRedesignMenuSurface(backdrop) {
    RedesignTypography(enabled = true) {
    CompositionLocalProvider(LocalNuvioShelfHeaderStyle provides NuvioShelfHeaderStyle.Editorial) {
    BoxWithConstraints(Modifier.fillMaxSize().testTag("favorites_page")) {
        val padding = desktopPageHorizontalPaddingForWidth(maxWidth.value)
        val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
        var heroExpanded by rememberSaveable { mutableStateOf(false) }
        OverlayEscapeHandler(enabled = heroExpanded) { heroExpanded = false }
        val heroHeight by animateDpAsState(folderHeroHeight(windowHeight, heroExpanded), tween(360, easing = FastOutSlowInEasing), label = "favorites_hero_height")
        val gridState = rememberLazyGridState()
        val rowPinned by rememberFilterRowPinned(gridState, FilterRowKey)
        // While loading, the hero tile is a placeholder at its loaded size (design "Favorites · loading").
        val showHero = (heroItems.isNotEmpty() || state.isLoading) && !reordering
        val topPadding = topChromePadding ?: 0.dp
        val people = filter == FavoritesFilter.People
        val reorder = remember { ReorderState() }
        LaunchedEffect(reordering, shown) { if (reordering) reorder.start(shown) else reorder.stop() }
        val finishReorder: () -> Unit = {
            val order = reorder.items.toList()
            reordering = false
            if (order.isNotEmpty()) scope.launch { if (!FavoritesRepository.saveOrder(order)) failed = true }
        }
        val reorderFocus = remember { FocusRequester() }
        // A filter, sort or layout change while the row is pinned keeps it pinned with the new results under it
        // (folders' rule): the grid scrolls back to the row instead of staying deep in the old list.
        val pinnedNow by androidx.compose.runtime.rememberUpdatedState(rowPinned)
        LaunchedEffect(filter, sort, genre, watchFilter, rows) {
            if (pinnedNow) {
                val index = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == FilterRowKey }?.index ?: (if (showHero) 2 else 1)
                gridState.scrollToItem(index)
            }
        }
        LaunchedEffect(reordering) { if (reordering) runCatching { reorderFocus.requestFocus() } }

        LazyVerticalGrid(
            columns = if (rowsMode) GridCells.Fixed(1) else GridCells.Adaptive(FolderPosterMinCell),
            state = gridState,
            modifier = Modifier.fillMaxSize().padding(top = topPadding).clipToBounds()
                .then(if (reordering) Modifier.reorderGestures(gridState, reorder).focusRequester(reorderFocus).focusable().onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (e.key == Key.Enter) { finishReorder(); return@onPreviewKeyEvent true }
                    val at = reorder.picked ?: return@onPreviewKeyEvent false
                    val cells = gridState.layoutInfo.visibleItemsInfo.filter { it.contentType == PosterCellType }
                    val columns = cells.count { it.row == cells.firstOrNull()?.row }.coerceAtLeast(1)
                    val to = reorderKeyTarget(at, e.key, columns, reorder.items.size) ?: return@onPreviewKeyEvent false
                    reorder.move(at, to)
                    reorder.picked = to
                    true
                } else Modifier)
                .testTag("favorites_grid"),
            contentPadding = PaddingValues(start = if (rowsMode) 0.dp else padding, end = if (rowsMode) 0.dp else padding, bottom = nuvioSafeBottomPadding(28.dp)),
            horizontalArrangement = Arrangement.spacedBy(FolderGridGap),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            val inset = if (rowsMode) padding else 0.dp
            item(key = "name", span = { GridItemSpan(maxLineSpan) }) {
                FavoritesNameBand(Modifier.padding(horizontal = inset))
            }
            if (showHero) {
                item(key = "hero", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.padding(horizontal = inset)) {
                        Crossfade(heroItems.isEmpty(), animationSpec = tween(300), label = "favorites_hero_loading") { blank ->
                            if (blank) {
                                Box(Modifier.fillMaxWidth().height(heroHeight).skeleton(RoundedCornerShape(18.dp)).testTag("favorites_skeleton_hero"))
                            } else {
                                FavoritesHero(heroItems, heroHeight, heroExpanded, { heroExpanded = !heroExpanded }, onPosterClick)
                            }
                        }
                    }
                }
            }
            // No tracker: just the card under the name (nothing to filter, sort or count).
            if (state.available) stickyHeader(key = FilterRowKey) {
                if (reordering) {
                    ReorderBar(sourceName, padding, onCancel = { reordering = false }, onDone = finishReorder)
                } else {
                    HomePageFilterRow(
                        pinned = rowPinned,
                        tint = backdrop?.tint,
                        name = stringResource(Res.string.favorites_title),
                        logoUrl = null,
                        onBack = { scope.launch { gridState.animateScrollToItem(0) } },
                        horizontalPadding = padding,
                        modifier = if (rowsMode) Modifier else Modifier.bleedHorizontally(padding),
                        menus = {
                            RedesignPillGroup(
                                options = FavoritesFilter.entries.filter { it != FavoritesFilter.People || state.peopleSource != null || state.people.isNotEmpty() },
                                selected = filter,
                                label = { stringResource(it.label()) },
                                onSelect = { filter = it },
                                optionTag = { "favorites_filter_${it.name.lowercase()}" },
                            )
                            // Rows hide the menus, as folders do: the rows are fixed shelves (Top 10, Unwatched…),
                            // so filters there would only reach Films and Shows. Grid and Films / Shows use them.
                            if (!people && !rowsMode) {
                                RedesignMenuButton(
                                    label = stringResource(Res.string.favorites_sort),
                                    options = FavoritesSort.entries.filter { it != FavoritesSort.Rank || state.canRank }
                                        .map { RedesignMenuOption(it, it.label()) },
                                    selected = sort,
                                    onSelect = { sortChoice = it },
                                    active = sort != defaultSort,
                                    tag = "favorites_sort",
                                )
                                if (genres.isNotEmpty()) RedesignMenuButton(
                                    label = genre ?: stringResource(Res.string.favorites_genre),
                                    options = genres.map { RedesignMenuOption<String?>(it, it, genreCounts[it]) },
                                    selected = genre,
                                    onSelect = { genre = it },
                                    active = genre != null,
                                    onClear = { genre = null },
                                    tag = "favorites_genre",
                                )
                                RedesignMenuButton(
                                    label = stringResource(Res.string.favorites_watch_status),
                                    options = WatchFilter.entries.map {
                                        RedesignMenuOption(it, it.label(), when (it) {
                                            WatchFilter.Any -> sorted.size
                                            WatchFilter.Watched -> watchedCount
                                            WatchFilter.Unwatched -> sorted.size - watchedCount
                                        })
                                    },
                                    selected = watchFilter,
                                    onSelect = { watchFilter = it },
                                    active = watchFilter != WatchFilter.Any,
                                    tag = "favorites_watch_status",
                                )
                            }
                        },
                        trailing = {
                            // Pinned bar spec (See all · filtered): "4 of 19" while a filter is set, then Clear.
                            val gridMenus = !people && !rowsMode
                            val filtered = gridMenus && (genre != null || watchFilter != WatchFilter.Any)
                            if (!state.isLoading) Text(
                                when {
                                    people -> stringResource(Res.string.favorites_count_people, state.people.size)
                                    filtered -> stringResource(Res.string.page_bar_count_of, shown.size.toString(), sorted.size.toString())
                                    else -> stringResource(Res.string.favorites_count_titles, shown.size)
                                },
                                style = redesignText(13.sp, color = RedesignColors.textMuted),
                                maxLines = 1,
                                modifier = Modifier.testTag("favorites_count"),
                            )
                            if (gridMenus && (filtered || sort != defaultSort)) {
                                RedesignPillButton(
                                    stringResource(Res.string.action_clear),
                                    onClick = { genre = null; watchFilter = WatchFilter.Any; sortChoice = null },
                                    modifier = Modifier.testTag("favorites_clear"),
                                )
                            }
                            if (state.canRank && sort == FavoritesSort.Rank && !people && state.titles.size > 1) {
                                RedesignIconButton(stringResource(Res.string.favorites_reorder), startReorder, modifier = Modifier.testTag("favorites_reorder"), vector = Icons.Rounded.SwapVert)
                            }
                            if (filter == FavoritesFilter.All) RedesignPillGroup(
                                options = listOf(false, true),
                                selected = rows,
                                label = { stringResource(if (it) Res.string.page_bar_rows else Res.string.page_bar_grid) },
                                onSelect = { rows = it },
                                optionTag = { if (it) "favorites_rows" else "favorites_grid_toggle" },
                            )
                        },
                    )
                }
            }

            when {
                !state.available -> stateItem {
                    PageStateCard(
                        stringResource(Res.string.favorites_no_tracker_title),
                        stringResource(Res.string.favorites_no_tracker_message),
                        stringResource(Res.string.favorites_no_tracker_action),
                        onAction = onConnectTracking,
                    )
                }
                // Rows: Home's row placeholders (eyebrow, title, posters at their sizes); Grid: sheen posters.
                state.isLoading && rowsMode -> item(key = "skeleton_rows", span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.testTag("favorites_skeleton_rows"), verticalArrangement = Arrangement.spacedBy(30.dp)) {
                        HomeSkeletonRow(horizontalPadding = padding)
                        HomeSkeletonRow(horizontalPadding = padding)
                    }
                }
                state.isLoading -> items(14, key = { "skeleton_$it" }) {
                    Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).skeleton(RoundedCornerShape(12.dp)))
                }
                people -> peopleGrid(state, padding, onPersonClick, removePerson)
                state.titlesError && state.titles.isEmpty() -> stateItem {
                    RedesignLoadProblem(
                        onRetry = { FavoritesRepository.reload() },
                        title = stringResource(Res.string.favorites_error_title),
                        message = stringResource(Res.string.favorites_error_message, sourceName),
                        tag = "favorites-error",
                    )
                }
                state.titles.isEmpty() && (state.people.isEmpty() || !rowsMode) -> stateItem {
                    PageStateCard(
                        stringResource(Res.string.favorites_empty_title),
                        stringResource(Res.string.favorites_empty_message),
                        stringResource(Res.string.favorites_empty_action),
                        onAction = onBrowseHome,
                    )
                }
                rowsMode -> favoritesRows(state, top, state.titles, defaultSort, isWatched, watched.watchedKeys, fullyWatched, sourceName, padding, onPosterClick, onPersonClick, menuFor)
                reordering -> items(reorder.items, key = { it.cellKey() }, contentType = { PosterCellType }) { title ->
                    ReorderCell(title, reorder, reorder.items.indexOf(title) + 1)
                }
                shown.isEmpty() -> stateItem {
                    PageStateCard(stringResource(Res.string.favorites_filtered_empty), "", null, onAction = null)
                }
                else -> items(shown, key = { it.cellKey() }, contentType = { PosterCellType }) { title ->
                    Box(Modifier.animateItem(fadeInSpec = tween(220), placementSpec = tween(260, easing = FastOutSlowInEasing), fadeOutSpec = null)) {
                        FavoritePosterCell(
                            title = title,
                            rank = title.entry.rank.takeIf { sort == FavoritesSort.Rank && state.canRank },
                            isWatched = isWatched(title.preview),
                            onClick = { onPosterClick(title.preview) },
                            actions = menuFor(title),
                            quickLookRow = shown.map { it.preview },
                        )
                    }
                }
            }
            item(key = "room", span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().height((maxHeight - topPadding - HomePageFilterRowHeight - 18.dp).coerceAtLeast(1.dp)))
            }
        }
        NuvioDesktopVerticalScrollbar(gridState, Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(top = topPadding, end = 4.dp, bottom = 4.dp))

        // The foot of the page: the reorder hint while editing ranks, else the Undo toast after a removal.
        FavoritesBottomPill(
            reordering = reordering,
            removed = removed,
            failed = failed,
            sourceName = sourceName,
            onUndo = { r ->
                removed = null
                scope.launch {
                    val ok = r.title?.let { FavoritesRepository.restore(it) } ?: r.person?.let { FavoritesRepository.restorePerson(it) }
                    if (ok == false) failed = true
                }
            },
            onExpire = { id -> if (removed?.id == id) removed = null },
            onFailedShown = { failed = false },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp),
        )
        noteFor?.let { target ->
            NoteEditor(target, sourceName, onDismiss = { noteFor = null }) { text ->
                noteFor = null
                scope.launch { if (!FavoritesRepository.setNote(target, text)) failed = true }
            }
        }
    }
    }
    }
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.stateItem(content: @Composable () -> Unit) {
    item(key = "state", span = { GridItemSpan(maxLineSpan) }) {
        Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun FavoritesNameBand(modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(64.dp).testTag("favorites_name"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Heart, modifier = Modifier.size(28.dp))
        Text(stringResource(Res.string.favorites_title), style = redesignText(26.sp, FontWeight.Bold, letterSpacing = RedesignTightTracking))
    }
}

/** Home's hero tile cycling your top 10 in rank order; a note replaces the overview as a quote. */
@Composable
private fun FavoritesHero(items: List<MetaPreview>, height: Dp, expanded: Boolean, onToggle: () -> Unit, onItemClick: (MetaPreview) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(Modifier.fillMaxWidth().height(height).clip(shape).border(1.dp, RedesignColors.hairline, shape).testTag("favorites_hero")) {
        HomeHeroMetaLoadEffect(items)
        val hero = rememberHomeHeroState(items)
        CompositionLocalProvider(LocalHomeHeroHeightCap provides height) {
            HomeHeroSection(
                items = hero.items,
                viewportHeight = 640.dp,
                sectionPadding = 26.dp,
                showImdbRating = hero.showImdbRating,
                showMdbListRatings = hero.showMdbListRatings,
                onItemClick = onItemClick,
                expanded = expanded,
                onToggleExpanded = onToggle,
            )
        }
        Row(
            Modifier.padding(18.dp).height(28.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                .border(1.dp, RedesignColors.hairline, CircleShape).padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Heart, modifier = Modifier.size(14.dp))
            Text(stringResource(Res.string.favorites_hero_chip), style = redesignText(12.5.sp, FontWeight.Bold))
        }
    }
}

/** All in Rows: Your top 10, Unwatched favorites, Favorite people, From your people, then Films and Shows. */
private fun androidx.compose.foundation.lazy.grid.LazyGridScope.favoritesRows(
    state: FavoritesUiState,
    top: List<FavoriteTitle>,
    shown: List<FavoriteTitle>,
    sort: FavoritesSort,
    isWatched: (MetaPreview) -> Boolean,
    watchedKeys: Set<String>,
    fullyWatched: Set<String>,
    sourceName: String,
    padding: Dp,
    onPosterClick: (MetaPreview) -> Unit,
    onPersonClick: (Int, String, String?) -> Unit,
    menuFor: (FavoriteTitle) -> List<RedesignAction>,
) {
    fun row(key: String, title: @Composable () -> String, eyebrow: @Composable () -> String?, titles: List<FavoriteTitle>, style: HomeRowStyle) {
        if (titles.isEmpty()) return
        item(key = key, span = { GridItemSpan(maxLineSpan) }) {
            // Each row's ⋯ → Row style, as on Home (Your top 10 with Small / Medium / Large); saved with
            // Home's row styles, so it syncs. [style] is the row's default.
            val styleKey = "favorites_$key"
            val settings by remember {
                HomeCatalogSettingsRepository.snapshot()
                HomeCatalogSettingsRepository.uiState
            }.collectAsStateWithLifecycle()
            val shown = settings.rowStyles[styleKey] ?: style
            val section = HomeCatalogSection(
                key = styleKey,
                title = title(),
                subtitle = "",
                addonName = "",
                target = CatalogTarget.Library(contentType = "movie", sectionType = "favorites"),
                items = titles.map { it.preview },
                canExpand = false,
            )
            val byKey = titles.associateBy { it.preview.stableKey() }
            val supplies = remember(section.items) { homeRowStyleSupplies(section.items, CurrentDateProvider.todayIsoDate()) }
            val header = homeRowHeader(
                key = styleKey,
                title = section.title,
                reorder = remember { HomeRowReorderState {} },
                hide = remember { HomeRowHideState { _, _ -> } },
                canReorder = false,
                rowStyle = shown,
                onReorder = {},
                dragHandle = Modifier,
                styleBinding = RowStyleBinding(
                    current = shown,
                    onStyle = { HomeCatalogSettingsRepository.setRowStyle(styleKey, it, style) },
                    supplies = supplies,
                    // Editorial band's line is written per Home row.
                    excluded = setOf(HomeRowStyleChoice.EditorialBand),
                ),
                // Favorites' rows follow the page's filters; they aren't hidden one by one.
                canHide = false,
            )
            androidx.compose.runtime.CompositionLocalProvider(LocalHomeRowHeader provides header) {
                FavoriteRowMenuHost(byKey, menuFor) { open ->
                    HomeCatalogRowSection(
                        section = section,
                        entries = section.items,
                        watchedKeys = watchedKeys,
                        fullyWatchedSeriesKeys = fullyWatched,
                        sectionPadding = padding,
                        rowStyle = shown,
                        eyebrow = eyebrow(),
                        onPosterClick = onPosterClick,
                        onPosterLongClick = open,
                    )
                }
            }
        }
    }
    if (state.canRank) row("top", { stringResource(Res.string.favorites_top_ten) }, { stringResource(Res.string.favorites_top_ten_eyebrow, sourceName) }, top, HomeRowStyle.NumberedRanking)
    row("unwatched", { stringResource(Res.string.favorites_unwatched) }, { stringResource(Res.string.favorites_unwatched_eyebrow) }, unwatchedFavorites(state.titles, isWatched), HomeRowStyle.Posters)
    if (state.people.isNotEmpty()) item(key = "people", span = { GridItemSpan(maxLineSpan) }) {
        Column {
            NuvioShelfSectionHeader(
                title = stringResource(Res.string.favorites_people),
                eyebrow = state.peopleSource?.let { stringResource(Res.string.favorites_people_eyebrow, it.displayName) },
                modifier = Modifier.padding(horizontal = padding).padding(bottom = 12.dp),
                showViewAll = false,
            )
            val rowState = androidx.compose.foundation.lazy.rememberLazyListState()
            // Home shelves' rule: the row owns sideways swipes (and drag), so they never go Back.
            LazyRow(state = rowState, modifier = Modifier.nuvioDesktopDragScroll(rowState), contentPadding = PaddingValues(horizontal = padding), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(state.people, key = { "p_${it.person.tmdbId}_${it.name}" }) { card ->
                    PersonTile(card, 146.dp, onClick = { card.person.tmdbId?.let { onPersonClick(it, card.name, card.photo) } })
                }
            }
        }
    }
    if (state.fromPeople.isNotEmpty()) item(key = "from_people", span = { GridItemSpan(maxLineSpan) }) {
        Column {
            NuvioShelfSectionHeader(
                title = stringResource(Res.string.favorites_from_people),
                eyebrow = stringResource(Res.string.favorites_from_people_eyebrow),
                modifier = Modifier.padding(horizontal = padding).padding(bottom = 12.dp),
                showViewAll = false,
            )
            val rowState = androidx.compose.foundation.lazy.rememberLazyListState()
            // Home shelves' rule: the row owns sideways swipes (and drag), so they never go Back.
            LazyRow(state = rowState, modifier = Modifier.nuvioDesktopDragScroll(rowState), contentPadding = PaddingValues(horizontal = padding), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(state.fromPeople, key = { "fp_${it.preview.stableKey()}" }) { card -> FromPeopleTile(card) { onPosterClick(card.preview) } }
            }
        }
    }
    // Rows have no filter menus: Films and Shows follow the source's default order (your rank on Trakt).
    val films = sortedFavorites(shown, FavoritesFilter.Films, sort)
    val shows = sortedFavorites(shown, FavoritesFilter.Shows, sort)
    row("films", { stringResource(Res.string.favorites_films_row) }, { null }, films, HomeRowStyle.Posters)
    row("shows", { stringResource(Res.string.favorites_shows_row) }, { null }, shows, HomeRowStyle.Posters)
}

/** A row's right-click / press-and-hold opens the favorites menu for that poster. */
@Composable
private fun FavoriteRowMenuHost(
    byKey: Map<String, FavoriteTitle>,
    menuFor: (FavoriteTitle) -> List<RedesignAction>,
    content: @Composable (open: (MetaPreview) -> Unit) -> Unit,
) {
    val menu = remember { MutableTransitionState(false) }
    var target by remember { mutableStateOf<FavoriteTitle?>(null) }
    var anchor by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxWidth().redesignContextMenuTrigger { anchor = it }) {
        content { preview ->
            byKey[preview.stableKey()]?.let { target = it; menu.targetState = true }
        }
        target?.let { RedesignContextMenu(menu, menuFor(it).localized(), anchor) }
    }
}

private fun titleActions(
    title: FavoriteTitle,
    state: FavoritesUiState,
    onDetails: (MetaPreview) -> Unit,
    onNote: (FavoriteTitle) -> Unit,
    onTop: (FavoriteTitle) -> Unit,
    onReorder: (FavoriteTitle) -> Unit,
    onRemove: (FavoriteTitle) -> Unit,
): List<RedesignAction> = buildList {
    add(RedesignAction("§details", Icons.Rounded.Info, tag = "favorites_menu_details") { onDetails(title.preview) })
    if (state.canNote) add(RedesignAction(if (title.entry.note == null) "§add_note" else "§edit_note", Icons.Rounded.Edit, separatorBefore = true, tag = "favorites_menu_note") { onNote(title) })
    if (state.canRank) {
        add(RedesignAction("§top", Icons.Rounded.VerticalAlignTop, separatorBefore = !state.canNote, tag = "favorites_menu_top") { onTop(title) })
        add(RedesignAction("§reorder", Icons.Rounded.SwapVert, tag = "favorites_menu_reorder") { onReorder(title) })
    }
    add(RedesignAction("§remove", Icons.Rounded.Delete, destructive = true, separatorBefore = true, tag = "favorites_menu_remove") { onRemove(title) })
}

/** The menu labels are resolved where the menu is drawn (actions are built outside composition). */
@Composable
private fun List<RedesignAction>.localized(): List<RedesignAction> {
    val details = stringResource(Res.string.favorites_menu_details)
    val add = stringResource(Res.string.favorites_menu_add_note)
    val edit = stringResource(Res.string.favorites_menu_edit_note)
    val top = stringResource(Res.string.favorites_menu_move_top)
    val reorder = stringResource(Res.string.favorites_menu_reorder)
    val remove = stringResource(Res.string.favorites_menu_remove)
    val labels = mapOf("§details" to details, "§add_note" to add, "§edit_note" to edit, "§top" to top, "§reorder" to reorder, "§remove" to remove)
    return map { a -> RedesignAction(labels[a.label] ?: a.label, a.icon, a.destructive, a.tag, a.trailing, a.separatorBefore, a.onClick) }
}

@Composable
private fun FavoritePosterCell(
    title: FavoriteTitle,
    rank: Int?,
    isWatched: Boolean,
    onClick: () -> Unit,
    actions: List<RedesignAction>,
    quickLookRow: List<MetaPreview>,
) {
    val menu = remember { MutableTransitionState(false) }
    var anchor by remember { mutableStateOf(Offset.Zero) }
    val localized = actions.localized()
    Box(Modifier.redesignContextMenuTrigger { anchor = it; menu.targetState = true }.testTag("favorite_cell")) {
        HomePosterCard(
            item = title.preview,
            fillWidth = true,
            isWatched = isWatched,
            onClick = onClick,
            onLongClick = { menu.targetState = true },
            quickLookRow = quickLookRow,
        )
        if (rank != null) RankChip(rank, Modifier.padding(8.dp))
        RedesignContextMenu(menu, localized, anchor)
    }
}

@Composable
private fun RankChip(rank: Int, modifier: Modifier = Modifier) {
    Box(
        modifier.heightIn(min = 22.dp).widthIn(min = 24.dp).clip(CircleShape).background(Color(0xFFF3F4F6)).padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(rank.toString(), style = redesignText(12.sp, FontWeight.ExtraBold, Color(0xFF0A0B0D)))
    }
}

/** Details' Cast & crew portrait tile: a 2:3 headshot (initials without one), the next-release chip on its foot, name and known-for under it. */
@Composable
private fun PersonTile(card: FavoritePersonCard, width: Dp?, onClick: () -> Unit, actions: List<RedesignAction> = emptyList()) {
    val menu = remember { MutableTransitionState(false) }
    var anchor by remember { mutableStateOf(Offset.Zero) }
    val shape = RoundedCornerShape(12.dp)
    Column(
        (if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .clickable(onClick = onClick)
            .then(if (actions.isNotEmpty()) Modifier.redesignContextMenuTrigger { anchor = it; menu.targetState = true } else Modifier)
            .testTag("favorite_person"),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(shape).background(Color(0xFF1B1D22)).border(1.dp, RedesignColors.hairline, shape)) {
            if (card.photo != null) {
                NuvioAsyncImage(model = card.photo, contentDescription = card.name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Text(
                    card.name.split(' ').mapNotNull { it.firstOrNull()?.uppercase() }.take(2).joinToString(""),
                    style = redesignText(30.sp, FontWeight.Bold, RedesignColors.textSecondary),
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            card.next?.let { next ->
                val label = when (next.reason) {
                    FromPeopleReason.New -> stringResource(Res.string.favorites_new_prefix, next.preview.name)
                    FromPeopleReason.ComingSoon -> stringResource(Res.string.favorites_next_prefix, next.preview.name)
                    FromPeopleReason.StartWith -> null
                }
                if (label != null) Text(
                    label,
                    style = redesignText(11.sp, FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                        .clip(RoundedCornerShape(7.dp)).background(Color(0xB8080A0B)).padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
        Text(card.name, style = redesignText(13.5.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 9.dp))
        card.knownFor?.let {
            Text(it, style = redesignText(12.sp, color = RedesignColors.textMuted), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        if (actions.isNotEmpty()) RedesignContextMenu(menu, actions, anchor)
    }
}

/** People: the portrait tiles in the poster grid's columns. */
private fun androidx.compose.foundation.lazy.grid.LazyGridScope.peopleGrid(
    state: FavoritesUiState,
    padding: Dp,
    onPersonClick: (Int, String, String?) -> Unit,
    onRemove: (FavoritePersonCard) -> Unit,
) {
    if (state.peopleSource == null && state.people.isEmpty()) {
        stateItem { PageStateCard(stringResource(Res.string.favorites_people), stringResource(Res.string.favorites_people_unavailable), null, onAction = null) }
        return
    }
    if (state.peopleLoading && state.people.isEmpty()) {
        items(12, key = { "pskel_$it" }) { Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).background(RedesignColors.fill)) }
        return
    }
    if (state.people.isEmpty()) {
        stateItem { PageStateCard(stringResource(Res.string.favorites_empty_title), stringResource(Res.string.favorites_empty_message), null, onAction = null) }
        return
    }
    items(state.people, key = { "pg_${it.person.tmdbId}_${it.name}" }) { card ->
        val open = stringResource(Res.string.favorites_menu_open_person)
        val removeLabel = stringResource(Res.string.favorites_menu_remove)
        PersonTile(
            card, null,
            onClick = { card.person.tmdbId?.let { onPersonClick(it, card.name, card.photo) } },
            actions = listOf(
                RedesignAction(open, Icons.AutoMirrored.Rounded.OpenInNew) { card.person.tmdbId?.let { onPersonClick(it, card.name, card.photo) } },
                RedesignAction(removeLabel, Icons.Rounded.Delete, destructive = true, separatorBefore = true) { onRemove(card) },
            ),
        )
    }
}

/** A From your people card: the poster with a New (green), date (white) or Start with chip, who it is for, and the title. */
@Composable
private fun FromPeopleTile(card: FromPeopleCard, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.width(146.dp).clickable(onClick = onClick).testTag("favorites_from_people_card")) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(shape).background(Color(0xFF1B1D22))) {
            card.preview.poster?.let { NuvioAsyncImage(model = it, contentDescription = card.preview.name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            val (label, bg, fg) = when (card.reason) {
                FromPeopleReason.New -> Triple(stringResource(Res.string.favorites_reason_new), Color(0xFF7BE0B0), Color(0xFF0B1A14))
                FromPeopleReason.ComingSoon -> Triple(card.date?.let { "${it.day} ${it.month.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() }} ${it.year}" } ?: "", Color(0xFFF3F4F6), Color(0xFF0B0C0E))
                FromPeopleReason.StartWith -> Triple(stringResource(Res.string.favorites_reason_start), Color(0xFFF3F4F6), Color(0xFF0B0C0E))
            }
            if (label.isNotBlank()) Text(
                label,
                style = redesignText(11.5.sp, FontWeight.Bold, fg),
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).clip(CircleShape).background(bg).padding(horizontal = 9.dp, vertical = 3.dp),
            )
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.width(16.dp).height(24.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF1B1D22))) {
                card.personPhoto?.let { NuvioAsyncImage(model = it, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            Text(card.personName, style = redesignText(12.5.sp, color = RedesignColors.textSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(card.preview.name, style = redesignText(13.5.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------- reorder

/**
 * Rank editing (Home design, "Favorites · reorder"): drag a poster, or Enter then ← → / ↑ ↓. The
 * lifted poster follows the pointer with a tilt that leans with sideways speed (about 1° per 300
 * dp/s, at most ±4°) and springs level when the pointer slows; the others glide aside.
 */
private class ReorderState {
    val items = mutableStateListOf<FavoriteTitle>()
    var dragged by mutableStateOf<FavoriteTitle?>(null)
    var delta by mutableStateOf(Offset.Zero)
    var tilt by mutableStateOf(0f)
    var picked by mutableStateOf<Int?>(null)
    var lastMove = TimeSource.Monotonic.markNow()

    fun start(titles: List<FavoriteTitle>) {
        if (items.isNotEmpty() && dragged != null) return
        items.clear(); items.addAll(titles); dragged = null; delta = Offset.Zero; tilt = 0f; picked = null
    }

    fun stop() {
        items.clear(); dragged = null; delta = Offset.Zero; tilt = 0f; picked = null
    }

    fun move(from: Int, to: Int) {
        if (from == to || from !in items.indices || to !in items.indices) return
        items.add(to, items.removeAt(from))
    }
}

private fun Modifier.reorderGestures(grid: LazyGridState, state: ReorderState): Modifier = pointerInput(state) {
    val dpPerPx = 1f / density
    detectDragGestures(
        onDragStart = { start ->
            val hit = grid.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                val o = info.offset; val s = info.size
                start.x >= o.x && start.x <= o.x + s.width && start.y >= o.y && start.y <= o.y + s.height && info.contentType == PosterCellType
            }
            state.dragged = hit?.let { info -> state.items.firstOrNull { it.cellKey() == info.key } }
            state.delta = Offset.Zero
            state.lastMove = TimeSource.Monotonic.markNow()
        },
        onDrag = { change, amount ->
            val dragged = state.dragged ?: return@detectDragGestures
            change.consume()
            state.delta += amount
            val elapsed = state.lastMove.elapsedNow().inWholeMilliseconds.coerceAtLeast(1)
            state.lastMove = TimeSource.Monotonic.markNow()
            val dpPerSecond = amount.x * dpPerPx * 1000f / elapsed
            state.tilt = (dpPerSecond / 300f).coerceIn(-4f, 4f)
            val key = dragged.cellKey()
            val info = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return@detectDragGestures
            val center = Offset(info.offset.x + info.size.width / 2f + state.delta.x, info.offset.y + info.size.height / 2f + state.delta.y)
            val target = grid.layoutInfo.visibleItemsInfo.firstOrNull { other ->
                other.key != key && other.contentType == PosterCellType &&
                    center.x >= other.offset.x && center.x <= other.offset.x + other.size.width &&
                    center.y >= other.offset.y && center.y <= other.offset.y + other.size.height
            } ?: return@detectDragGestures
            val from = state.items.indexOf(dragged)
            val to = state.items.indexOfFirst { it.cellKey() == target.key }
            if (from >= 0 && to >= 0) {
                state.move(from, to)
                // The poster stays under the pointer: its new slot absorbs the distance it travelled.
                state.delta -= Offset((target.offset.x - info.offset.x).toFloat(), (target.offset.y - info.offset.y).toFloat())
            }
        },
        onDragEnd = { state.dragged = null; state.delta = Offset.Zero; state.tilt = 0f },
        onDragCancel = { state.dragged = null; state.delta = Offset.Zero; state.tilt = 0f },
    )
}

@Composable
private fun androidx.compose.foundation.lazy.grid.LazyGridItemScope.ReorderCell(title: FavoriteTitle, state: ReorderState, rank: Int) {
    val dragging = state.dragged == title
    val picked = state.picked?.let { state.items.getOrNull(it) } == title
    val lifted = dragging || picked
    // The tilt springs back to level when the pointer slows or stops.
    LaunchedEffect(state.tilt, dragging) {
        if (dragging && state.tilt != 0f) { delay(90); state.tilt = 0f }
    }
    val tilt by animateFloatAsState(if (dragging) state.tilt else 0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "reorder_tilt")
    val scale by animateFloatAsState(if (lifted) 1.05f else 1f, tween(160), label = "reorder_lift")
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .then(if (dragging) Modifier.zIndex(2f) else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = tween(200, easing = FastOutSlowInEasing)))
            .graphicsLayer {
                translationX = if (dragging) state.delta.x else 0f
                translationY = if (dragging) state.delta.y else 0f
                rotationZ = tilt
                scaleX = scale; scaleY = scale
            }
            .fillMaxWidth().aspectRatio(2f / 3f)
            .clip(shape)
            .border(if (lifted) 2.dp else 1.dp, if (lifted) Color.White.copy(alpha = 0.95f) else RedesignColors.hairline, shape)
            .background(Color(0xFF1B1D22))
            .clickable { state.picked = state.items.indexOf(title) }
            .testTag("favorites_reorder_cell"),
    ) {
        title.preview.poster?.let { NuvioAsyncImage(model = it, contentDescription = title.preview.name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        RankChip(rank, Modifier.padding(8.dp))
    }
}

@Composable
private fun ReorderBar(sourceName: String, padding: Dp, onCancel: () -> Unit, onDone: () -> Unit) {
    OverlayEscapeHandler { onCancel() }
    Row(
        Modifier.fillMaxWidth().height(HomePageFilterRowHeight).background(Color(0xEB0A0B0D))
            .padding(horizontal = padding).testTag("favorites_reorder_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Heart, modifier = Modifier.size(20.dp))
        Text(stringResource(Res.string.favorites_reorder_title), style = redesignText(16.sp, FontWeight.SemiBold))
        Box(Modifier.width(1.dp).height(24.dp).background(RedesignColors.hairline))
        Text(
            stringResource(Res.string.favorites_reorder_hint, sourceName),
            style = redesignText(13.5.sp, color = RedesignColors.textSecondary),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        RedesignPillButton(stringResource(Res.string.favorites_cancel), onClick = onCancel, modifier = Modifier.testTag("favorites_reorder_cancel"))
        RedesignPillButton(stringResource(Res.string.favorites_done), onClick = onDone, primary = true, modifier = Modifier.testTag("favorites_reorder_done"))
    }
}

/** Keyboard rank editing: arrows move the picked poster (↑ ↓ a row at a time), Enter saves. */
internal fun reorderKeyTarget(index: Int, key: Key, columns: Int, size: Int): Int? = when (key) {
    Key.DirectionLeft -> (index - 1).takeIf { it >= 0 }
    Key.DirectionRight -> (index + 1).takeIf { it < size }
    Key.DirectionUp -> (index - columns).takeIf { it >= 0 }
    Key.DirectionDown -> (index + columns).takeIf { it < size }
    else -> null
}

// ---------------------------------------------------------------- foot of the page

@Composable
private fun FavoritesBottomPill(
    reordering: Boolean,
    removed: Removed?,
    failed: Boolean,
    sourceName: String,
    onUndo: (Removed) -> Unit,
    onExpire: (Long) -> Unit,
    onFailedShown: () -> Unit,
    modifier: Modifier,
) {
    LaunchedEffect(removed?.id) {
        val shown = removed ?: return@LaunchedEffect
        delay(5_000)
        onExpire(shown.id)
    }
    LaunchedEffect(failed) { if (failed) { delay(4_000); onFailedShown() } }
    var last by remember { mutableStateOf<Removed?>(null) }
    if (removed != null) last = removed
    Box(modifier, contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(reordering, enter = fadeIn(tween(180)), exit = fadeOut(tween(140))) {
            BottomPill(Modifier.testTag("favorites_reorder_hint")) {
                Keycap("←"); Keycap("→")
                PillText(stringResource(Res.string.favorites_hint_move))
                PillDivider()
                Keycap("Enter"); PillText(stringResource(Res.string.favorites_hint_save))
                PillDivider()
                Keycap("Esc"); PillText(stringResource(Res.string.favorites_hint_cancel))
            }
        }
        AnimatedVisibility(
            removed != null && !reordering,
            enter = fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.96f),
            exit = fadeOut(tween(160)) + scaleOut(tween(180), targetScale = 0.97f),
        ) {
            val shown = last ?: return@AnimatedVisibility
            BottomPill(Modifier.testTag("favorites_removed_toast")) {
                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Heart, modifier = Modifier.size(16.dp))
                Text(
                    stringResource(Res.string.favorites_removed, shown.name),
                    style = redesignText(13.sp, FontWeight.Medium, RedesignColors.textSecondary),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 420.dp),
                )
                PillDivider()
                Text(
                    stringResource(Res.string.favorites_undo),
                    style = redesignText(13.sp, FontWeight.SemiBold),
                    modifier = Modifier.clickable { onUndo(shown) }.padding(horizontal = 4.dp, vertical = 6.dp).testTag("favorites_undo"),
                )
            }
        }
        AnimatedVisibility(failed && removed == null && !reordering, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
            BottomPill(Modifier.testTag("favorites_failed_toast")) {
                PillText(stringResource(Res.string.favorites_save_failed, sourceName))
            }
        }
    }
}

// ---------------------------------------------------------------- note editor

/** Edit note (Home design, "Favorites · note"): the board's frosted panel over the dimmed page. */
@Composable
private fun NoteEditor(target: FavoriteTitle, sourceName: String, onDismiss: () -> Unit, onSave: (String?) -> Unit) {
    var text by remember(target) { mutableStateOf(target.entry.note.orEmpty()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    OverlayEscapeHandler { onDismiss() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(18.dp)
        Column(
            Modifier.width(400.dp).clip(shape).background(com.nuvio.app.core.ui.LocalRedesignMenuSurface.current).border(1.dp, RedesignColors.hairline, shape)
                .clickable(enabled = false) {}.padding(16.dp).testTag("favorites_note_editor"),
        ) {
            Text(
                stringResource(Res.string.favorites_note_title, target.entry.title).uppercase(),
                style = redesignText(11.sp, FontWeight.Medium, RedesignColors.textMuted, letterSpacing = 0.1.sp),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val fieldShape = RoundedCornerShape(12.dp)
            Box(
                Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 120.dp).clip(fieldShape)
                    .background(RedesignColors.fill).border(1.dp, Color.White.copy(alpha = 0.28f), fieldShape).padding(horizontal = 13.dp, vertical = 11.dp),
            ) {
                if (text.isEmpty()) Text(stringResource(Res.string.favorites_note_placeholder), style = redesignText(14.sp, color = RedesignColors.textMuted))
                BasicTextField(
                    value = text,
                    onValueChange = { text = it.take(TraktFavoritesProvider.MAX_NOTE_LENGTH) },
                    textStyle = TextStyle(color = RedesignColors.textPrimary, fontSize = 14.sp, lineHeight = 21.sp),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && e.key == Key.Enter && (e.isMetaPressed || e.isCtrlPressed)) { onSave(text); true } else false
                    }.testTag("favorites_note_field"),
                )
            }
            Row(Modifier.padding(top = 12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.favorites_note_where, sourceName), style = redesignText(12.sp, color = RedesignColors.textMuted), modifier = Modifier.weight(1f))
                Text("${text.length} / ${TraktFavoritesProvider.MAX_NOTE_LENGTH}", style = redesignText(12.sp, color = RedesignColors.textMuted))
            }
            Row(Modifier.padding(top = 12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                RedesignPillButton(stringResource(Res.string.favorites_cancel), onClick = onDismiss)
                RedesignPillButton(stringResource(Res.string.favorites_save), onClick = { onSave(text) }, primary = true, modifier = Modifier.testTag("favorites_note_save"))
            }
        }
    }
}

// ---------------------------------------------------------------- labels

private fun FavoritesFilter.label() = when (this) {
    FavoritesFilter.All -> Res.string.favorites_filter_all
    FavoritesFilter.Films -> Res.string.favorites_filter_films
    FavoritesFilter.Shows -> Res.string.favorites_filter_shows
    FavoritesFilter.People -> Res.string.favorites_filter_people
}

@Composable
private fun FavoritesSort.label(): String = stringResource(when (this) {
    FavoritesSort.Rank -> Res.string.favorites_sort_rank
    FavoritesSort.Added -> Res.string.favorites_sort_added
    FavoritesSort.Title -> Res.string.favorites_sort_title
    FavoritesSort.Release -> Res.string.favorites_sort_release
    FavoritesSort.Rating -> Res.string.favorites_sort_rating
})

@Composable
private fun WatchFilter.label(): String = stringResource(when (this) {
    WatchFilter.Any -> Res.string.favorites_watch_any
    WatchFilter.Unwatched -> Res.string.favorites_watch_unwatched
    WatchFilter.Watched -> Res.string.favorites_watch_watched
})
