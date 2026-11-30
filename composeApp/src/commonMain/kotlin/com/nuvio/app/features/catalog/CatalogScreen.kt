package com.nuvio.app.features.catalog

import com.nuvio.app.features.wetrakr.rememberWeTrakrDroppedFilter
import com.nuvio.app.features.wetrakr.WeTrakrDroppedTitles
import com.nuvio.app.core.ui.rememberAnimatedArtworkAnimation
import com.nuvio.app.controller.RegisterControllerVerticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nuvio.app.core.ui.NuvioBackButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.nuvio.app.features.collection.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.network.NetworkCondition
import com.nuvio.app.core.network.NetworkStatusRepository
import com.nuvio.app.core.ui.NuvioNetworkOfflineCard
import com.nuvio.app.core.ui.NuvioAsyncImage as AsyncImage
import com.nuvio.app.core.format.formatReleaseDateForDisplay
import com.nuvio.app.core.ui.NuvioDesktopVerticalScrollbar
import com.nuvio.app.core.ui.NuvioCardDepthSurface
import com.nuvio.app.core.ui.NuvioPosterWatchedOverlay
import com.nuvio.app.core.ui.PosterLandscapeAspectRatio
import com.nuvio.app.core.ui.catalogPosterBaseWidthDp
import com.nuvio.app.core.ui.desktopPageHorizontalPaddingForWidth
import com.nuvio.app.core.ui.landscapePosterWidth
import com.nuvio.app.core.ui.rememberPosterCardStyleUiState
import com.nuvio.app.core.ui.desktopPosterHoverScale
import com.nuvio.app.core.ui.nuvioCardDepth
import com.nuvio.app.core.ui.posterCardClickable
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import com.nuvio.app.core.ui.SkeletonPoster
import com.nuvio.app.core.ui.nuvioSafeBottomPadding
import com.nuvio.app.core.ui.posterCardClickable
import com.nuvio.app.core.ui.rememberPosterCardStyleUiState
import com.nuvio.app.core.ui.withDuplicateSafeLazyKeys
import com.nuvio.app.isDesktop
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.PosterShape
import com.nuvio.app.features.home.components.HomeEmptyStateCard
import com.nuvio.app.features.home.components.HomePosterHoverPreview
import com.nuvio.app.features.home.components.HomePosterCard
import com.nuvio.app.features.home.components.preservesOriginalLandscapeArtwork
import com.nuvio.app.features.home.stableKey
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watching.application.WatchingState
import com.nuvio.app.navigation.LocalUseNativeNavigation
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun CatalogScreen(
    title: String,
    subtitle: String,
    target: CatalogTarget,
    onBack: () -> Unit,
    onPosterClick: ((MetaPreview) -> Unit)? = null,
    onPosterLongClick: ((MetaPreview) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val sourceState by CatalogRepository.uiState.collectAsStateWithLifecycle()
    val droppedFilter = rememberWeTrakrDroppedFilter().takeUnless { target is CatalogTarget.Library }
    val uiState = remember(sourceState, droppedFilter) { sourceState.withDroppedFilter(droppedFilter) }
    val homeCatalogSettingsUiState by HomeCatalogSettingsRepository.uiState.collectAsStateWithLifecycle()
    val networkStatusUiState by NetworkStatusRepository.uiState.collectAsStateWithLifecycle()
    val watchedUiState by remember {
        WatchedRepository.ensureLoaded()
        WatchedRepository.uiState
    }.collectAsStateWithLifecycle()
    val fullyWatchedSeriesKeys by WatchedRepository.fullyWatchedSeriesKeys.collectAsStateWithLifecycle()
    val initialScrollPosition = remember(
        target,
        homeCatalogSettingsUiState.hideUnreleasedContent,
    ) {
        CatalogRepository.scrollPosition(
            target = target,
        )
    }
    val gridState = key(target, homeCatalogSettingsUiState.hideUnreleasedContent) {
        rememberLazyGridState(
            initialFirstVisibleItemIndex = initialScrollPosition.firstVisibleItemIndex,
            initialFirstVisibleItemScrollOffset = initialScrollPosition.firstVisibleItemScrollOffset,
        )
    }
    // Lets the controller spatial engine scroll this grid when focus reaches the bottom edge.
    var headerHeightPx by remember { mutableIntStateOf(0) }
    var observedOfflineState by remember { mutableStateOf(false) }

    LaunchedEffect(target, homeCatalogSettingsUiState.hideUnreleasedContent) {
        CatalogRepository.load(
            target = target,
        )
    }

    LaunchedEffect(gridState, target, homeCatalogSettingsUiState.hideUnreleasedContent) {
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (index, offset) ->
                CatalogRepository.saveScrollPosition(
                    target = target,
                    firstVisibleItemIndex = index,
                    firstVisibleItemScrollOffset = offset,
                )
            }
    }


    LaunchedEffect(networkStatusUiState.condition, target) {
        when (networkStatusUiState.condition) {
            NetworkCondition.NoInternet,
            NetworkCondition.ServersUnreachable,
            -> {
                observedOfflineState = true
            }

            NetworkCondition.Online -> {
                if (!observedOfflineState) return@LaunchedEffect
                observedOfflineState = false
                CatalogRepository.load(
                    target = target,
                    force = true,
                )
            }

            NetworkCondition.Unknown,
            NetworkCondition.Checking,
            -> Unit
        }
    }

    LaunchedEffect(target, sourceState, uiState.isLoading) {
        if (uiState.isLoading && !sourceState.isLoading) CatalogRepository.loadMore()
    }

    // Desktop See all: Home's hero tile (a seasonal catalog: its theme's artwork) and the shared filter row.
    if (isDesktop && !LocalUseNativeNavigation.current) {
        HomeSeeAllPage(
            title = title,
            target = target,
            uiState = uiState,
            gridState = gridState,
            watchedKeys = watchedUiState.watchedKeys,
            fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
            networkCondition = networkStatusUiState.condition,
            onBack = onBack,
            onRetry = {
                NetworkStatusRepository.requestRefresh(force = true)
                CatalogRepository.load(target = target, force = true)
            },
            onLoadMore = CatalogRepository::loadMore,
            onPosterClick = onPosterClick,
            onPosterLongClick = onPosterLongClick,
            subtitle = subtitle,
        )
        return
    }

    CatalogContent(
        title = title,
        subtitle = subtitle,
        target = target,
        uiState = uiState,
        gridState = gridState,
        watchedKeys = watchedUiState.watchedKeys,
        fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
        networkCondition = networkStatusUiState.condition,
        onBack = onBack,
        onRetry = {
            NetworkStatusRepository.requestRefresh(force = true)
            CatalogRepository.load(target = target, force = true)
        },
        onPosterClick = onPosterClick,
        onPosterLongClick = onPosterLongClick,
        modifier = modifier,
        onLoadMore = CatalogRepository::loadMore,
    )
}

internal fun CatalogUiState.withDroppedFilter(filter: WeTrakrDroppedTitles?): CatalogUiState {
    if (filter == null) return this
    val visible = filter.visible(items)
    return copy(items = visible, isLoading = isLoading || (visible.isEmpty() && canLoadMore))
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun CatalogContent(
    title: String,
    subtitle: String,
    target: CatalogTarget?,
    uiState: CatalogUiState,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    watchedKeys: Set<String>,
    fullyWatchedSeriesKeys: Set<String>,
    networkCondition: NetworkCondition,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPosterClick: ((MetaPreview) -> Unit)? = null,
    onPosterLongClick: ((MetaPreview) -> Unit)? = null,
    modifier: Modifier = Modifier,
    onLoadMore: (() -> Unit)? = null,
    gridIdentity: Any = target ?: title,
    showHeader: Boolean = true,
    emptyContent: (@Composable () -> Unit)? = null,
    embeddedHorizontalPadding: Dp? = null,
    scrollingIntro: (@Composable () -> Unit)? = null,
    pinnedControls: (@Composable () -> Unit)? = null,
    pinnedControlsTopInset: Dp = 0.dp,
) {
    val scrollViewportModifier = RegisterControllerVerticalScroll(lazyGridState = gridState)
    val posterCardStyle = rememberPosterCardStyleUiState()
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .then(if (showHeader) Modifier.background(MaterialTheme.colorScheme.background) else Modifier),
    ) {
        val pageHorizontalPadding = embeddedHorizontalPadding ?: if (isDesktop) {
            desktopPageHorizontalPaddingForWidth(maxWidth.value)
        } else {
            16.dp
        }
        val basePosterWidthDp = catalogPosterBaseWidthDp(posterCardStyle.widthDp)
        val seasonalTheme = remember(target) { target?.seasonalThemeOrNull() }
        val collections by CollectionRepository.collections.collectAsState()
        val artworkFolder = (target as? CatalogTarget.CollectionSource)?.takeIf { isDesktop }?.let { source ->
            collections.firstOrNull { it.id == source.collectionId }?.artworkFolder(source.folderId)
        }
        val landscapeMode = posterCardStyle.catalogLandscapeModeEnabled || artworkFolder != null
        val preferredCellWidth = if (landscapeMode) landscapePosterWidth(basePosterWidthDp) else basePosterWidthDp.dp
        val density = androidx.compose.ui.platform.LocalDensity.current
        val standardColumns = if (isDesktop) {
            com.nuvio.app.features.home.components.artworkFixedGridColumns(
                constraints.maxWidth, pageHorizontalPadding, preferredCellWidth,
            )
        } else catalogGridColumnsForWidth(maxWidth)
        val fitExtraColumn = isDesktop && embeddedHorizontalPadding != null && with(density) {
            val spacing = 12.dp.roundToPx()
            val usableWidth = constraints.maxWidth - 2 * pageHorizontalPadding.roundToPx()
            val nextCount = standardColumns + 1
            val fittedWidth = (usableWidth - standardColumns * spacing) / nextCount
            // A small reduction uses the remaining pane width without overriding poster sizing.
            fittedWidth >= preferredCellWidth.roundToPx() * 0.95f
        }
        val artworkColumns = standardColumns + if (fitExtraColumn) 1 else 0
        // A full-span intro or filter bar needs slots that cover the whole viewport.
        val gridCells = if (isDesktop && !fitExtraColumn && scrollingIntro == null) {
            GridCells.FixedSize(preferredCellWidth)
        } else GridCells.Fixed(artworkColumns)

        val hasHero = seasonalTheme != null || artworkFolder != null
        val minHeroHeight = (maxHeight * 0.60f).coerceIn(280.dp, 560.dp)
        var heroHeightPx by remember(target) { mutableIntStateOf(0) }
        var headerHeightPx by remember(target) { mutableIntStateOf(0) }

        val keyedArtworkItems = remember(uiState.items) { uiState.items.withDuplicateSafeLazyKeys { it.stableKey() } }
        val enhanceArtwork = target == null || !preservesOriginalLandscapeArtwork(title, target)
        com.nuvio.app.features.home.components.LoadMoreOnScrollEffect(
            state = gridState, canLoadMore = uiState.canLoadMore, isLoading = uiState.isLoading,
            enabled = onLoadMore != null, threshold = artworkColumns * 4, onLoadMore = { onLoadMore?.invoke() },
        )
        val normalBringIntoView = LocalBringIntoViewSpec.current
        var pinnedHeight by remember(gridIdentity) { mutableIntStateOf(0) }
        val maximumControlHeight = with(density) {
            androidx.compose.ui.platform.LocalViewConfiguration.current.minimumTouchTargetSize.height.toPx()
        }
        val pinnedBringIntoView = remember(gridIdentity, normalBringIntoView, maximumControlHeight) {
            com.nuvio.app.features.collection.PinnedFilterBringIntoViewSpec(
                normalBringIntoView, { pinnedHeight }, maximumControlHeight,
            )
        }
        CompositionLocalProvider(
            LocalBringIntoViewSpec provides if (pinnedControls != null) pinnedBringIntoView else normalBringIntoView,
        ) {
        Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
            if (seasonalTheme != null) {
                SeasonalCatalogBackdrop(
                    theme = seasonalTheme,
                    minHeight = minHeroHeight,
                    measuredHeightPx = heroHeightPx,
                    gridState = gridState,
                )
            }
            if (artworkFolder != null) {
                CollectionBackdrop(artworkFolder, minHeroHeight, heroHeightPx) { height ->
                    if (gridState.firstVisibleItemIndex == 0) -gridState.firstVisibleItemScrollOffset.toFloat() else -height
                }
            }
            LazyVerticalGrid(
                columns = gridCells,
                state = gridState,
                modifier = Modifier.fillMaxSize().testTag("catalog_grid").then(scrollViewportModifier),
                contentPadding = PaddingValues(
                    start = pageHorizontalPadding,
                    top = if (hasHero || scrollingIntro != null) 0.dp else {
                        with(androidx.compose.ui.platform.LocalDensity.current) { headerHeightPx.toDp() } + 12.dp
                    },
                    end = pageHorizontalPadding,
                    bottom = nuvioSafeBottomPadding(28.dp),
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (scrollingIntro != null) {
                    item(key = "catalog-intro", span = { GridItemSpan(maxLineSpan) }) { scrollingIntro() }
                }
                if (pinnedControls != null) {
                    stickyHeader(key = "catalog-controls") {
                        val clearance by remember(gridState, density, pinnedControlsTopInset) {
                            derivedStateOf {
                                with(density) {
                                    val top = gridState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.key == "catalog-controls" }?.offset?.y
                                    if (top == null) 0.dp
                                    else (pinnedControlsTopInset.roundToPx() - top.coerceAtLeast(0)).coerceAtLeast(0).toDp()
                                }
                            }
                        }
                        Box(Modifier.fillMaxWidth().padding(top = clearance).onSizeChanged { pinnedHeight = it.height }) {
                            Box(Modifier.fillMaxWidth().testTag("catalog_pinned_controls")) {
                                CompositionLocalProvider(LocalBringIntoViewSpec provides normalBringIntoView) {
                                    pinnedControls()
                                }
                            }
                        }
                    }
                }
                if (seasonalTheme != null) {
                    item(key = "seasonal_catalog_intro", span = { GridItemSpan(maxLineSpan) }, contentType = "seasonal_hero") {
                        SeasonalCatalogIntroduction(
                            title = title,
                            subtitle = subtitle,
                            minHeight = minHeroHeight,
                            modifier = Modifier.onSizeChanged { heroHeightPx = it.height },
                        )
                    }
                }
                if (artworkFolder != null) {
                    item(key = "collection_intro", span = { GridItemSpan(maxLineSpan) }) {
                        CollectionIntroduction(artworkFolder, minHeroHeight, Modifier.onSizeChanged { heroHeightPx = it.height }, subtitle = title)
                    }
                }
                if (uiState.items.isEmpty() && uiState.isLoading) {
                    items(artworkColumns * 3) {
                        if (isDesktop) {
                            CatalogSkeletonTile(
                                cornerRadiusDp = posterCardStyle.cornerRadiusDp,
                                aspectRatio = if (landscapeMode) {
                                    PosterLandscapeAspectRatio
                                } else {
                                    0.68f
                                },
                            )
                        } else {
                            SkeletonPoster(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = posterCardStyle.cornerRadiusDp.dp,
                                showLabels = !posterCardStyle.hideLabelsEnabled,
                            )
                        }
                    }
                } else if (uiState.items.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        if (emptyContent != null) emptyContent() else CatalogEmptyState(
                            errorMessage = uiState.errorMessage,
                            networkCondition = networkCondition,
                            onRetry = onRetry,
                        )
                    }
                } else {
                    items(
                        items = keyedArtworkItems,
                        key = { item -> item.lazyKey },
                    ) { keyedItem ->
                        val item = keyedItem.value
                        val isWatched = WatchingState.isPosterWatched(
                            watchedKeys = watchedKeys,
                            item = item,
                            fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                        )
                        if (isDesktop) {
                            HomePosterCard(
                                item = item,
                                fillWidth = fitExtraColumn,
                                enhanceLandscapeTitles = enhanceArtwork,
                                allowPortraitFallback = artworkFolder == null,
                                useLandscapeBackdropMode = landscapeMode,
                                isWatched = isWatched,
                                onClick = onPosterClick?.let { { it(item) } },
                                onLongClick = onPosterLongClick?.let { { it(item) } },
                                allowInlineExpand = false,
                                quickLookRow = uiState.items,
                            )
                        } else if (item.posterShape == PosterShape.Landscape || posterCardStyle.catalogLandscapeModeEnabled) {
                            HomePosterCard(item = item, fillWidth = true,
                                enhanceLandscapeTitles = enhanceArtwork,
                                isWatched = isWatched,
                                onClick = onPosterClick?.let { { it(item) } },
                                onLongClick = onPosterLongClick?.let { { it(item) } })
                        } else {
                            CatalogPosterTile(
                                item = item,
                                cornerRadiusDp = posterCardStyle.cornerRadiusDp,
                                hideLabels = posterCardStyle.hideLabelsEnabled,
                                isWatched = isWatched,
                                onClick = onPosterClick?.let { { it(item) } },
                                onLongClick = onPosterLongClick?.let { { it(item) } },
                            )
                        }
                    }
                    if (uiState.isLoading) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            CatalogLoadingFooter()
                        }
                    }
                }
            }
            NuvioDesktopVerticalScrollbar(
                state = gridState,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(vertical = 8.dp, horizontal = 4.dp),
            )

            if (showHeader && hasHero) {
                SeasonalCatalogBackControl(pageHorizontalPadding = pageHorizontalPadding, onBack = onBack)
            } else if (showHeader) {
                CatalogHeader(
                    title = title,
                    subtitle = subtitle,
                    pageHorizontalPadding = pageHorizontalPadding,
                    modifier = Modifier.onSizeChanged { headerHeightPx = it.height },
                    onBack = onBack,
                )
            }
        }
    }
    }
}

@Composable
private fun CatalogHeader(
    title: String,
    subtitle: String,
    pageHorizontalPadding: Dp,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalUseNativeNavigation.current) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(44.dp),
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .then(if (isDesktop) Modifier.windowInsetsPadding(WindowInsets.statusBars) else Modifier)
            .padding(horizontal = pageHorizontalPadding)
            .padding(top = if (isDesktop) 32.dp else 52.dp, bottom = 12.dp),
    ) {
        NuvioBackButton(
            onClick = onBack,
            modifier = Modifier.size(if (isDesktop) 48.dp else 40.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            iconSize = 24.dp,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CatalogPosterTile(
    item: MetaPreview,
    cornerRadiusDp: Int,
    hideLabels: Boolean,
    isWatched: Boolean,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    HomePosterCard(item = item, modifier = Modifier.fillMaxWidth(), fillWidth = true,
        respectGlobalPosterStyle = false, isWatched = isWatched, onClick = onClick, onLongClick = onLongClick)
}

@Composable
private fun CatalogSkeletonTile(cornerRadiusDp: Int) {
    CatalogSkeletonTile(cornerRadiusDp = cornerRadiusDp, aspectRatio = 0.68f)
}

@Composable
private fun CatalogSkeletonTile(
    cornerRadiusDp: Int,
    aspectRatio: Float,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .clip(RoundedCornerShape(cornerRadiusDp.dp))
            .background(MaterialTheme.colorScheme.surface),
    )
}

private fun PosterShape.catalogAspectRatio(): Float =
    when (this) {
        PosterShape.Poster -> 0.68f
        PosterShape.Square -> 1f
        PosterShape.Landscape -> 1.78f
    }

private fun catalogGridColumnsForWidth(screenWidth: Dp): Int =
    when {
        screenWidth >= 1400.dp -> 7
        screenWidth >= 1200.dp -> 6
        screenWidth >= 1000.dp -> 5
        screenWidth >= 840.dp -> 4
        else -> 3
    }

@Composable
private fun CatalogEmptyState(
    errorMessage: String?,
    networkCondition: NetworkCondition,
    onRetry: (() -> Unit)? = null,
) {
    if (
        !errorMessage.isNullOrBlank() &&
        (networkCondition == NetworkCondition.NoInternet || networkCondition == NetworkCondition.ServersUnreachable)
    ) {
        NuvioNetworkOfflineCard(
            condition = networkCondition,
            onRetry = onRetry,
        )
        return
    }

    val loadFailed = !errorMessage.isNullOrBlank()
    HomeEmptyStateCard(
        title = stringResource(
            if (loadFailed) Res.string.catalog_load_failed_title else Res.string.catalog_empty_title,
        ),
        message = errorMessage ?: stringResource(Res.string.catalog_empty_message),
        actionLabel = if (loadFailed) stringResource(Res.string.action_retry) else null,
        onActionClick = if (loadFailed) onRetry else null,
    )
}

@Composable
private fun CatalogLoadingFooter() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        NuvioLoadingIndicator(
            modifier = Modifier.size(22.dp),
        )
    }
}
