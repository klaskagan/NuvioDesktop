package com.nuvio.app.features.home

import com.nuvio.app.features.wetrakr.rememberWeTrakrDroppedFilter
import com.nuvio.app.core.ui.LocalPosterHoverSuspended


import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height

import com.nuvio.app.features.home.components.HomeRowReorderState
import com.nuvio.app.features.home.components.HomeRowHideState
import com.nuvio.app.features.home.components.HomeRowBottomPill
import com.nuvio.app.features.home.components.HomeRowLift
import com.nuvio.app.features.home.components.HomeRowReorderEffects
import com.nuvio.app.features.home.components.rememberRowReorderDim
import com.nuvio.app.features.home.components.animateHeroHeight
import com.nuvio.app.features.home.components.rememberHeroResizeState
import androidx.compose.runtime.key
import com.nuvio.app.features.home.components.LocalHomeRowHeader
import com.nuvio.app.features.home.components.homeRowHeader
import com.nuvio.app.MediaKeysHandler
import com.nuvio.app.OverlayEscapeHandler
import androidx.compose.ui.input.key.Key
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.zIndex
import androidx.compose.runtime.DisposableEffect
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.ui.Alignment

import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.core.ui.topBarSurfaceColor
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.AppScreenTab
import com.nuvio.app.isDesktop
import com.nuvio.app.features.watchprogress.continueWatchingItemKey
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.Color
import com.nuvio.app.core.ui.LocalBackdropFocusController
import com.nuvio.app.core.ui.LocalHomeTabsHostedInNavigation
import com.nuvio.app.core.ui.LocalNuvioShelfHeaderStyle
import com.nuvio.app.core.ui.NavLayer
import com.nuvio.app.core.ui.NavSide
import com.nuvio.app.core.ui.NuvioShelfHeaderStyle
import com.nuvio.app.core.ui.RedesignTypography
import com.nuvio.app.core.ui.navTransitionLayer
import com.nuvio.app.features.home.components.LocalHomeHeroHeightCap
import com.nuvio.app.features.home.components.HomeBoard
import com.nuvio.app.features.home.components.HomeBoardSideColumnMinWidth
import com.nuvio.app.features.home.components.homeBoardSide
import com.nuvio.app.features.home.components.HomeSavedFilm
import com.nuvio.app.features.home.components.homeSavedFilms
import com.nuvio.app.features.home.components.HOME_FOR_YOU_UP_NEXT_FILMS
import com.nuvio.app.features.home.components.HOME_MOVIES_UP_NEXT_FILMS
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.home.components.homeContinueWatchingRowItems
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.network.NetworkCondition
import com.nuvio.app.core.network.NetworkStatusRepository
import com.nuvio.app.core.ui.LocalNuvioBottomNavigationOverlayPadding
import com.nuvio.app.core.ui.LocalNuvioNavBarScrollState
import com.nuvio.app.core.ui.LocalVerticalBarPadding
import com.nuvio.app.core.ui.nuvioHorizontalScrollBleed
import com.nuvio.app.core.ui.ScreenActivityEffect
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioNetworkOfflineCard
import com.nuvio.app.core.ui.nuvioSafeBottomPadding
import com.nuvio.app.core.ui.rememberHeroStretchState
import com.nuvio.app.core.ui.rememberPosterCardStyleUiState
import com.nuvio.app.core.ui.withDuplicateSafeLazyKeys
import com.nuvio.app.core.ui.collectMappedAsState
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.servers.ServerRepository
import com.nuvio.app.features.addons.firstEnabledManifestError
import com.nuvio.app.features.cloud.CloudLibraryContentType
import com.nuvio.app.features.cloud.CloudLibraryRepository
import com.nuvio.app.features.cloud.CloudLibraryUiState
import com.nuvio.app.features.cloud.findPlaybackTargetForProgress
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.details.SeriesPrimaryAction
import com.nuvio.app.features.details.seriesPrimaryAction
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.features.home.components.SeasonalSpotlightSection
import com.nuvio.app.features.home.components.HomeCatalogRowSection
import com.nuvio.app.features.home.components.HomeContinueWatchingSection
import com.nuvio.app.features.home.components.HomeStateCard
import com.nuvio.app.features.home.components.HomeStateKind
import com.nuvio.app.features.home.components.HomeHeroReservedSpace
import com.nuvio.app.features.home.components.HomeHeroSection
import com.nuvio.app.features.home.components.HomeSkeletonHero
import com.nuvio.app.features.home.components.HomeSkeletonRow
import com.nuvio.app.features.home.components.ContinueWatchingLayout
import com.nuvio.app.features.tracking.TrackingSettingsRepository
import com.nuvio.app.features.tracking.WatchProgressSource
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watched.WatchedUiState
import com.nuvio.app.features.watched.episodePlaybackId
import com.nuvio.app.features.watched.resolveWatchedBadgesBulk
import com.nuvio.app.features.watched.watchedItemKey
import com.nuvio.app.features.watchprogress.CachedInProgressItem
import com.nuvio.app.features.watchprogress.CachedNextUpItem
import com.nuvio.app.features.watchprogress.ContinueWatchingClickAction
import com.nuvio.app.features.watchprogress.ContinueWatchingEnrichmentCache
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesRepository
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesUiState
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.ContinueWatchingSortMode
import com.nuvio.app.features.watchprogress.isMalformedNextUpSeedContentId
import com.nuvio.app.features.watchprogress.isSeriesTypeForContinueWatching
import com.nuvio.app.features.watchprogress.nextUpDismissKey
import com.nuvio.app.features.watchprogress.parseReleaseDateToEpochMs
import com.nuvio.app.features.watchprogress.resolvedProgressKey
import com.nuvio.app.features.watchprogress.shouldTreatAsInProgressForContinueWatching
import com.nuvio.app.features.watchprogress.shouldUseAsCompletedSeedForContinueWatching
import com.nuvio.app.features.watchprogress.WatchProgressClock
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watchprogress.WatchProgressSourceCoordinator
import com.nuvio.app.features.watchprogress.buildContinueWatchingEpisodeSubtitle
import com.nuvio.app.features.watchprogress.continueWatchingEntries
import com.nuvio.app.features.watchprogress.toContinueWatchingItem
import com.nuvio.app.features.watchprogress.toUpNextContinueWatchingItem
import com.nuvio.app.core.ui.DisintegrationRequest
import com.nuvio.app.core.poster.withCustomPosterUrls
import com.nuvio.app.features.watching.application.WatchingState
import com.nuvio.app.features.watching.domain.WatchingContentRef
import com.nuvio.app.features.watching.domain.isReleasedBy
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.home.components.HomeCollectionRowSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import com.nuvio.app.features.home.components.continueWatchingHeroViewportReserveHeight
import com.nuvio.app.features.home.components.homeCatalogPreviewLimitForWidth
import com.nuvio.app.features.home.components.homeSectionHorizontalPaddingForWidth
import com.nuvio.app.features.home.components.rememberContinueWatchingLayout
import kotlinx.coroutines.CancellationException
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    topChromePadding: Dp? = null,
    animateCollectionGifs: Boolean = true,
    scrollToTopRequests: Flow<Unit> = emptyFlow(),
    onCatalogClick: ((HomeCatalogSection) -> Unit)? = null,
    onPosterClick: ((MetaPreview) -> Unit)? = null,
    onPosterLongClick: ((MetaPreview) -> Unit)? = null,
    onCatalogPosterLongClick: ((String, MetaPreview) -> Unit)? = null,
    onContinueWatchingClick: ((ContinueWatchingItem) -> Unit)? = null,
    onContinueWatchingLongPress: ((ContinueWatchingItem) -> Unit)? = null,
    onContinueWatchingDetails: ((ContinueWatchingItem) -> Unit)? = null,
    /** Movies' Up next: play a film from the Library source's Save list. */
    onSavedFilmClick: ((HomeSavedFilm) -> Unit)? = null,
    /** Movies' Up next: the library menu for a saved film (Home design "Movies · Up next row menu"). */
    onSavedFilmLongPress: ((HomeSavedFilm) -> Unit)? = null,
    continueWatchingDisintegrationRequest: DisintegrationRequest<String>? = null,
    onFolderClick: ((collectionId: String, folderId: String) -> Unit)? = null,
    onFirstCatalogRendered: (() -> Unit)? = null,
    onOpenAddons: (() -> Unit)? = null,
) {
    TraktCalendarHomeBinding()
    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) {
            AddonRepository.initialize()
            CollectionRepository.initialize()
            ContinueWatchingPreferencesRepository.ensureLoaded()
            HomeCatalogSettingsRepository.snapshot()
            WatchedRepository.ensureLoaded()
            WatchProgressRepository.ensureLoaded()
        }
        val authState = AuthRepository.state.value
        if (authState !is AuthState.Authenticated || authState.isAnonymous) {
            WatchProgressSourceCoordinator.ensureStarted()
        }
    }

    val addonSignals by AddonRepository.uiState.collectMappedAsState { state ->
        state.addons.enabledAddons().toHomeAddonSignals()
    }
    val rawHomeUiState by HomeRepository.uiState.collectAsStateWithLifecycle()
    val droppedFilter = rememberWeTrakrDroppedFilter()
    val homeUiState = remember(rawHomeUiState, droppedFilter) {
        droppedFilter?.let { filter ->
            rawHomeUiState.copy(
                heroItems = filter.visible(rawHomeUiState.heroItems),
                movieHeroItems = filter.visible(rawHomeUiState.movieHeroItems),
                showHeroItems = filter.visible(rawHomeUiState.showHeroItems),
                sections = rawHomeUiState.sections.map(filter::visible).filter { it.items.isNotEmpty() },
            )
        } ?: rawHomeUiState
    }
    // Logos and ratings are loaded for every tab's hero, so switching tabs never shows a bare one.
    val allHeroItems = remember(homeUiState.heroItems, homeUiState.movieHeroItems, homeUiState.showHeroItems) {
        (homeUiState.heroItems + homeUiState.movieHeroItems + homeUiState.showHeroItems).distinctBy { it.stableKey() }
    }
    HomeHeroMetaLoadEffect(allHeroItems)
    val homeSettingsUiState by remember {
        HomeCatalogSettingsRepository.snapshot()
        HomeCatalogSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val homeListState = rememberLazyListState()
    val continueWatchingListState = rememberLazyListState()
    val upcomingListState = rememberLazyListState()
    ScreenActivityEffect(homeListState, continueWatchingListState, upcomingListState) { active ->
        if (!active) {
            homeListState.stopScroll(MutatePriority.PreventUserInput)
            continueWatchingListState.stopScroll(MutatePriority.PreventUserInput)
            upcomingListState.stopScroll(MutatePriority.PreventUserInput)
        }
    }
    val collections by CollectionRepository.collections.collectAsStateWithLifecycle()
    val continueWatchingPreferences by ContinueWatchingPreferencesRepository.uiState.collectAsStateWithLifecycle()
    val watchedUiState by WatchedRepository.uiState.collectAsStateWithLifecycle()
    // Movies' Up next reads the Library source's Save list; publish() re-emits when the source changes.
    val libraryUiState by remember { LibraryRepository.uiState }.collectAsStateWithLifecycle()
    val fullyWatchedSeriesKeys by WatchedRepository.fullyWatchedSeriesKeys.collectAsStateWithLifecycle()
    val watchProgressUiState by WatchProgressRepository.uiState.collectAsStateWithLifecycle()
    val effectiveWatchProgressSource = watchProgressUiState.source
    val cloudLibraryUiState by CloudLibraryRepository.uiState.collectAsStateWithLifecycle()
    val networkStatusUiState by NetworkStatusRepository.uiState.collectAsStateWithLifecycle()
    val trackingSettingsUiState by remember {
        TrackingSettingsRepository.ensureLoaded()
        TrackingSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val navBarScrollState = LocalNuvioNavBarScrollState.current
    var observedOfflineState by remember { mutableStateOf(false) }

    ScreenActivityEffect(scrollToTopRequests) { active ->
        if (!active) return@ScreenActivityEffect
        scrollToTopRequests.collect {
            homeListState.animateScrollToItem(0)
            navBarScrollState?.expand()
        }
    }

    LaunchedEffect(homeListState, navBarScrollState) {
        snapshotFlow {
            (homeListState.firstVisibleItemIndex * 80f) + homeListState.firstVisibleItemScrollOffset.toFloat()
        }.collect { calculatedOffset ->
            navBarScrollState?.updateScrollOffset(AppScreenTab.Home, calculatedOffset)
        }
    }

    ScreenActivityEffect(networkStatusUiState.condition) { active ->
        if (!active) return@ScreenActivityEffect
        when (networkStatusUiState.condition) {
            NetworkCondition.NoInternet,
            NetworkCondition.ServersUnreachable,
            -> {
                observedOfflineState = true
            }

            NetworkCondition.Online -> {
                if (observedOfflineState) {
                    observedOfflineState = false
                    HomeRepository.refresh(AddonRepository.uiState.value.addons.enabledAddons(), force = true)
                }
            }

            NetworkCondition.Unknown,
            NetworkCondition.Checking,
            -> Unit
        }
    }

    val progressProviderOwnsCompletedHistory = remember(effectiveWatchProgressSource) {
        WatchProgressRepository.activeProviderOwnsCompletedHistoryProjection()
    }
    val continueWatchingCutoffEpochMs = remember(
        effectiveWatchProgressSource,
        trackingSettingsUiState.continueWatchingDaysCap,
    ) {
        WatchProgressRepository.activeProviderContinueWatchingCutoffEpochMs(
            daysCap = trackingSettingsUiState.continueWatchingDaysCap,
            nowEpochMs = WatchProgressClock.nowEpochMs(),
        )
    }

    val nextUpWatchedItems = remember(watchedUiState.items, progressProviderOwnsCompletedHistory) {
        if (progressProviderOwnsCompletedHistory) emptyList() else watchedUiState.items
    }

    val effectiveWatchProgressEntries = remember(
        watchProgressUiState.entries,
        watchProgressUiState.hiddenContentIds,
        continueWatchingCutoffEpochMs,
    ) {
        val droppedShows = HashMap<String, Boolean>()
        val visibleProviderEntries = watchProgressUiState.entries.filterNot { entry ->
            entry.parentMetaId in watchProgressUiState.hiddenContentIds ||
                droppedShows.getOrPut(entry.parentMetaId) {
                    WatchProgressRepository.isDroppedShow(entry.parentMetaId)
                }
        }
        filterEntriesForContinueWatchingWindow(
            entries = visibleProviderEntries,
            cutoffEpochMs = continueWatchingCutoffEpochMs,
        )
    }

    val allNextUpSeedCandidates = remember(
        watchProgressUiState.entries,
        watchProgressUiState.hiddenContentIds,
        nextUpWatchedItems,
        progressProviderOwnsCompletedHistory,
        continueWatchingPreferences.upNextFromFurthestEpisode,
    ) {
        buildHomeNextUpSeedCandidates(
            progressEntries = watchProgressUiState.entries,
            watchedItems = nextUpWatchedItems,
            providerOwnsCompletedHistory = progressProviderOwnsCompletedHistory,
            preferFurthestEpisode = continueWatchingPreferences.upNextFromFurthestEpisode,
            nowEpochMs = WatchProgressClock.nowEpochMs(),
            shouldUseProgressSeed = WatchProgressRepository::shouldUseAsNextUpSeed,
            isContentHidden = { contentId ->
                contentId in watchProgressUiState.hiddenContentIds ||
                    WatchProgressRepository.isDroppedShow(contentId)
            },
        )
    }

    val recentNextUpSeedCandidates = remember(
        allNextUpSeedCandidates,
        continueWatchingCutoffEpochMs,
    ) {
        filterHomeNextUpCandidatesForContinueWatchingWindow(
            candidates = allNextUpSeedCandidates,
            cutoffEpochMs = continueWatchingCutoffEpochMs,
        )
    }

    val activeNextUpSeedContentIds = remember(allNextUpSeedCandidates) {
        allNextUpSeedCandidates.mapTo(mutableSetOf()) { candidate -> candidate.content.id }
    }

    val currentNextUpSeedByContentId = remember(allNextUpSeedCandidates) {
        allNextUpSeedCandidates.associate { candidate ->
            candidate.content.id to (candidate.seasonNumber to candidate.episodeNumber)
        }.toMap()
    }

    val visibleContinueWatchingEntries = remember(effectiveWatchProgressEntries) {
        effectiveWatchProgressEntries.continueWatchingEntries(limit = HomeContinueWatchingMaxRecentProgressItems)
    }

    val watchProgressSeedKey = remember(watchProgressUiState.entries) {
        watchProgressUiState.entries.map { entry ->
            Triple(entry.parentMetaId, entry.seasonNumber, entry.episodeNumber)
        }
    }

    ScreenActivityEffect(visibleContinueWatchingEntries) { active ->
        if (!active) return@ScreenActivityEffect
        if (visibleContinueWatchingEntries.any(WatchProgressEntry::isCloudLibraryProgressEntry)) {
            CloudLibraryRepository.ensureLoaded()
        }
    }

    val latestCompletedAtBySeries = remember(allNextUpSeedCandidates) {
        allNextUpSeedCandidates
            .groupBy { candidate -> candidate.content.id }
            .mapValues { (_, candidates) -> candidates.maxOfOrNull { candidate -> candidate.markedAtEpochMs } ?: Long.MIN_VALUE }
    }

    val nextUpSuppressedSeriesIds = remember(visibleContinueWatchingEntries, latestCompletedAtBySeries) {
        visibleContinueWatchingEntries
            .asSequence()
            .filter { entry -> entry.parentMetaType.isSeriesTypeForContinueWatching() }
            .filter { entry ->
                shouldTreatAsActiveInProgressForNextUpSuppression(
                    progress = entry,
                    latestCompletedAt = latestCompletedAtBySeries[entry.parentMetaId],
                )
            }
            .map { entry -> entry.parentMetaId }
            .filter(String::isNotBlank)
            .toSet()
    }

    val completedSeriesCandidates = remember(recentNextUpSeedCandidates, nextUpSuppressedSeriesIds) {
        recentNextUpSeedCandidates.filter { candidate ->
            candidate.content.id !in nextUpSuppressedSeriesIds
        }
    }
    val profileState by ProfileRepository.state.collectAsStateWithLifecycle()
    val activeProfileId = profileState.activeProfile?.profileIndex ?: 1
    val cwCacheGeneration by ContinueWatchingEnrichmentCache.generation.collectAsStateWithLifecycle()
    var hasUserScrolledContinueWatching by remember(activeProfileId) { mutableStateOf(false) }
    var hasUserScrolledUpcoming by remember(activeProfileId) { mutableStateOf(false) }

    LaunchedEffect(activeProfileId, continueWatchingListState) {
        snapshotFlow { continueWatchingListState.isScrollInProgress }.collect { isScrolling ->
            if (isScrolling) hasUserScrolledContinueWatching = true
        }
    }

    LaunchedEffect(activeProfileId, upcomingListState) {
        snapshotFlow { upcomingListState.isScrollInProgress }.collect { isScrolling ->
            if (isScrolling) hasUserScrolledUpcoming = true
        }
    }

    var nextUpItemsBySeries by remember(activeProfileId, effectiveWatchProgressSource) {
        mutableStateOf<Map<String, Pair<Long, ContinueWatchingItem>>>(emptyMap())
    }
    var processedNextUpContentIds by remember(activeProfileId, effectiveWatchProgressSource) {
        mutableStateOf<Set<String>>(emptySet())
    }

    LaunchedEffect(activeProfileId, effectiveWatchProgressSource, cwCacheGeneration) {
        nextUpItemsBySeries = emptyMap()
        processedNextUpContentIds = emptySet()
    }

    var cachedSnapshots by remember(activeProfileId, effectiveWatchProgressSource, cwCacheGeneration) {
        mutableStateOf(
            ContinueWatchingEnrichmentCache.getSnapshots(
                profileId = activeProfileId,
                source = effectiveWatchProgressSource,
            ),
        )
    }
    var cachedProjectionGeneration by remember(activeProfileId, effectiveWatchProgressSource, cwCacheGeneration) {
        mutableStateOf(0)
    }
    ScreenActivityEffect(activeProfileId, effectiveWatchProgressSource, cwCacheGeneration) { active ->
        if (!active) return@ScreenActivityEffect
        cachedSnapshots = ContinueWatchingEnrichmentCache.getSnapshots(
            profileId = activeProfileId,
            source = effectiveWatchProgressSource,
        )
        cachedProjectionGeneration += 1
    }
    val cachedNextUpReleases = remember(cachedSnapshots.first) {
        cachedSnapshots.first.map(::CachedNextUpRelease)
    }
    val shouldValidateMissingNextUpSeeds = remember(
        watchProgressUiState.hasLoadedRemoteProgress,
        watchedUiState.isLoaded,
        watchedUiState.hasLoadedRemoteItems,
        progressProviderOwnsCompletedHistory,
    ) {
        isHomeNextUpSeedSourceLoaded(
            providerOwnsCompletedHistory = progressProviderOwnsCompletedHistory,
            hasLoadedRemoteProgress = watchProgressUiState.hasLoadedRemoteProgress,
            hasLoadedWatchedItems = watchedUiState.isLoaded,
            hasLoadedRemoteWatchedItems = watchedUiState.hasLoadedRemoteItems,
        )
    }
    val cachedNextUpItems = remember(
        cachedNextUpReleases,
        cachedProjectionGeneration,
        continueWatchingPreferences.dismissedNextUpKeys,
        activeNextUpSeedContentIds,
        currentNextUpSeedByContentId,
        progressProviderOwnsCompletedHistory,
        watchProgressUiState.hasLoadedRemoteProgress,
        shouldValidateMissingNextUpSeeds,
        processedNextUpContentIds,
        nextUpItemsBySeries,
        continueWatchingPreferences.showUnairedNextUp,
        watchedUiState.isLoaded,
        watchProgressUiState.hiddenContentIds,
    ) {
        val nowEpochMs = WatchProgressClock.nowEpochMs()
        cachedNextUpReleases.mapNotNull { cachedRelease ->
            val cached = cachedRelease.item
            if (
                shouldValidateMissingNextUpSeeds &&
                cached.contentId !in activeNextUpSeedContentIds
            ) {
                return@mapNotNull null
            }
            val currentSeed = currentNextUpSeedByContentId[cached.contentId]
            if (currentSeed != null) {
                val (currentSeason, currentEpisode) = currentSeed
                if (
                    hasHomeNextUpSeedChangedFromCache(
                        currentSeason = currentSeason,
                        currentEpisode = currentEpisode,
                        cachedSeason = cached.seedSeason,
                        cachedEpisode = cached.seedEpisode,
                    )
                ) {
                    return@mapNotNull null
                }
            }
            if (
                progressProviderOwnsCompletedHistory &&
                watchProgressUiState.hasLoadedRemoteProgress &&
                cached.contentId in processedNextUpContentIds &&
                cached.contentId !in nextUpItemsBySeries.keys
            ) {
                return@mapNotNull null
            }
            if (nextUpDismissKey(cached.contentId, cached.seedSeason, cached.seedEpisode) in continueWatchingPreferences.dismissedNextUpKeys) {
                return@mapNotNull null
            }
            val releaseEpochMs = cachedRelease.epochMs()
            if (
                !cachedNextUpHasAired(cached, nowEpochMs, releaseEpochMs) &&
                !continueWatchingPreferences.showUnairedNextUp
            ) {
                return@mapNotNull null
            }
            if (
                cached.contentId in watchProgressUiState.hiddenContentIds ||
                WatchProgressRepository.isDroppedShow(cached.contentId)
            ) {
                return@mapNotNull null
            }
            val item = cached.toContinueWatchingItem(releaseEpochMs, nowEpochMs)
            val sortTimestamp = if (item.isReleaseAlert) {
                releaseEpochMs ?: cached.lastWatched
            } else {
                cached.lastWatched
            }
            cached.contentId to (sortTimestamp to item)
        }.toMap()
    }
    val cachedInProgressItems = remember(
        cachedSnapshots.second,
        effectiveWatchProgressSource,
        watchProgressUiState.hiddenContentIds,
    ) {
        cachedSnapshots.second.mapNotNull { cached ->
            if (
                cached.contentId in watchProgressUiState.hiddenContentIds ||
                WatchProgressRepository.isDroppedShow(cached.contentId)
            ) {
                return@mapNotNull null
            }
            cached.resolvedProgressKey() to cached.toContinueWatchingItem()
        }.toMap()
    }

    val effectivNextUpItems = remember(
        nextUpItemsBySeries,
        cachedNextUpItems,
        continueWatchingPreferences.dismissedNextUpKeys,
        activeNextUpSeedContentIds,
        currentNextUpSeedByContentId,
        shouldValidateMissingNextUpSeeds,
        processedNextUpContentIds,
    ) {
        val liveNextUpItems = filterNextUpItemsByCurrentSeeds(
            nextUpItemsBySeries = nextUpItemsBySeries,
            activeSeedContentIds = activeNextUpSeedContentIds,
            currentSeedByContentId = currentNextUpSeedByContentId,
            shouldDropItemsWithoutActiveSeed = shouldValidateMissingNextUpSeeds,
        ).filterValues { (_, item) ->
            nextUpDismissKey(
                item.parentMetaId,
                item.nextUpSeedSeasonNumber,
                item.nextUpSeedEpisodeNumber,
            ) !in continueWatchingPreferences.dismissedNextUpKeys
        }
        mergeHomeNextUpItemsWithCache(
            resolvedItems = liveNextUpItems,
            cachedItems = cachedNextUpItems,
            conclusivelyProcessedContentIds = processedNextUpContentIds,
        )
    }

    val cwPosterPattern by remember {
        val repo = com.nuvio.app.core.poster.CustomPosterUrlRepository
        repo.ensureLoaded()
        kotlinx.coroutines.flow.combine(repo.pattern, repo.enabledScreens) { pattern, screens ->
            if (com.nuvio.app.core.poster.CustomPosterScreen.CONTINUE_WATCHING in screens) pattern else ""
        }
    }.collectAsStateWithLifecycle(initialValue = com.nuvio.app.core.poster.CustomPosterUrlRepository.patternForScreen(com.nuvio.app.core.poster.CustomPosterScreen.CONTINUE_WATCHING))

    val allContinueWatchingItems = remember(
        visibleContinueWatchingEntries,
        cachedInProgressItems,
        effectivNextUpItems,
        nextUpSuppressedSeriesIds,
        continueWatchingPreferences.sortMode,
        cloudLibraryUiState,
        cwPosterPattern,
    ) {
        buildHomeContinueWatchingItems(
            visibleEntries = visibleContinueWatchingEntries,
            cachedInProgressByProgressKey = cachedInProgressItems,
            nextUpItemsBySeries = effectivNextUpItems,
            nextUpSuppressedSeriesIds = nextUpSuppressedSeriesIds,
            sortMode = continueWatchingPreferences.sortMode,
            todayIsoDate = CurrentDateProvider.todayIsoDate(),
            cloudLibraryUiState = cloudLibraryUiState,
        ).let { items ->
            items.withCustomPosterUrls(cwPosterPattern)
        }
    }
    val shuffleCandidates = remember(completedSeriesCandidates, continueWatchingPreferences.dismissedNextUpKeys) {
        completedSeriesCandidates.filter { candidate ->
            nextUpDismissKey(candidate.content.id, candidate.seasonNumber, candidate.episodeNumber) !in
                continueWatchingPreferences.dismissedNextUpKeys
        }
    }
    val rawShuffledContinueWatchingItems = rememberShuffleHomeItems(
        activeProfileId, allContinueWatchingItems, shuffleCandidates,
        watchProgressUiState.entries, watchedUiState.watchedKeys, visibleContinueWatchingEntries,
    )
    val shuffledContinueWatchingItems = remember(rawShuffledContinueWatchingItems, cwPosterPattern) {
        rawShuffledContinueWatchingItems.withCustomPosterUrls(cwPosterPattern)
    }
    val (continueWatchingItems, upcomingItems) = remember(
        shuffledContinueWatchingItems,
        continueWatchingPreferences.sortMode,
    ) {
        splitUpcomingItems(
            items = shuffledContinueWatchingItems,
            mode = continueWatchingPreferences.sortMode,
        )
    }
    val hasContinueWatchingRows = continueWatchingItems.isNotEmpty() || upcomingItems.isNotEmpty()
    // The ⌘K palette offers Resume on this same list (Command palette design "Palette · open").
    LaunchedEffect(activeProfileId, continueWatchingItems, continueWatchingPreferences.isVisible) {
        if (isDesktop) {
            HomeContinueWatchingSnapshot.publish(
                activeProfileId,
                if (continueWatchingPreferences.isVisible) continueWatchingItems else emptyList(),
            )
        }
    }

    LaunchedEffect(activeProfileId) {
        hasUserScrolledContinueWatching = false
        hasUserScrolledUpcoming = false
        continueWatchingListState.scrollToItem(0)
        upcomingListState.scrollToItem(0)
    }
    val metaProviderKey = addonSignals.metaProviderKey
    val metaProviderReadinessKey = addonSignals.metaProviderReadinessKey
    var nextUpResolutionRetryAttempt by remember(
        activeProfileId,
        effectiveWatchProgressSource,
        completedSeriesCandidates,
        metaProviderKey,
        metaProviderReadinessKey,
        networkStatusUiState.condition,
        continueWatchingPreferences.showUnairedNextUp,
        continueWatchingPreferences.upNextFromFurthestEpisode,
        continueWatchingPreferences.dismissedNextUpKeys,
        cwCacheGeneration,
    ) {
        mutableStateOf(0)
    }

    ScreenActivityEffect(activeProfileId, collections) { active ->
        if (!active) return@ScreenActivityEffect
        HomeCatalogSettingsRepository.syncCollections(collections)
    }

    val preparedProjectionGeneration = cachedProjectionGeneration
    ScreenActivityEffect(
        preparedProjectionGeneration,
        completedSeriesCandidates,
        metaProviderKey,
        metaProviderReadinessKey,
        networkStatusUiState.condition,
        nextUpResolutionRetryAttempt,
        continueWatchingPreferences.showUnairedNextUp,
        continueWatchingPreferences.upNextFromFurthestEpisode,
        continueWatchingPreferences.dismissedNextUpKeys,
        watchProgressSeedKey,
        visibleContinueWatchingEntries,
        nextUpWatchedItems,
        watchedUiState.isLoaded,
        watchedUiState.hasLoadedRemoteItems,
        watchProgressUiState.hasLoadedRemoteProgress,
        activeProfileId,
        effectiveWatchProgressSource,
        cwCacheGeneration,
    ) { active ->
        if (!active || preparedProjectionGeneration != cachedProjectionGeneration) return@ScreenActivityEffect
        if (
            !isHomeNextUpSeedSourceLoaded(
                providerOwnsCompletedHistory = progressProviderOwnsCompletedHistory,
                hasLoadedRemoteProgress = watchProgressUiState.hasLoadedRemoteProgress,
                hasLoadedWatchedItems = watchedUiState.isLoaded,
                hasLoadedRemoteWatchedItems = watchedUiState.hasLoadedRemoteItems,
            )
        ) {
            return@ScreenActivityEffect
        }

        if (completedSeriesCandidates.isEmpty()) {
            nextUpItemsBySeries = emptyMap()
            processedNextUpContentIds = emptySet()
            saveContinueWatchingSnapshots(
                profileId = activeProfileId,
                source = effectiveWatchProgressSource,
                cacheGeneration = cwCacheGeneration,
                nextUpItemsBySeries = emptyMap(),
                visibleContinueWatchingEntries = visibleContinueWatchingEntries,
                todayIsoDate = CurrentDateProvider.todayIsoDate(),
                seedLastWatchedMap = emptyMap(),
            )
            return@ScreenActivityEffect
        }

        withContext(Dispatchers.Default) {
            val cachedResolvedNextUpItems = completedSeriesCandidates.mapNotNull { candidate ->
                val cached = cachedNextUpItems[candidate.content.id] ?: return@mapNotNull null
                val item = cached.second
                if (
                    item.nextUpSeedSeasonNumber != candidate.seasonNumber ||
                    item.nextUpSeedEpisodeNumber != candidate.episodeNumber
                ) {
                    return@mapNotNull null
                }
                if (!hasUsableHomeNextUpMetadata(item)) {
                    return@mapNotNull null
                }
                candidate.content.id to cached
            }.toMap()
            val candidatesToResolve = completedSeriesCandidates.filter { candidate ->
                candidate.content.id !in cachedResolvedNextUpItems
            }
            val resolutionPlan = planHomeNextUpResolutionCandidates(candidatesToResolve)
            val resolutionCandidates = resolutionPlan.initialCandidates
            val deferredResolutionCandidates = resolutionPlan.deferredCandidates
            val seedLastWatchedMap = completedSeriesCandidates.associate { it.content.id to it.markedAtEpochMs }
            if (candidatesToResolve.isEmpty()) {
                val cachedResults = mergeHomeNextUpItemsWithCache(
                    resolvedItems = cachedResolvedNextUpItems,
                    cachedItems = cachedNextUpItems,
                    conclusivelyProcessedContentIds = cachedResolvedNextUpItems.keys,
                )
                withContext(Dispatchers.Main) {
                    nextUpItemsBySeries = cachedResults
                    processedNextUpContentIds = cachedResolvedNextUpItems.keys
                }
                saveContinueWatchingSnapshots(
                    profileId = activeProfileId,
                    source = effectiveWatchProgressSource,
                    cacheGeneration = cwCacheGeneration,
                    nextUpItemsBySeries = cachedResults,
                    visibleContinueWatchingEntries = visibleContinueWatchingEntries,
                    todayIsoDate = CurrentDateProvider.todayIsoDate(),
                    seedLastWatchedMap = seedLastWatchedMap,
                )
                return@withContext
            }

            val todayIsoDate = CurrentDateProvider.todayIsoDate()
            val semaphore = Semaphore(NEXT_UP_RESOLUTION_CONCURRENCY)
            val freshResults = mutableMapOf<String, Pair<Long, ContinueWatchingItem>>()
            val processedFreshContentIds = mutableSetOf<String>()

            suspend fun resolveCandidatesStreaming(
                candidates: List<CompletedSeriesCandidate>,
            ) {
                if (candidates.isEmpty()) return

                val results = Channel<HomeNextUpCandidateResolution>(Channel.UNLIMITED)
                candidates.forEach { completedEntry ->
                    launch {
                        val attempt = try {
                            semaphore.withPermit {
                                resolveHomeNextUpCandidate(
                                    completedEntry = completedEntry,
                                    watchProgressEntries = watchProgressUiState.entries,
                                    watchedItems = nextUpWatchedItems,
                                    cachedFallbackItem = cachedNextUpItems[completedEntry.content.id]?.second,
                                    todayIsoDate = todayIsoDate,
                                    preferFurthestEpisode = continueWatchingPreferences.upNextFromFurthestEpisode,
                                    showUnairedNextUp = continueWatchingPreferences.showUnairedNextUp,
                                    dismissedNextUpKeys = continueWatchingPreferences.dismissedNextUpKeys,
                                    providerOwnsCompletedHistory = progressProviderOwnsCompletedHistory,
                                )
                            }
                        } catch (error: Throwable) {
                            if (error is CancellationException) throw error
                            HomeNextUpResolutionAttempt.transientFailure()
                        }
                        results.send(
                            HomeNextUpCandidateResolution(
                                candidate = completedEntry,
                                attempt = attempt,
                            ),
                        )
                    }
                }

                var remaining = candidates.size
                var lastPublish = TimeSource.Monotonic.markNow()
                while (remaining > 0) {
                    var shouldPublish = false
                    var resolution: HomeNextUpCandidateResolution? = results.receive()
                    while (resolution != null) {
                        remaining -= 1
                        if (resolution.attempt.isConclusive) {
                            processedFreshContentIds += resolution.candidate.content.id
                            shouldPublish = true
                        }
                        resolution.attempt.resolved?.let { (contentId, item) ->
                            if (cachedResolvedNextUpItems.size + freshResults.size < HomeContinueWatchingMaxRecentProgressItems) {
                                val previous = freshResults.put(contentId, item)
                                if (previous != item) shouldPublish = true
                            }
                        }
                        resolution = if (remaining == 0) {
                            null
                        } else {
                            results.tryReceive().getOrNull()
                                ?: withTimeoutOrNull(NEXT_UP_PUBLISH_INTERVAL - lastPublish.elapsedNow()) {
                                    results.receive()
                                }
                        }
                    }

                    if (shouldPublish) {
                        lastPublish = TimeSource.Monotonic.markNow()
                        val resolvedResults = cachedResolvedNextUpItems + freshResults
                        val conclusiveContentIds = cachedResolvedNextUpItems.keys + processedFreshContentIds
                        val progressiveResults = mergeHomeNextUpItemsWithCache(
                            resolvedItems = resolvedResults,
                            cachedItems = cachedNextUpItems,
                            conclusivelyProcessedContentIds = conclusiveContentIds,
                        )
                        withContext(Dispatchers.Main) {
                            nextUpItemsBySeries = progressiveResults
                            processedNextUpContentIds = conclusiveContentIds
                        }
                        saveContinueWatchingSnapshots(
                            profileId = activeProfileId,
                            source = effectiveWatchProgressSource,
                            cacheGeneration = cwCacheGeneration,
                            nextUpItemsBySeries = progressiveResults,
                            visibleContinueWatchingEntries = visibleContinueWatchingEntries,
                            todayIsoDate = todayIsoDate,
                            seedLastWatchedMap = seedLastWatchedMap,
                        )
                    }
                    yield()
                }
                results.close()
            }

            resolveCandidatesStreaming(candidates = resolutionCandidates)

            val resolvedResults = cachedResolvedNextUpItems + freshResults
            val conclusiveContentIds = cachedResolvedNextUpItems.keys + processedFreshContentIds
            val results = mergeHomeNextUpItemsWithCache(
                resolvedItems = resolvedResults,
                cachedItems = cachedNextUpItems,
                conclusivelyProcessedContentIds = conclusiveContentIds,
            )
            withContext(Dispatchers.Main) {
                nextUpItemsBySeries = results
                processedNextUpContentIds = conclusiveContentIds
            }

            saveContinueWatchingSnapshots(
                profileId = activeProfileId,
                source = effectiveWatchProgressSource,
                cacheGeneration = cwCacheGeneration,
                nextUpItemsBySeries = results,
                visibleContinueWatchingEntries = visibleContinueWatchingEntries,
                todayIsoDate = todayIsoDate,
                seedLastWatchedMap = seedLastWatchedMap,
            )

            if (deferredResolutionCandidates.isNotEmpty()) {
                resolveCandidatesStreaming(
                    candidates = deferredResolutionCandidates,
                )

                val deferredResolvedResults = cachedResolvedNextUpItems + freshResults
                val deferredConclusiveContentIds = cachedResolvedNextUpItems.keys + processedFreshContentIds
                val deferredResults = mergeHomeNextUpItemsWithCache(
                    resolvedItems = deferredResolvedResults,
                    cachedItems = cachedNextUpItems,
                    conclusivelyProcessedContentIds = deferredConclusiveContentIds,
                )
                withContext(Dispatchers.Main) {
                    nextUpItemsBySeries = deferredResults
                    processedNextUpContentIds = deferredConclusiveContentIds
                }
                saveContinueWatchingSnapshots(
                    profileId = activeProfileId,
                    source = effectiveWatchProgressSource,
                    cacheGeneration = cwCacheGeneration,
                    nextUpItemsBySeries = deferredResults,
                    visibleContinueWatchingEntries = visibleContinueWatchingEntries,
                    todayIsoDate = todayIsoDate,
                    seedLastWatchedMap = seedLastWatchedMap,
                )
            }

            val transientContentIds = candidatesToResolve
                .asSequence()
                .map { candidate -> candidate.content.id }
                .filterNot { contentId -> contentId in processedFreshContentIds }
                .toList()
            if (
                transientContentIds.isNotEmpty() &&
                nextUpResolutionRetryAttempt < MAX_NEXT_UP_RESOLUTION_RETRIES &&
                networkStatusUiState.condition == NetworkCondition.Online
            ) {
                val retryDelayMs = NEXT_UP_RESOLUTION_RETRY_BASE_DELAY_MS *
                    (1L shl nextUpResolutionRetryAttempt)
                delay(retryDelayMs)
                withContext(Dispatchers.Main) {
                    nextUpResolutionRetryAttempt += 1
                }
            }
        }
    }

    val seasonalAccount by AuthRepository.state.collectAsStateWithLifecycle()
    val seasonalTmdbSettings by TmdbSettingsRepository.uiState.collectAsStateWithLifecycle()
    var seasonalTheme by remember { mutableStateOf(SeasonalTheme.forDate(CurrentDateProvider.todayIsoDate())) }
    var seasonalSection by remember(activeProfileId, seasonalAccount, collections, seasonalTmdbSettings.language, seasonalTmdbSettings.apiKey) {
        mutableStateOf<HomeCatalogSection?>(null)
    }
    val seasonalCollection = collections.firstOrNull { it.id == com.nuvio.app.features.collection.SeasonalCollection.ID }
    val seasonalEnabled = homeSettingsUiState.items.any { it.key == com.nuvio.app.features.collection.SeasonalCollection.HOME_KEY && it.enabled }
    ScreenActivityEffect(seasonalEnabled, activeProfileId, seasonalAccount, seasonalCollection, addonSignals, seasonalTmdbSettings, networkStatusUiState.condition) { active ->
        if (!active || !seasonalEnabled) return@ScreenActivityEffect
        TmdbSettingsRepository.ensureLoaded()
        while (true) {
            val currentTheme = SeasonalTheme.forDate(CurrentDateProvider.todayIsoDate())
            if (seasonalTheme != currentTheme) { seasonalSection = null; seasonalTheme = currentTheme }
            val folder = com.nuvio.app.features.collection.SeasonalCollection.activeFolder(seasonalCollection, currentTheme)
            if (folder == null || folder.resolvedSources.isEmpty()) seasonalSection = null
            else SeasonalSpotlightRepository.sections(currentTheme, folder).collect { seasonalSection = it }
            delay(60_000)
        }
    }
    val filteredSeasonalSection = seasonalSection?.let { droppedFilter?.visible(it) ?: it }
    val visibleSeasonalSection = filteredSeasonalSection.takeIf { seasonalEnabled &&
        com.nuvio.app.features.collection.SeasonalCollection.activeFolder(seasonalCollection, seasonalTheme) != null }

    val hasActiveAddons = addonSignals.hasActiveAddons
    val serversUiState by remember {
        ServerRepository.ensureLoaded()
        ServerRepository.uiState
    }.collectAsStateWithLifecycle()
    val hasServerLibraries = serversUiState.enabledConnections.any { it.selectedLibraries.isNotEmpty() }
    val addonManifestsLoading = addonSignals.manifestsLoading
    val addonManifestErrorMessage = addonSignals.manifestErrorMessage
    val isResolvingHeroSources = addonManifestsLoading || homeUiState.isLoading
    var firstCatalogReported by remember { mutableStateOf(false) }

    LaunchedEffect(homeUiState.sections.firstOrNull()?.key, onFirstCatalogRendered) {
        if (firstCatalogReported || homeUiState.sections.isEmpty()) return@LaunchedEffect
        firstCatalogReported = true
        onFirstCatalogRendered?.invoke()
    }

    val visibleCollections = remember(collections) {
        collections.filter { it.folders.isNotEmpty() }
    }
    val collectionsMap = remember(visibleCollections) {
        visibleCollections.associateBy { "collection_${it.id}" }
    }
    val sectionsMap = remember(homeUiState.sections) {
        homeUiState.sections.associateBy(HomeCatalogSection::key)
    }
    val enabledHomeItems = remember(homeSettingsUiState.items) {
        homeSettingsUiState.items.filter { it.enabled }
    }
    val keyedEnabledHomeItems = remember(enabledHomeItems) {
        enabledHomeItems.withDuplicateSafeLazyKeys(HomeCatalogSettingsItem::key)
    }
    val resolvedBadgeInputs = remember(activeProfileId, effectiveWatchProgressSource) {
        mutableStateOf<Triple<WatchedUiState, List<WatchProgressEntry>, String>?>(null)
    }
    ScreenActivityEffect(
        activeProfileId,
        effectiveWatchProgressSource,
        watchedUiState,
        watchProgressUiState.entries,
    ) { active ->
        if (!active) return@ScreenActivityEffect
        val inputs = Triple(watchedUiState, watchProgressUiState.entries, CurrentDateProvider.todayIsoDate())
        if (resolvedBadgeInputs.value == inputs) return@ScreenActivityEffect
        if (
            resolveWatchedBadgesBulk(
                watchedItems = watchedUiState.items,
                progressEntries = watchProgressUiState.entries,
                todayIsoDate = inputs.third,
            )
        ) {
            resolvedBadgeInputs.value = inputs
        }
    }
    // The Trakt Calendar row is native, not an addon's: with Trakt connected it fills Home on its own,
    // and it keeps its own empty, error and reconnect messages.
    val hasCalendarRow = homeUiState.sections.any { it.key == com.nuvio.app.features.trakt.TRAKT_CALENDAR_KEY }
    val hasRenderableCollectionRows = remember(enabledHomeItems, collectionsMap) {
        enabledHomeItems.any { item ->
            item.isCollection && item.key != com.nuvio.app.features.collection.SeasonalCollection.HOME_KEY && collectionsMap[item.key] != null
        }
    }
    val hasRenderableHomeRows = homeUiState.sections.isNotEmpty() || hasRenderableCollectionRows || visibleSeasonalSection != null
    val showHeroSlot = shouldShowHomeHeroSlot(
        heroEnabled = homeSettingsUiState.heroEnabled,
        hasHeroItems = homeUiState.heroItems.isNotEmpty(),
        isResolvingHeroSources = isResolvingHeroSources,
        hasRenderableHomeRows = homeUiState.sections.isNotEmpty() || hasRenderableCollectionRows,
    )
    MaintainHomeScrollPosition(
        listState = homeListState,
        profileId = activeProfileId,
        showHeroSlot = showHeroSlot,
    )
    val showHeroSkeleton = showHeroSlot &&
        homeUiState.heroItems.isEmpty() &&
        isResolvingHeroSources
    val isInitialHomeContentLoading = shouldShowInitialHomeLoading(
        hasRenderableHomeRows = hasRenderableHomeRows,
        addonManifestsLoading = addonManifestsLoading,
        homeCatalogLoading = homeUiState.isLoading,
    )

    // Desktop redesign (direction "Editorial"): the rows sit on the shell's ambient backdrop, tabs
    // under the hero filter them, and the first catalog leads as a numbered ranking.
    val backdropController = LocalBackdropFocusController.current.takeIf { isDesktop }
    val homeTab = HomeTabSelection.tab
    // With the top-bar layout the tabs are in the navigation bar, so Home draws no strip of its own.
    val tabsInNavigation = LocalHomeTabsHostedInNavigation.current
    // Movies and Shows show a hero of their own type; For you and My lists share the mixed one.
    val tabHeroItems = if (isDesktop) homeUiState.heroItemsFor(homeTab) else homeUiState.heroItems
    val heroBackdropArt = tabHeroItems.firstOrNull()?.let { it.banner ?: it.poster }
    // Visited tabs stay composed, so only the active screen may steer the shared backdrop. It shows
    // the first hero title and stays put while the carousel rotates.
    ScreenActivityEffect(backdropController, heroBackdropArt) { active ->
        if (active) backdropController?.base = heroBackdropArt
    }
    var heroExpanded by rememberSaveable { mutableStateOf(false) }
    val tabContinueWatchingItems = remember(continueWatchingItems, homeTab) {
        if (isDesktop) continueWatchingItems.filter { it.belongsTo(homeTab) } else continueWatchingItems
    }
    val tabUpcomingItems = remember(upcomingItems, homeTab) {
        if (isDesktop) upcomingItems.filter { it.belongsTo(homeTab) } else upcomingItems
    }
    // Home design "Row header · ⋯" and "Row · reorder": a row is picked up and moved, or hidden,
    // right on Home. Only rows the selected tab shows take part; the rest keep their places.
    val rowReorder = remember { HomeRowReorderState() }
    val rowHide = remember { HomeRowHideState() }
    LaunchedEffect(homeSettingsUiState.items) { rowReorder.settled() }
    val settingsItemsByKey = remember(homeSettingsUiState.items) { homeSettingsUiState.items.associateBy { it.key } }
    // The Seasonal band is a step on the way (↑ / ↓ pass it like a row) but is never picked up itself.
    val seasonalShown = isDesktop && visibleSeasonalSection != null && homeTab.showsSeasonalSpotlight()
    val visibleRowKeys = remember(keyedEnabledHomeItems, collectionsMap, sectionsMap, homeTab, seasonalShown) {
        if (!isDesktop) return@remember emptyList()
        keyedEnabledHomeItems.mapNotNull { keyed ->
            val item = keyed.value
            when {
                item.key == com.nuvio.app.features.collection.SeasonalCollection.HOME_KEY -> item.key.takeIf { seasonalShown }
                item.isCollection -> item.key.takeIf { collectionsMap[item.key] != null && homeTab.showsCollections() }
                else -> sectionsMap[item.key]
                    ?.takeIf { it.belongsTo(homeTab) && (it.items.isNotEmpty() || it.calendarState != null) }
                    ?.let { item.key }
            }
        }
    }
    // A collection pinned to the top stays first; rows move only below it.
    val movableRowKeys = remember(visibleRowKeys, settingsItemsByKey) {
        visibleRowKeys.filter { settingsItemsByKey[it]?.isPinnedToTop != true }
    }
    val displayedHomeItems = rowReorder.arrange(keyedEnabledHomeItems) { it.value.key }
    val rowLazyKeys = remember(keyedEnabledHomeItems, seasonalTheme) {
        keyedEnabledHomeItems.associate { it.value.key to it.lazyKey } +
            (com.nuvio.app.features.collection.SeasonalCollection.HOME_KEY to "seasonal_spotlight_${seasonalTheme.id}")
    }
    val rowKeysByLazyKey = remember(keyedEnabledHomeItems) { keyedEnabledHomeItems.associate { it.lazyKey to it.value.key } }
    // Switching tab or leaving Home saves a move in progress.
    LaunchedEffect(homeTab) { rowReorder.finish(save = true) }
    ScreenActivityEffect(rowReorder) { active -> if (!active) rowReorder.finish(save = true) }
    DisposableEffect(rowReorder) { onDispose { rowReorder.finish(save = true) } }
    HomeRowReorderEffects(rowReorder, homeListState, rowLazyKeys::get, enabled = isDesktop)
    val rowDragState = rememberReorderableLazyListState(homeListState) { _, to ->
        rowKeysByLazyKey[to.key]?.let(rowReorder::moveOnto)
    }
    // The board's resize flag: rows under it drop their placement animation while it grows or shrinks.
    val heroResize = rememberHeroResizeState()
    // Rows slide only while a row is being moved, and a moment after so a cancel or the saved order
    // settles smoothly. A tab switch ends a move and changes rows at once.
    var reorderPlacement by remember { mutableStateOf(false) }
    LaunchedEffect(rowReorder.active) {
        if (rowReorder.active) {
            reorderPlacement = true
        } else if (reorderPlacement) {
            delay(HOME_REORDER_SETTLE_MILLIS)
            reorderPlacement = false
        }
    }
    LaunchedEffect(homeTab) { reorderPlacement = rowReorder.active }
    val homeTabsIndex = 0
    val homeTabsPinned by remember(homeListState, homeTabsIndex) {
        derivedStateOf {
            homeListState.firstVisibleItemIndex > homeTabsIndex ||
                (homeListState.firstVisibleItemIndex == homeTabsIndex && homeListState.firstVisibleItemScrollOffset > 0)
        }
    }
    // Same surface as the top bar and every other pinned band (Settings → Layout → Top bar background).
    val topBarBackground by ThemeSettingsRepository.topBarBackground.collectAsStateWithLifecycle()
    val homeTabsColor by animateColorAsState(
        targetValue = when {
            backdropController == null -> if (homeTabsPinned) MaterialTheme.colorScheme.background else Color.Transparent
            else -> topBarSurfaceColor(topBarBackground, homeTabsPinned, backdropController.tint)
        },
        animationSpec = tween(220),
        label = "home_tabs_pinned",
    )
    val homeTabsTopInset = 0.dp
    ScrollToTabsOnHomeTabChange(homeTab, homeListState, homeTabsIndex)
    com.nuvio.app.core.ui.KeepScrollAnchorOnRebuild(homeListState)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val homeSectionPadding = homeSectionHorizontalPaddingForWidth(maxWidth.value)
        val posterCardStyle = rememberPosterCardStyleUiState()
        val homeCatalogPreviewLimit = if (isDesktop) {
            homeCatalogPreviewLimitForWidth(
                maxWidthDp = maxWidth.value,
                sectionPadding = homeSectionPadding,
                basePosterWidthDp = posterCardStyle.widthDp,
                useLandscapeMode = posterCardStyle.catalogLandscapeModeEnabled,
            )
        } else {
            HOME_CATALOG_PREVIEW_LIMIT
        }
        val rowStyles = if (isDesktop) homeSettingsUiState.rowStyles else emptyMap()
        val continueWatchingLayout = rememberContinueWatchingLayout(maxWidth.value, posterCardStyle)
        val nativeBottomNavigationOverlayHeight =
            if (LocalNuvioBottomNavigationOverlayPadding.current > 0.dp) {
                nuvioSafeBottomPadding()
            } else {
                0.dp
            }
        val mobileHeroBelowSectionHeightHint = remember(
            maxWidth.value,
            continueWatchingPreferences.isVisible,
            continueWatchingPreferences.style,
            hasContinueWatchingRows,
            continueWatchingLayout,
            posterCardStyle.widthDp,
            nativeBottomNavigationOverlayHeight,
        ) {
            if (
                maxWidth.value < 600f &&
                continueWatchingPreferences.isVisible &&
                hasContinueWatchingRows
            ) {
                continueWatchingHeroViewportReserveHeight(
                    style = continueWatchingPreferences.style,
                    layout = continueWatchingLayout,
                    basePosterWidthDp = posterCardStyle.widthDp,
                ) + nativeBottomNavigationOverlayHeight
            } else {
                null
            }
        }

        val heroStretchState = rememberHeroStretchState(homeListState)
        val heroStretchModifier = if (showHeroSlot && !isDesktop) {
            Modifier.nestedScroll(heroStretchState.nestedScrollConnection)
        } else {
            Modifier
        }

        val effectiveTopPadding = if (isDesktop && tabsInNavigation) {
            topChromePadding ?: 0.dp
        } else if (showHeroSlot || isDesktop) {
            0.dp
        } else {
            topChromePadding
        }

        // A tab switch shows the new tab's rows at once, with no fade or slide (the user's 2026-12-08
        // decision). Only a row moved with the ⋯ menu's ↑ / ↓ slides into place, and never while the
        // hero resizes: rows then follow it exactly (HeroResizeState). Rows are deliberately not blur
        // sources for the pinned tabs: a haze source per Home row nearly doubled render time, so the
        // bar uses an opaque dim.
        val homeItemAnimation = homeRowAnimation(isDesktop, reorderPlacement, heroResize)
        // While a row is picked up everything else dims, and a click on it ends the move (and saves).
        val reorderDimModifier = rememberRowReorderDim(rowReorder)
        val homeItemModifier: LazyItemScope.() -> Modifier = { homeItemAnimation().then(reorderDimModifier) }
        val screenMaxHeight = maxHeight
        // The board: featured title beside Resume and Up next (Home design "For you · first screen").
        // Resume is the latest title partway through, Up next what starts fresh. The row below carries on
        // from the Resume tile with the rest of the titles partway through.
        // Expanding the featured tile gives it the whole board and most of the window for its trailer.
        // Rows below (Continue Watching first) move with the board on every frame of this; their
        // placement animation is off while it runs (HomeHeroResizeUiTest).
        val boardHeight by animateHeroHeight(
            target = homeBoardHeroHeight(screenMaxHeight, heroExpanded),
            state = heroResize,
            label = "home_board_height",
        )
        val boardHasSideColumn = isDesktop && showHeroSlot && maxWidth >= HomeBoardSideColumnMinWidth
        val savedFilms = remember(homeTab, boardHasSideColumn, libraryUiState, tabContinueWatchingItems, watchedUiState.watchedKeys) {
            // Films have no next episode: Up next's films come from your library's Save list, 5 on
            // Movies, 3 after the episodes on For you (Home design "For you · first screen").
            val limit = when (homeTab) {
                HomeTab.Movies -> HOME_MOVIES_UP_NEXT_FILMS
                HomeTab.ForYou -> HOME_FOR_YOU_UP_NEXT_FILMS
                else -> 0
            }
            if (limit == 0 || !boardHasSideColumn) emptyList()
            else homeSavedFilms(
                saveList = LibraryRepository.saveList(),
                continueWatching = tabContinueWatchingItems,
                watchedKeys = watchedUiState.watchedKeys,
                todayIsoDate = CurrentDateProvider.todayIsoDate(),
                limit = limit,
            )
        }
        val boardSide = remember(tabContinueWatchingItems, boardHasSideColumn, continueWatchingPreferences.isVisible, savedFilms) {
            homeBoardSide(
                items = if (continueWatchingPreferences.isVisible) tabContinueWatchingItems else emptyList(),
                hasSideColumn = boardHasSideColumn,
            ).copy(savedFilms = savedFilms)
        }
        val rowContinueWatchingItems = remember(continueWatchingItems, tabContinueWatchingItems, boardSide) {
            // Desktop: the row shows titles partway through only; next episodes and new seasons are the board's Up next.
            if (isDesktop) homeContinueWatchingRowItems(tabContinueWatchingItems, boardSide) else continueWatchingItems
        }
        val rowUpcomingItems = if (isDesktop) tabUpcomingItems else upcomingItems
        // When the board's set changes, a title can move from the board to the head of the row. A lazy
        // row keeps its first visible item in place, which would leave the newcomer scrolled off to
        // the left, so a row still resting at its start is put back at its start.
        val rowLeadKey = rowContinueWatchingItems.firstOrNull()?.let(::continueWatchingItemKey)
        val lastRowLeadKey = remember { arrayOfNulls<String>(1) }
        if (isDesktop && lastRowLeadKey[0] != rowLeadKey) {
            if (lastRowLeadKey[0] != null && continueWatchingListState.firstVisibleItemIndex <= 1 &&
                !continueWatchingListState.isScrollInProgress
            ) {
                continueWatchingListState.requestScrollToItem(0)
            }
            lastRowLeadKey[0] = rowLeadKey
        }
        RedesignTypography(enabled = isDesktop) {
        CompositionLocalProvider(
            LocalNuvioShelfHeaderStyle provides if (isDesktop) NuvioShelfHeaderStyle.Editorial else NuvioShelfHeaderStyle.Standard,
            LocalHomeHeroHeightCap provides if (isDesktop) boardHeight else null,
            // While a row is picked up, hovering posters does nothing (the row is being moved, not browsed).
            LocalPosterHoverSuspended provides rowReorder.active,
        ) {
        NuvioScreen(
            modifier = Modifier.fillMaxSize().then(heroStretchModifier)
                .navTransitionLayer(NavLayer.Content, NavSide.Underneath),
            horizontalPadding = 0.dp,
            topPadding = effectiveTopPadding,
            listState = homeListState,
            drawBackground = backdropController == null,
        ) {
            if (isDesktop && !tabsInNavigation) {
                stickyHeader(key = "home_tabs", contentType = "tabs") {
                    HomeTabsBar(
                        selected = homeTab,
                        onSelect = { HomeTabSelection.select(it) },
                        pinnedColor = homeTabsColor,
                        horizontalPadding = homeSectionPadding,
                        topInset = homeTabsTopInset,
                    )
                }
            }
            if (showHeroSlot) {
                item(key = "home_hero", contentType = "hero") {
                    val featured: @Composable () -> Unit = {
                    Crossfade(
                        targetState = showHeroSkeleton,
                        modifier = if (isDesktop) Modifier else Modifier.nuvioHorizontalScrollBleed(LocalVerticalBarPadding.current),
                        animationSpec = tween(320),
                        label = "HomeHeroLoading",
                    ) { isLoading ->
                        when {
                            isLoading -> HomeSkeletonHero(
                                modifier = Modifier,
                                viewportHeight = maxHeight,
                                mobileBelowSectionHeightHint = mobileHeroBelowSectionHeightHint,
                                sectionPadding = if (isDesktop) HOME_BOARD_FEATURED_PADDING else null,
                            )

                            // A tab with its own hero swaps the carousel at once, starting on its first
                            // title (no crossfade between tabs, the user's 2026-12-08 decision).
                            homeUiState.heroItems.isNotEmpty() -> key(homeTab) {
                            val homeHeroState = rememberHomeHeroState(tabHeroItems)
                            HomeHeroSection(
                                items = homeHeroState.items,
                                modifier = Modifier,
                                viewportHeight = maxHeight,
                                mobileBelowSectionHeightHint = mobileHeroBelowSectionHeightHint,
                                sectionPadding = if (isDesktop) HOME_BOARD_FEATURED_PADDING else null,
                                listState = homeListState.takeIf { !isDesktop },
                                stretchPx = { if (isDesktop) 0f else heroStretchState.stretchPx },
                                showImdbRating = homeHeroState.showImdbRating,
                                showMdbListRatings = homeHeroState.showMdbListRatings,
                                onItemClick = onPosterClick,
                                expanded = isDesktop && heroExpanded,
                                onToggleExpanded = if (isDesktop) ({ heroExpanded = !heroExpanded }) else null,
                            )
                            }

                            else -> HomeHeroReservedSpace(
                                modifier = Modifier,
                                viewportHeight = maxHeight,
                                mobileBelowSectionHeightHint = mobileHeroBelowSectionHeightHint,
                            )
                        }
                    }
                    }
                    if (isDesktop) {
                        HomeBoard(
                            height = boardHeight,
                            expanded = heroExpanded,
                            side = boardSide,
                            onResumeClick = onContinueWatchingClick,
                            onResumeLongPress = onContinueWatchingLongPress,
                            onResumeDetails = onContinueWatchingDetails,
                            onSavedFilmClick = onSavedFilmClick,
                            onSavedFilmLongPress = onSavedFilmLongPress,
                            upNextKey = homeTab,
                            modifier = Modifier.padding(horizontal = homeSectionPadding).padding(top = 4.dp, bottom = 18.dp)
                                .then(reorderDimModifier),
                            sideLoading = showHeroSkeleton && boardHasSideColumn && continueWatchingPreferences.isVisible,
                            featured = featured,
                        )
                    } else {
                        featured()
                    }
                }
            }

            when {
                isInitialHomeContentLoading -> {
                    homeContinueWatchingSections(
                        preferences = continueWatchingPreferences,
                        continueWatchingItems = rowContinueWatchingItems,
                        upcomingItems = rowUpcomingItems,
                        dataSourceKey = effectiveWatchProgressSource,
                        sectionPadding = homeSectionPadding,
                        layout = continueWatchingLayout,
                        continueWatchingListState = continueWatchingListState,
                        upcomingListState = upcomingListState,
                        onItemClick = onContinueWatchingClick,
                        onItemLongPress = onContinueWatchingLongPress,
                        disintegrationRequest = continueWatchingDisintegrationRequest,
                    )
                    items(
                        count = 3,
                        key = { "home_skeleton_$it" },
                        contentType = { "skeleton" },
                    ) {
                        HomeSkeletonRow(
                            modifier = homeItemModifier().padding(bottom = 12.dp),
                            horizontalPadding = if (isDesktop) homeSectionPadding else 16.dp,
                        )
                    }
                }

                // A seasonal spotlight with no titles doesn't count: with no sources Home asks for one
                // (Home design "For you · empty") instead of showing a band that reads "No titles available".
                !hasActiveAddons && !hasServerLibraries && !hasRenderableCollectionRows && !hasCalendarRow &&
                    visibleSeasonalSection?.items.isNullOrEmpty() -> {
                    homeContinueWatchingSections(
                        preferences = continueWatchingPreferences,
                        continueWatchingItems = rowContinueWatchingItems,
                        upcomingItems = rowUpcomingItems,
                        dataSourceKey = effectiveWatchProgressSource,
                        sectionPadding = homeSectionPadding,
                        layout = continueWatchingLayout,
                        continueWatchingListState = continueWatchingListState,
                        upcomingListState = upcomingListState,
                        onItemClick = onContinueWatchingClick,
                        onItemLongPress = onContinueWatchingLongPress,
                        disintegrationRequest = continueWatchingDisintegrationRequest,
                    )
                    item(key = "home_empty", contentType = "empty") {
                        val retryAddons = {
                            NetworkStatusRepository.requestRefresh(force = true)
                            AddonRepository.refreshAll()
                        }
                        HomeStateCard(
                            kind = when {
                                networkStatusUiState.isOfflineLike && addonManifestErrorMessage != null -> HomeStateKind.Offline
                                addonManifestErrorMessage != null -> HomeStateKind.LoadFailed
                                else -> HomeStateKind.NoSources
                            },
                            horizontalPadding = if (isDesktop) homeSectionPadding else 16.dp,
                            modifier = homeItemModifier().then(homeStateAreaModifier()),
                            errorMessage = addonManifestErrorMessage,
                            offlineCondition = networkStatusUiState.condition,
                            onRetry = retryAddons,
                            onOpenAddons = onOpenAddons,
                        )
                    }
                }

                homeUiState.sections.isEmpty() && homeUiState.heroItems.isEmpty() &&
                    (!continueWatchingPreferences.isVisible || !hasContinueWatchingRows) &&
                    !hasRenderableCollectionRows && visibleSeasonalSection == null -> {
                    item(key = "home_empty", contentType = "empty") {
                        val loadFailed = !homeUiState.errorMessage.isNullOrBlank()
                        HomeStateCard(
                            kind = when {
                                networkStatusUiState.isOfflineLike && loadFailed -> HomeStateKind.Offline
                                loadFailed -> HomeStateKind.LoadFailed
                                else -> HomeStateKind.NoRows
                            },
                            horizontalPadding = if (isDesktop) homeSectionPadding else 16.dp,
                            modifier = homeItemModifier().then(homeStateAreaModifier()),
                            errorMessage = homeUiState.errorMessage,
                            offlineCondition = networkStatusUiState.condition,
                            onRetry = {
                                NetworkStatusRepository.requestRefresh(force = true)
                                HomeRepository.refresh(AddonRepository.uiState.value.addons.enabledAddons(), force = true)
                            },
                            onOpenAddons = onOpenAddons,
                        )
                    }
                }

                else -> {
                    var renderedRows = 0
                    if (continueWatchingPreferences.isVisible) {
                        if (!boardSide.isEmpty || rowContinueWatchingItems.isNotEmpty()) renderedRows++
                        if (rowUpcomingItems.isNotEmpty()) renderedRows++
                    }
                    homeContinueWatchingSections(
                        itemModifier = homeItemModifier,
                        preferences = continueWatchingPreferences,
                        continueWatchingItems = rowContinueWatchingItems,
                        upcomingItems = rowUpcomingItems,
                        dataSourceKey = effectiveWatchProgressSource,
                        sectionPadding = homeSectionPadding,
                        layout = continueWatchingLayout,
                        continueWatchingListState = continueWatchingListState,
                        upcomingListState = upcomingListState,
                        onItemClick = onContinueWatchingClick,
                        onItemLongPress = onContinueWatchingLongPress,
                        disintegrationRequest = continueWatchingDisintegrationRequest,
                    )

                    displayedHomeItems.forEach { keyedSettingsItem ->
                        val settingsItem = keyedSettingsItem.value
                        if (settingsItem.key == com.nuvio.app.features.collection.SeasonalCollection.HOME_KEY) {
                            visibleSeasonalSection?.takeIf { !isDesktop || homeTab.showsSeasonalSpotlight() }?.let { section ->
                                renderedRows++
                                item(key = "seasonal_spotlight_${seasonalTheme.id}", contentType = "seasonal") {
                                    Box(homeItemModifier()) {
                                    SeasonalSpotlightSection(
                                        theme = seasonalTheme,
                                        artworkFolder = com.nuvio.app.features.collection.SeasonalCollection.activeFolder(seasonalCollection, seasonalTheme),
                                        section = section,
                                        sectionPadding = homeSectionPadding,
                                        modifier = Modifier.padding(top = 12.dp, bottom = 24.dp),
                                        watchedKeys = watchedUiState.watchedKeys,
                                        fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                                        onExplore = onCatalogClick?.let { { it(section) } },
                                        onPosterClick = onPosterClick,
                                        onPosterLongClick = onPosterLongClick,
                                    )
                                    }
                                }
                            }

                        } else if (settingsItem.isCollection) {
                            val collection = collectionsMap[settingsItem.key]
                            if (collection != null && (!isDesktop || homeTab.showsCollections())) {
                                renderedRows++
                                item(key = keyedSettingsItem.lazyKey, contentType = "collection") {
                                    val collectionRow: @Composable (Modifier) -> Unit = { rowModifier ->
                                        HomeCollectionRowSection(
                                            collection = collection,
                                            rowStyleKey = settingsItem.key.takeIf { isDesktop },
                                            rowStyle = rowStyles[settingsItem.key] ?: HomeRowStyle.Automatic,
                                            modifier = rowModifier.padding(bottom = 12.dp),
                                            sectionPadding = homeSectionPadding,
                                            animateGifs = animateCollectionGifs,
                                            onFolderClick = onFolderClick,
                                        )
                                    }
                                    if (isDesktop) {
                                        HomeReorderableRow(
                                            dragState = rowDragState,
                                            lazyKey = keyedSettingsItem.lazyKey,
                                            settingsKey = settingsItem.key,
                                            title = collection.title,
                                            reorder = rowReorder,
                                            hide = rowHide,
                                            movableKeys = movableRowKeys,
                                            rowStyle = (rowStyles[settingsItem.key] ?: HomeRowStyle.Automatic)
                                                .takeIf { supportsHomeRowStyle(settingsItem.key) },
                                            sidePadding = homeSectionPadding,
                                            animation = homeItemAnimation(),
                                            dimModifier = reorderDimModifier,
                                        ) { collectionRow(Modifier) }
                                    } else {
                                        collectionRow(homeItemModifier())
                                    }
                                }
                            }
                        } else {
                            val section = sectionsMap[settingsItem.key]
                            if (section != null && isDesktop && !section.belongsTo(homeTab)) {
                                // Filtered out by the selected tab.
                            } else if (
                                (section != null && (section.items.isNotEmpty() || section.calendarState != null)) ||
                                (homeUiState.isLoading && !settingsItem.key.contains("airing-next", ignoreCase = true))
                            ) {
                                if (section != null && (section.items.isNotEmpty() || section.calendarState != null)) renderedRows++
                                item(key = keyedSettingsItem.lazyKey, contentType = "catalog") {
                                    // A pending row is its placeholder until the catalog arrives, then crossfades
                                    // into it in the same slot (Home design "For you · loading").
                                    val loadedSection = sectionsMap[settingsItem.key]
                                        ?.takeIf { it.items.isNotEmpty() || it.calendarState != null }
                                    val catalogRow: @Composable (Modifier) -> Unit = { rowModifier ->
                                    Crossfade(
                                        targetState = loadedSection != null,
                                        modifier = rowModifier,
                                        animationSpec = tween(320),
                                        label = "home_row_loading",
                                    ) { loaded ->
                                    val section = loadedSection?.takeIf { loaded } ?: run {
                                        HomeSkeletonRow(modifier = Modifier.padding(bottom = 12.dp), horizontalPadding = homeSectionPadding)
                                        return@Crossfade
                                    }
                                    HomeCatalogRowSection(
                                        section = section,
                                        eyebrow = section.addonName.takeIf { isDesktop },
                                        leadCard = isDesktop,
                                        rowStyle = if (section.calendarState == null) rowStyles[section.key] ?: HomeRowStyle.Automatic else HomeRowStyle.Automatic,
                                        entries = if (isDesktop) {
                                            // The row is lazy, so desktop can expose the fetched catalog without
                                            // composing every poster up front. Mobile keeps its compact preview.
                                            section.items
                                        } else {
                                            section.items.take(homeCatalogPreviewLimit)
                                        },
                                        modifier = Modifier.padding(bottom = 12.dp),
                                        sectionPadding = homeSectionPadding,
                                        onViewAllClick = if (section.canOpenCatalog(homeCatalogPreviewLimit)) {
                                            onCatalogClick?.let { { it(section) } }
                                        } else {
                                            null
                                        },
                                        watchedKeys = watchedUiState.watchedKeys,
                                        fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                                        onPosterClick = onPosterClick,
                                        onPosterLongClick = onCatalogPosterLongClick
                                            ?.takeIf { isDesktop && section.calendarState == null && supportsHomeRowStyle(section.key) }
                                            ?.let { open -> { item -> open(section.key, item) } }
                                            ?: onPosterLongClick,
                                    )
                                    }
                                    }
                                    if (isDesktop) {
                                        HomeReorderableRow(
                                            dragState = rowDragState,
                                            lazyKey = keyedSettingsItem.lazyKey,
                                            settingsKey = settingsItem.key,
                                            title = loadedSection?.title ?: settingsItem.displayTitle,
                                            reorder = rowReorder,
                                            hide = rowHide,
                                            movableKeys = movableRowKeys,
                                            rowStyle = (rowStyles[settingsItem.key] ?: HomeRowStyle.Automatic).takeIf {
                                                loadedSection?.calendarState == null && supportsHomeRowStyle(settingsItem.key)
                                            },
                                            sidePadding = homeSectionPadding,
                                            animation = homeItemAnimation(),
                                            dimModifier = reorderDimModifier,
                                        ) { catalogRow(Modifier) }
                                    } else {
                                        catalogRow(homeItemModifier())
                                    }
                                }
                            }
                        }
                    }
                    if (isDesktop && rowReorder.active) {
                        // Room under the last row while one is picked up, so even the last row can sit centred.
                        item(key = "home_reorder_tail", contentType = "spacer") {
                            Spacer(Modifier.height(screenMaxHeight / 2))
                        }
                    }
                    if (isDesktop && renderedRows == 0) {
                        item(key = "home_tab_empty", contentType = "empty") {
                            HomeStateCard(
                                kind = HomeStateKind.TabEmpty,
                                horizontalPadding = homeSectionPadding,
                                modifier = homeItemModifier().padding(top = 24.dp, bottom = 48.dp),
                            )
                        }
                    }
                }
            }
        }
        if (isDesktop) {
            HomeRowBottomPill(
                reorder = rowReorder,
                hide = rowHide,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp),
            )
        }
        }
        }
    }
}

/** Home's empty / error / offline card sits centred in the space the rows would take (Home design). */
/**
 * A catalog or collection row on desktop Home: its header carries the row menu (⋯), and while it is
 * the row being moved it lifts and its header becomes the drag handle with ↑ ↓ Done. Other rows dim.
 */
@Composable
internal fun LazyItemScope.HomeReorderableRow(
    dragState: ReorderableLazyListState,
    lazyKey: Any,
    settingsKey: String,
    title: String,
    reorder: HomeRowReorderState,
    hide: HomeRowHideState,
    movableKeys: List<String>,
    rowStyle: HomeRowStyle?,
    sidePadding: Dp,
    animation: Modifier,
    dimModifier: Modifier,
    styleBinding: com.nuvio.app.features.home.components.RowStyleBinding? = null,
    hideLabel: String? = null,
    canHide: Boolean = true,
    /** False for a row that is a step others move past but isn't picked up itself. */
    reorderable: Boolean = true,
    content: @Composable () -> Unit,
) {
    val moving = reorder.movingKey == settingsKey
    ReorderableItem(
        state = dragState,
        key = lazyKey,
        modifier = if (moving) Modifier.zIndex(1f) else Modifier,
        enabled = reorder.active && settingsKey in movableKeys,
        animateItemModifier = animation,
    ) {
        val header = homeRowHeader(
            key = settingsKey,
            title = title,
            reorder = reorder,
            hide = hide,
            canReorder = reorderable && settingsKey in movableKeys && movableKeys.size > 1,
            rowStyle = rowStyle,
            onReorder = { reorder.start(settingsKey, movableKeys) },
            dragHandle = if (moving) Modifier.draggableHandle() else Modifier,
            styleBinding = styleBinding,
            hideLabel = hideLabel,
            canHide = canHide,
        )
        CompositionLocalProvider(LocalHomeRowHeader provides header) {
            HomeRowLift(lifted = moving, sidePadding = sidePadding, modifier = if (moving) Modifier else dimModifier) {
                content()
            }
        }
    }
}

private fun LazyItemScope.homeStateAreaModifier(): Modifier =
    if (isDesktop) Modifier.fillParentMaxHeight(0.8f) else Modifier

/**
 * Home's row item modifier. Desktop: no fade, and no slide on a tab switch (user, 2026-12-08); a
 * row slides only while [reorderMoving] (the ⋯ menu's ↑ / ↓ move), and never while the hero
 * resizes, so rows follow the board exactly ([HeroResizeState], HomeHeroResizeUiTest).
 */
internal fun homeRowAnimation(
    desktop: Boolean,
    reorderMoving: Boolean,
    heroResize: com.nuvio.app.features.home.components.HeroResizeState,
): LazyItemScope.() -> Modifier = {
    if (desktop && reorderMoving) {
        Modifier.animateItem(fadeInSpec = null, placementSpec = heroResize.placementSpec(), fadeOutSpec = null)
    } else {
        Modifier
    }
}

/** How long rows keep sliding after a ⋯ menu move ends, so the dropped or cancelled order settles. */
private const val HOME_REORDER_SETTLE_MILLIS = 400L

/** Desktop redesign: the board takes this share of the window so the first row shows without scrolling. */
private const val HOME_BOARD_VIEWPORT_FRACTION = 0.56f

/** What an expanded board leaves of the window for the tabs above it and a hint of the row below. */
internal val HOME_BOARD_EXPANDED_MARGIN = 150.dp

/**
 * The featured hero's height on Home's board, collapsed or expanded. Service and tag pages use the
 * same heights, so their hero starts at My lists' size and expanding grows it as clearly as on Home
 * (from 640 dp, expanding added only a few pixels).
 */
internal fun homeBoardHeroHeight(screenHeight: Dp, expanded: Boolean): Dp {
    val collapsed = (screenHeight * HOME_BOARD_VIEWPORT_FRACTION).coerceIn(430.dp, 540.dp)
    return if (expanded) (screenHeight - HOME_BOARD_EXPANDED_MARGIN).coerceAtLeast(collapsed) else collapsed
}

/** Inner padding of the hero's text inside the board's featured tile. */
private val HOME_BOARD_FEATURED_PADDING = 26.dp

private fun LazyListScope.homeContinueWatchingSections(
    itemModifier: LazyItemScope.() -> Modifier = { Modifier },
    preferences: ContinueWatchingPreferencesUiState,
    continueWatchingItems: List<ContinueWatchingItem>,
    upcomingItems: List<ContinueWatchingItem>,
    dataSourceKey: WatchProgressSource,
    sectionPadding: Dp,
    layout: ContinueWatchingLayout,
    continueWatchingListState: LazyListState,
    upcomingListState: LazyListState,
    onItemClick: ((ContinueWatchingItem) -> Unit)?,
    onItemLongPress: ((ContinueWatchingItem) -> Unit)?,
    disintegrationRequest: DisintegrationRequest<String>?,
) {
    if (!preferences.isVisible) return

    if (continueWatchingItems.isNotEmpty()) {
        item(key = HOME_CONTINUE_WATCHING_SECTION_KEY, contentType = "continue_watching") {
            HomeContinueWatchingSection(
                items = continueWatchingItems,
                dataSourceKey = dataSourceKey,
                style = preferences.style,
                useEpisodeThumbnails = preferences.useEpisodeThumbnails,
                blurNextUp = preferences.blurNextUp,
                modifier = itemModifier().padding(bottom = 12.dp),
                sectionPadding = sectionPadding,
                layout = layout,
                listState = continueWatchingListState,
                onItemClick = onItemClick,
                onItemLongPress = onItemLongPress,
                disintegrationRequest = disintegrationRequest,
            )
        }
    }

    if (upcomingItems.isNotEmpty()) {
        item(key = HOME_UPCOMING_SECTION_KEY, contentType = "continue_watching") {
            HomeContinueWatchingSection(
                items = upcomingItems,
                dataSourceKey = dataSourceKey,
                style = preferences.style,
                useEpisodeThumbnails = preferences.useEpisodeThumbnails,
                blurNextUp = preferences.blurNextUp,
                modifier = itemModifier().padding(bottom = 12.dp),
                title = stringResource(Res.string.upcoming_section_title),
                sectionPadding = sectionPadding,
                layout = layout,
                listState = upcomingListState,
                onItemClick = onItemClick,
                onItemLongPress = onItemLongPress,
                disintegrationRequest = disintegrationRequest,
            )
        }
    }
}

private const val HOME_CATALOG_PREVIEW_LIMIT = 18
private const val HOME_CONTINUE_WATCHING_SECTION_KEY = "home_continue_watching"
private const val HOME_UPCOMING_SECTION_KEY = "home_upcoming"
internal const val HomeContinueWatchingMaxRecentProgressItems = com.nuvio.app.features.watchprogress.ContinueWatchingDisplayLimit
internal const val HomeNextUpInitialResolutionLimit = 32
private const val NEXT_UP_RESOLUTION_CONCURRENCY = 4
private val NEXT_UP_PUBLISH_INTERVAL = 400.milliseconds
private const val MAX_NEXT_UP_RESOLUTION_RETRIES = 3
private const val NEXT_UP_RESOLUTION_RETRY_BASE_DELAY_MS = 1_500L

internal data class HomeNextUpResolutionPlan(
    val initialCandidates: List<CompletedSeriesCandidate>,
    val deferredCandidates: List<CompletedSeriesCandidate>,
)

internal fun planHomeNextUpResolutionCandidates(
    candidates: List<CompletedSeriesCandidate>,
): HomeNextUpResolutionPlan =
    HomeNextUpResolutionPlan(
        initialCandidates = candidates.take(HomeNextUpInitialResolutionLimit),
        deferredCandidates = candidates.drop(HomeNextUpInitialResolutionLimit),
    )

internal fun filterEntriesForContinueWatchingWindow(
    entries: List<WatchProgressEntry>,
    cutoffEpochMs: Long?,
): List<WatchProgressEntry> = cutoffEpochMs
    ?.let { cutoff -> entries.filter { entry -> entry.lastUpdatedEpochMs >= cutoff } }
    ?: entries

internal fun filterHomeNextUpCandidatesForContinueWatchingWindow(
    candidates: List<CompletedSeriesCandidate>,
    cutoffEpochMs: Long?,
): List<CompletedSeriesCandidate> = cutoffEpochMs
    ?.let { cutoff -> candidates.filter { candidate -> candidate.markedAtEpochMs >= cutoff } }
    ?: candidates

internal fun buildHomeNextUpSeedCandidates(
    progressEntries: List<WatchProgressEntry>,
    watchedItems: List<WatchedItem>,
    providerOwnsCompletedHistory: Boolean,
    preferFurthestEpisode: Boolean,
    nowEpochMs: Long,
    shouldUseProgressSeed: (WatchProgressEntry, Long) -> Boolean = { entry, _ ->
        entry.shouldUseAsCompletedSeedForContinueWatching()
    },
    isContentHidden: (String) -> Boolean = { false },
): List<CompletedSeriesCandidate> {
    val hiddenByContentId = HashMap<String, Boolean>()
    val isHidden = { contentId: String -> hiddenByContentId.getOrPut(contentId) { isContentHidden(contentId) } }
    val progressSeeds = progressEntries
        .asSequence()
        .filterNot { entry -> isHidden(entry.parentMetaId) }
        .filter { entry -> entry.parentMetaType.isSeriesTypeForContinueWatching() }
        .filter { entry -> entry.seasonNumber != null && entry.episodeNumber != null && entry.seasonNumber != 0 }
        .filter { entry -> !isMalformedNextUpSeedContentId(entry.parentMetaId) }
        .filter { entry -> shouldUseProgressSeed(entry, nowEpochMs) }
        .toList()
    val watchedSeeds = if (providerOwnsCompletedHistory) {
        emptyList()
    } else {
        watchedItems.filter { item ->
            !isHidden(item.id) &&
                item.type.isSeriesTypeForContinueWatching() &&
                item.season != null &&
                item.episode != null &&
                item.season != 0 &&
                !isMalformedNextUpSeedContentId(item.id)
        }
    }

    return WatchingState.latestCompletedBySeries(
        progressEntries = progressSeeds,
        watchedItems = watchedSeeds,
        preferFurthestEpisode = preferFurthestEpisode,
    ).mapNotNull { (content, completed) ->
        if (!content.type.isSeriesTypeForContinueWatching()) return@mapNotNull null
        if (completed.seasonNumber == 0) return@mapNotNull null
        if (isMalformedNextUpSeedContentId(content.id)) return@mapNotNull null
        CompletedSeriesCandidate(
            content = content,
            seasonNumber = completed.seasonNumber,
            episodeNumber = completed.episodeNumber,
            markedAtEpochMs = completed.markedAtEpochMs,
        )
    }.sortedWith(
        compareByDescending<CompletedSeriesCandidate> { candidate -> candidate.markedAtEpochMs }
            .thenByDescending { candidate -> candidate.seasonNumber }
            .thenByDescending { candidate -> candidate.episodeNumber },
    )
}

internal fun filterNextUpItemsByCurrentSeeds(
    nextUpItemsBySeries: Map<String, Pair<Long, ContinueWatchingItem>>,
    activeSeedContentIds: Set<String>,
    currentSeedByContentId: Map<String, Pair<Int, Int>>,
    shouldDropItemsWithoutActiveSeed: Boolean,
): Map<String, Pair<Long, ContinueWatchingItem>> =
    nextUpItemsBySeries.filter { (contentId, pair) ->
        if (shouldDropItemsWithoutActiveSeed && contentId !in activeSeedContentIds) {
            return@filter false
        }
        val item = pair.second
        val currentSeed = currentSeedByContentId[contentId] ?: return@filter true
        item.nextUpSeedSeasonNumber == currentSeed.first &&
            item.nextUpSeedEpisodeNumber == currentSeed.second
    }

internal fun isHomeNextUpSeedSourceLoaded(
    providerOwnsCompletedHistory: Boolean,
    hasLoadedRemoteProgress: Boolean,
    hasLoadedWatchedItems: Boolean,
    hasLoadedRemoteWatchedItems: Boolean,
): Boolean = hasLoadedRemoteProgress && (
    providerOwnsCompletedHistory || (hasLoadedWatchedItems && hasLoadedRemoteWatchedItems)
)

internal fun cachedNextUpHasAired(
    cached: CachedNextUpItem,
    nowEpochMs: Long = WatchProgressClock.nowEpochMs(),
    releaseEpochMs: Long? = com.nuvio.app.features.watchprogress.parseReleaseDateToEpochMs(cached.released),
): Boolean =
    releaseEpochMs?.let { nowEpochMs >= it }
        ?: cached.hasAired

internal fun hasHomeNextUpSeedChangedFromCache(
    currentSeason: Int,
    currentEpisode: Int,
    cachedSeason: Int?,
    cachedEpisode: Int?,
): Boolean {
    if (cachedSeason == null || cachedEpisode == null) return false
    return currentSeason != cachedSeason || currentEpisode != cachedEpisode
}

internal fun hasUsableHomeNextUpMetadata(item: ContinueWatchingItem): Boolean {
    val hasResolvedTitle = item.title.isNotBlank() &&
        !item.title.equals(item.parentMetaId, ignoreCase = true)
    val hasArtwork = listOf(
        item.imageUrl,
        item.poster,
        item.background,
        item.episodeThumbnail,
    ).any { value -> !value.isNullOrBlank() }
    return hasResolvedTitle && hasArtwork
}

internal fun mergeHomeNextUpItemsWithCache(
    resolvedItems: Map<String, Pair<Long, ContinueWatchingItem>>,
    cachedItems: Map<String, Pair<Long, ContinueWatchingItem>>,
    conclusivelyProcessedContentIds: Set<String>,
): Map<String, Pair<Long, ContinueWatchingItem>> {
    val retainedCachedItems = cachedItems.filterKeys { contentId ->
        contentId !in conclusivelyProcessedContentIds || contentId in resolvedItems
    }
    val resolvedItemsWithCacheFallback = resolvedItems.mapValues { (contentId, pair) ->
        pair.first to pair.second.withFallbackMetadata(cachedItems[contentId]?.second)
    }
    return retainedCachedItems + resolvedItemsWithCacheFallback
}

internal enum class HomeNextUpCandidateMetadataOutcome {
    Ready,
    Dismissed,
    Transient,
}

internal data class HomeNextUpCandidateMetadataDecision(
    val item: ContinueWatchingItem,
    val outcome: HomeNextUpCandidateMetadataOutcome,
)

internal fun classifyHomeNextUpCandidateMetadata(
    freshItem: ContinueWatchingItem,
    cachedFallbackItem: ContinueWatchingItem?,
    dismissedNextUpKeys: Set<String>,
): HomeNextUpCandidateMetadataDecision {
    val mergedItem = freshItem.withFallbackMetadata(cachedFallbackItem)
    val dismissKey = nextUpDismissKey(
        mergedItem.parentMetaId,
        mergedItem.nextUpSeedSeasonNumber,
        mergedItem.nextUpSeedEpisodeNumber,
    )
    val outcome = when {
        dismissKey in dismissedNextUpKeys -> HomeNextUpCandidateMetadataOutcome.Dismissed
        hasUsableHomeNextUpMetadata(mergedItem) -> HomeNextUpCandidateMetadataOutcome.Ready
        else -> HomeNextUpCandidateMetadataOutcome.Transient
    }
    return HomeNextUpCandidateMetadataDecision(
        item = mergedItem,
        outcome = outcome,
    )
}

private suspend fun resolveHomeNextUpCandidate(
    completedEntry: CompletedSeriesCandidate,
    watchProgressEntries: List<WatchProgressEntry>,
    watchedItems: List<WatchedItem>,
    cachedFallbackItem: ContinueWatchingItem?,
    todayIsoDate: String,
    preferFurthestEpisode: Boolean,
    showUnairedNextUp: Boolean,
    dismissedNextUpKeys: Set<String>,
    providerOwnsCompletedHistory: Boolean,
): HomeNextUpResolutionAttempt {
    val contentId = completedEntry.content.id
    val meta = try {
        MetaDetailsRepository.fetch(
            type = completedEntry.content.type,
            id = contentId,
        )
    } catch (error: Throwable) {
        if (error is CancellationException) throw error
        null
    }
    if (meta == null) {
        return HomeNextUpResolutionAttempt.transientFailure()
    }

    val resolvedProgressEntries = WatchProgressRepository.prepareNextUpProgressEntries(
        entries = watchProgressEntries,
        contentId = contentId,
    )
    val resolvedWatchedItems = watchedItems
    val resolvedWatchedKeys = resolvedWatchedItems.mapTo(linkedSetOf()) { item ->
        watchedItemKey(item.type, item.id, item.season, item.episode)
    }

    if (!providerOwnsCompletedHistory) {
        WatchedRepository.reconcileFullyWatchedSeriesState(
            meta = meta,
            todayIsoDate = todayIsoDate,
            isEpisodeWatched = { episode ->
                watchedItemKey(meta.type, meta.id, episode.season, episode.episode) in resolvedWatchedKeys
            },
            isEpisodeCompleted = { episode ->
                val playbackId = meta.episodePlaybackId(episode)
                resolvedProgressEntries.any { entry ->
                    entry.videoId == playbackId && entry.isEffectivelyCompleted
                }
            },
        )
    }

    val action = meta.seriesPrimaryAction(
        content = completedEntry.content,
        entries = resolvedProgressEntries,
        watchedItems = resolvedWatchedItems,
        todayIsoDate = todayIsoDate,
        preferFurthestEpisode = preferFurthestEpisode,
        showUnairedNextUp = showUnairedNextUp,
    )
    if (action == null) {
        return HomeNextUpResolutionAttempt.conclusiveNone()
    }
    if (action.resumePositionMs != null) {
        return HomeNextUpResolutionAttempt.conclusiveNone()
    }

    val nextEpisode = meta.videoForSeriesAction(action)
    if (nextEpisode == null) {
        return HomeNextUpResolutionAttempt.conclusiveNone()
    }
    val metadataDecision = classifyHomeNextUpCandidateMetadata(
        freshItem = completedEntry.toContinueWatchingSeed(meta)
            .toUpNextContinueWatchingItem(nextEpisode),
        cachedFallbackItem = cachedFallbackItem,
        dismissedNextUpKeys = dismissedNextUpKeys,
    )
    val item = metadataDecision.item
    if (metadataDecision.outcome == HomeNextUpCandidateMetadataOutcome.Dismissed) {
        return HomeNextUpResolutionAttempt.conclusiveNone()
    }
    if (metadataDecision.outcome == HomeNextUpCandidateMetadataOutcome.Transient) {
        return HomeNextUpResolutionAttempt.transientFailure()
    }

    val sortTimestamp = if (item.isReleaseAlert) {
        com.nuvio.app.features.watchprogress.parseReleaseDateToEpochMs(item.released) ?: completedEntry.markedAtEpochMs
    } else {
        completedEntry.markedAtEpochMs
    }
    return HomeNextUpResolutionAttempt.success(
        contentId to (sortTimestamp to item),
    )
}

private fun MetaDetails.videoForSeriesAction(action: SeriesPrimaryAction): MetaVideo? {
    if (action.seasonNumber != null && action.episodeNumber != null) {
        videos.firstOrNull { video ->
            video.season == action.seasonNumber &&
                video.episode == action.episodeNumber
        }?.let { return it }
    }
    return videos.firstOrNull { video ->
        com.nuvio.app.features.watchprogress.buildPlaybackVideoId(
            parentMetaId = id,
            seasonNumber = video.season,
            episodeNumber = video.episode,
            fallbackVideoId = video.id,
        ) == action.videoId || video.id == action.videoId
    }
}

private fun shouldTreatAsActiveInProgressForNextUpSuppression(
    progress: WatchProgressEntry,
    latestCompletedAt: Long?,
): Boolean {
    if (!progress.shouldTreatAsInProgressForContinueWatching()) return false
    if (latestCompletedAt == null || latestCompletedAt == Long.MIN_VALUE) return true
    return progress.lastUpdatedEpochMs >= latestCompletedAt
}

internal fun buildHomeContinueWatchingItems(
    visibleEntries: List<WatchProgressEntry>,
    cachedInProgressByProgressKey: Map<String, ContinueWatchingItem> = emptyMap(),
    nextUpItemsBySeries: Map<String, Pair<Long, ContinueWatchingItem>>,
    nextUpSuppressedSeriesIds: Set<String>? = null,
    sortMode: ContinueWatchingSortMode = ContinueWatchingSortMode.DEFAULT,
    todayIsoDate: String = "",
    cloudLibraryUiState: CloudLibraryUiState? = null,
): List<ContinueWatchingItem> {
    val suppressedSeriesIds = nextUpSuppressedSeriesIds
        ?: visibleEntries
            .asSequence()
            .filter { entry -> entry.parentMetaType.isSeriesTypeForContinueWatching() }
            .map { entry -> entry.parentMetaId }
            .filter(String::isNotBlank)
            .toSet()

    val candidates = buildList {
        addAll(
            visibleEntries.map { entry ->
                val liveItem = entry.toContinueWatchingItem()
                HomeContinueWatchingCandidate(
                    lastUpdatedEpochMs = entry.lastUpdatedEpochMs,
                    item = liveItem
                        .withFallbackMetadata(
                            fallback = cachedInProgressByProgressKey[entry.resolvedProgressKey()],
                            preserveFallbackPlaybackIdentity = true,
                        )
                        .withCloudLibraryMetadata(cloudLibraryUiState),
                    isProgressEntry = true,
                )
            },
        )
        addAll(
            nextUpItemsBySeries.values.mapNotNull { (lastUpdatedEpochMs, item) ->
                if (item.parentMetaId in suppressedSeriesIds) return@mapNotNull null
                HomeContinueWatchingCandidate(
                    lastUpdatedEpochMs = lastUpdatedEpochMs,
                    item = item,
                    isProgressEntry = false,
                )
            },
        )
    }

    // Deduplicate by series/content id first (order-stable)
    val seen = mutableSetOf<String>()
    val deduplicated = candidates
        .sortedWith(
            compareByDescending<HomeContinueWatchingCandidate> { it.lastUpdatedEpochMs }
                .thenByDescending { it.isProgressEntry },
        )
        .filter { candidate -> candidate.item.shouldDisplayInContinueWatching() }
        .filter { candidate ->
            val key = candidate.item.parentMetaId.ifBlank { candidate.item.videoId }
            seen.add(key)
        }

    return when (sortMode) {
        ContinueWatchingSortMode.DEFAULT,
        ContinueWatchingSortMode.SPLIT_UPCOMING,
        -> deduplicated.map(HomeContinueWatchingCandidate::item)
        ContinueWatchingSortMode.STREAMING_STYLE -> applyStreamingStyleSort(deduplicated, todayIsoDate)
    }
}

/**
 * Splits unaired next-up episodes into a dedicated row when [ContinueWatchingSortMode.SPLIT_UPCOMING]
 * is active. The main row keeps its recency ordering, while Upcoming is ordered by the nearest
 * release instant with unknown dates last.
 */
internal fun splitUpcomingItems(
    items: List<ContinueWatchingItem>,
    mode: ContinueWatchingSortMode,
    nowEpochMs: Long = WatchProgressClock.nowEpochMs(),
): Pair<List<ContinueWatchingItem>, List<ContinueWatchingItem>> {
    if (mode != ContinueWatchingSortMode.SPLIT_UPCOMING) {
        return items to emptyList()
    }

    val (upcoming, main) = items.partition { item -> item.isUpcoming(nowEpochMs) }
    val sortedUpcoming = upcoming.sortedWith { first, second ->
        val firstRelease = parseReleaseDateToEpochMs(first.released)
        val secondRelease = parseReleaseDateToEpochMs(second.released)
        when {
            firstRelease == null && secondRelease == null -> 0
            firstRelease == null -> 1
            secondRelease == null -> -1
            else -> firstRelease.compareTo(secondRelease)
        }
    }
    return main to sortedUpcoming
}

internal fun ContinueWatchingItem.isUpcoming(nowEpochMs: Long = WatchProgressClock.nowEpochMs()): Boolean =
    isNextUp && parseReleaseDateToEpochMs(released)
        ?.let { releaseEpochMs -> releaseEpochMs > nowEpochMs } == true

internal fun ContinueWatchingClickAction.opensDetails(
    item: ContinueWatchingItem,
    nowEpochMs: Long = WatchProgressClock.nowEpochMs(),
): Boolean = when (this) {
    ContinueWatchingClickAction.STREAM -> false
    ContinueWatchingClickAction.DETAILS -> true
    ContinueWatchingClickAction.DETAILS_FOR_UPCOMING -> item.isUpcoming(nowEpochMs)
}

private fun applyStreamingStyleSort(
    candidates: List<HomeContinueWatchingCandidate>,
    todayIsoDate: String,
): List<ContinueWatchingItem> {
    val (released, unreleased) = candidates.partition { candidate ->
        val item = candidate.item
        if (!item.isNextUp) {
            true // in-progress items are always "released"
        } else {
            val itemReleased = item.released
            if (itemReleased.isNullOrBlank() || todayIsoDate.isBlank()) {
                true // no date info → treat as released
            } else {
                isReleasedBy(todayIsoDate = todayIsoDate, releasedDate = itemReleased)
            }
        }
    }

    // Released: most recently watched first (already sorted by dedup pass)
    val sortedReleased = released.map(HomeContinueWatchingCandidate::item)

    // Unaired: soonest air date first; unknown dates go to the end
    val sortedUnreleased = unreleased
        .sortedWith { a, b ->
            val dateA = a.item.released?.takeIf { it.isNotBlank() }
            val dateB = b.item.released?.takeIf { it.isNotBlank() }
            when {
                dateA == null && dateB == null -> 0
                dateA == null -> 1
                dateB == null -> -1
                else -> dateA.compareTo(dateB)
            }
        }
        .map(HomeContinueWatchingCandidate::item)

    return sortedReleased + sortedUnreleased
}

internal data class CompletedSeriesCandidate(
    val content: WatchingContentRef,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val markedAtEpochMs: Long,
)

private data class HomeContinueWatchingCandidate(
    val lastUpdatedEpochMs: Long,
    val item: ContinueWatchingItem,
    val isProgressEntry: Boolean,
)

private data class HomeNextUpCandidateResolution(
    val candidate: CompletedSeriesCandidate,
    val attempt: HomeNextUpResolutionAttempt,
)

private data class HomeNextUpResolutionAttempt(
    val resolved: Pair<String, Pair<Long, ContinueWatchingItem>>?,
    val isConclusive: Boolean,
) {
    companion object {
        fun success(
            resolved: Pair<String, Pair<Long, ContinueWatchingItem>>,
        ): HomeNextUpResolutionAttempt =
            HomeNextUpResolutionAttempt(
                resolved = resolved,
                isConclusive = true,
            )

        fun conclusiveNone(): HomeNextUpResolutionAttempt =
            HomeNextUpResolutionAttempt(
                resolved = null,
                isConclusive = true,
            )

        fun transientFailure(): HomeNextUpResolutionAttempt =
            HomeNextUpResolutionAttempt(
                resolved = null,
                isConclusive = false,
            )
    }
}

private fun saveContinueWatchingSnapshots(
    profileId: Int,
    source: WatchProgressSource,
    cacheGeneration: Int,
    nextUpItemsBySeries: Map<String, Pair<Long, ContinueWatchingItem>>,
    visibleContinueWatchingEntries: List<WatchProgressEntry>,
    todayIsoDate: String,
    seedLastWatchedMap: Map<String, Long>,
) {
    val nextUpCache = nextUpItemsBySeries.mapNotNull { (contentId, pair) ->
        val item = pair.second
        CachedNextUpItem(
            contentId = contentId,
            contentType = item.parentMetaType,
            name = item.title,
            poster = item.poster,
            backdrop = item.background,
            logo = item.logo,
            videoId = item.videoId,
            season = item.seasonNumber,
            episode = item.episodeNumber,
            episodeTitle = item.episodeTitle,
            episodeThumbnail = item.episodeThumbnail,
            pauseDescription = item.pauseDescription,
            released = item.released,
            hasAired = item.released?.let { released ->
                isReleasedBy(todayIsoDate = todayIsoDate, releasedDate = released)
            } ?: true,
            lastWatched = seedLastWatchedMap[contentId] ?: pair.first,
            sortTimestamp = pair.first,
            seedSeason = item.nextUpSeedSeasonNumber,
            seedEpisode = item.nextUpSeedEpisodeNumber,
            isReleaseAlert = item.isReleaseAlert,
            isNewSeasonRelease = item.isNewSeasonRelease,
        )
    }
    val inProgressCache = buildHomeInProgressCacheSnapshot(
        visibleEntries = visibleContinueWatchingEntries,
        cachedEntries = ContinueWatchingEnrichmentCache.getInProgressSnapshot(
            profileId = profileId,
            source = source,
        ),
    )
    ContinueWatchingEnrichmentCache.saveSnapshots(
        profileId = profileId,
        source = source,
        generation = cacheGeneration,
        nextUp = nextUpCache,
        inProgress = inProgressCache,
    )
}

internal fun buildHomeInProgressCacheSnapshot(
    visibleEntries: List<WatchProgressEntry>,
    cachedEntries: List<CachedInProgressItem>,
): List<CachedInProgressItem> {
    val cachedByProgressKey = cachedEntries.associateBy(CachedInProgressItem::resolvedProgressKey)
    return visibleEntries.map { entry ->
        val item = entry
            .toContinueWatchingItem()
            .withFallbackMetadata(
                fallback = cachedByProgressKey[entry.resolvedProgressKey()]?.toContinueWatchingItem(),
                preserveFallbackPlaybackIdentity = true,
            )
        CachedInProgressItem(
            contentId = entry.parentMetaId,
            contentType = entry.contentType,
            name = item.title,
            poster = item.poster,
            backdrop = item.background,
            logo = item.logo,
            videoId = entry.videoId,
            season = entry.seasonNumber,
            episode = entry.episodeNumber,
            episodeTitle = item.episodeTitle,
            episodeThumbnail = item.episodeThumbnail,
            pauseDescription = item.pauseDescription,
            position = entry.lastPositionMs,
            duration = entry.durationMs,
            lastWatched = entry.lastUpdatedEpochMs,
            progressPercent = entry.progressPercent,
            progressKey = entry.resolvedProgressKey(),
        )
    }
}

internal fun CompletedSeriesCandidate.toContinueWatchingSeed(meta: com.nuvio.app.features.details.MetaDetails) =
    WatchProgressEntry(
        contentType = content.type,
        parentMetaId = content.id,
        parentMetaType = content.type,
        videoId = "${content.id}:${seasonNumber}:${episodeNumber}",
        title = meta.name,
        logo = meta.logo,
        poster = meta.poster,
        background = meta.background,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        lastPositionMs = 0L,
        durationMs = 0L,
        lastUpdatedEpochMs = markedAtEpochMs,
        isCompleted = true,
    )

private fun ContinueWatchingItem.shouldDisplayInContinueWatching(): Boolean =
    isNextUp || progressFraction < 0.995f

private fun CachedNextUpItem.toContinueWatchingItem(
    releaseEpochMs: Long?,
    nowEpochMs: Long,
): ContinueWatchingItem {
    val alertState = com.nuvio.app.features.watchprogress.calculateReleaseAlertState(
        seedLastUpdatedEpochMs = lastWatched,
        seedSeasonNumber = seedSeason,
        nextSeasonNumber = season,
        releasedIso = released,
        releaseEpochMs = releaseEpochMs,
        nowEpochMs = nowEpochMs,
    )
    val resolvedPoster = poster.nonBlankOrNull()
    val resolvedBackdrop = backdrop.nonBlankOrNull()
    val resolvedEpisodeThumbnail = episodeThumbnail.nonBlankOrNull()
    return ContinueWatchingItem(
        parentMetaId = contentId,
        parentMetaType = contentType,
        videoId = videoId,
        title = name,
        subtitle = buildContinueWatchingEpisodeSubtitle(
            seasonNumber = season,
            episodeNumber = episode,
            episodeTitle = episodeTitle,
        ),
        imageUrl = resolvedEpisodeThumbnail ?: resolvedBackdrop ?: resolvedPoster,
        logo = logo.nonBlankOrNull(),
        poster = resolvedPoster,
        background = resolvedBackdrop,
        seasonNumber = season,
        episodeNumber = episode,
        episodeTitle = episodeTitle.nonBlankOrNull(),
        episodeThumbnail = resolvedEpisodeThumbnail,
        pauseDescription = pauseDescription.nonBlankOrNull(),
        released = released.nonBlankOrNull(),
        isNextUp = true,
        nextUpSeedSeasonNumber = seedSeason,
        nextUpSeedEpisodeNumber = seedEpisode,
        resumePositionMs = 0L,
        resumeProgressFraction = null,
        durationMs = 0L,
        progressFraction = 0f,
        isReleaseAlert = alertState.isReleaseAlert,
        isNewSeasonRelease = alertState.isNewSeasonRelease,
    )
}

private fun CachedInProgressItem.toContinueWatchingItem(): ContinueWatchingItem {
    val explicitResumeProgressFraction = progressPercent
        ?.takeIf { duration <= 0L && it > 0f }
        ?.let { (it / 100f).coerceIn(0f, 1f) }
    val normalizedProgressFraction = progressPercent
        ?.let { (it / 100f).coerceIn(0f, 1f) }
        ?: if (duration > 0L) {
            (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
    val resolvedPoster = poster.nonBlankOrNull()
    val resolvedBackdrop = backdrop.nonBlankOrNull()
    val resolvedEpisodeThumbnail = episodeThumbnail.nonBlankOrNull()

    return ContinueWatchingItem(
        parentMetaId = contentId,
        parentMetaType = contentType,
        videoId = videoId,
        title = name,
        subtitle = buildContinueWatchingEpisodeSubtitle(
            seasonNumber = season,
            episodeNumber = episode,
            episodeTitle = episodeTitle,
        ),
        imageUrl = resolvedEpisodeThumbnail ?: resolvedBackdrop ?: resolvedPoster,
        logo = logo.nonBlankOrNull(),
        poster = resolvedPoster,
        background = resolvedBackdrop,
        seasonNumber = season,
        episodeNumber = episode,
        episodeTitle = episodeTitle.nonBlankOrNull(),
        episodeThumbnail = resolvedEpisodeThumbnail,
        pauseDescription = pauseDescription.nonBlankOrNull(),
        isNextUp = false,
        nextUpSeedSeasonNumber = null,
        nextUpSeedEpisodeNumber = null,
        resumePositionMs = if (explicitResumeProgressFraction != null) 0L else position,
        resumeProgressFraction = explicitResumeProgressFraction,
        durationMs = duration,
        progressFraction = normalizedProgressFraction,
    )
}

private fun ContinueWatchingItem.withFallbackMetadata(
    fallback: ContinueWatchingItem?,
    preserveFallbackPlaybackIdentity: Boolean = false,
): ContinueWatchingItem {
    val nonBlankFallbackTitle = fallback?.title?.takeIf { it.isNotBlank() }
    val fallbackHasPlaceholderTitle = fallback?.hasPlaceholderHomeTitle() == true
    val fallbackTitle = nonBlankFallbackTitle
        ?.takeUnless { fallbackHasPlaceholderTitle }

    return copy(
        title = when {
            title.isBlank() && nonBlankFallbackTitle != null -> nonBlankFallbackTitle
            hasPlaceholderHomeTitle() && fallbackTitle != null -> fallbackTitle
            else -> title
        },
        subtitle = when {
            subtitle.isBlank() -> fallback?.subtitle?.takeIf { it.isNotBlank() }.orEmpty()
            preserveFallbackPlaybackIdentity && !fallback?.subtitle.isNullOrBlank() -> fallback.subtitle
            else -> subtitle
        },
        imageUrl = imageUrl.orNonBlank(fallback?.imageUrl),
        logo = logo.orNonBlank(fallback?.logo),
        poster = poster.orNonBlank(fallback?.poster),
        background = background.orNonBlank(fallback?.background),
        videoId = if (preserveFallbackPlaybackIdentity) {
            fallback?.videoId?.takeIf { it.isNotBlank() } ?: videoId
        } else {
            videoId
        },
        episodeTitle = episodeTitle.orNonBlank(fallback?.episodeTitle),
        episodeThumbnail = episodeThumbnail.orNonBlank(fallback?.episodeThumbnail),
        pauseDescription = pauseDescription.orNonBlank(fallback?.pauseDescription),
        released = released.orNonBlank(fallback?.released),
    )
}

private fun String?.nonBlankOrNull(): String? = this?.takeIf { it.isNotBlank() }

private fun String?.orNonBlank(fallback: String?): String? =
    nonBlankOrNull() ?: fallback.nonBlankOrNull()

private fun ContinueWatchingItem.withCloudLibraryMetadata(
    cloudLibraryUiState: CloudLibraryUiState?,
): ContinueWatchingItem {
    if (!isCloudLibraryContinueWatchingItem() || cloudLibraryUiState == null) return this
    val target = cloudLibraryUiState.findPlaybackTargetForProgress(
        contentId = parentMetaId,
        videoId = videoId,
    ) ?: return this
    val fileName = target.file.name.trim().takeIf { it.isNotBlank() }
        ?: target.item.name.trim().takeIf { it.isNotBlank() }
        ?: return this
    return copy(
        title = fileName,
        pauseDescription = pauseDescription
            ?: target.item.name.takeIf { itemName -> itemName.isNotBlank() && itemName != fileName },
    )
}

private fun ContinueWatchingItem.hasPlaceholderHomeTitle(): Boolean {
    val normalizedTitle = title.trim()
    return normalizedTitle.equals(parentMetaId, ignoreCase = true) ||
        (isCloudLibraryContinueWatchingItem() && normalizedTitle.equals(videoId, ignoreCase = true))
}

private fun ContinueWatchingItem.isCloudLibraryContinueWatchingItem(): Boolean =
    parentMetaType.equals(CloudLibraryContentType, ignoreCase = true)

private fun WatchProgressEntry.isCloudLibraryProgressEntry(): Boolean =
    contentType.equals(CloudLibraryContentType, ignoreCase = true) ||
        parentMetaType.equals(CloudLibraryContentType, ignoreCase = true)

private data class HomeAddonSignals(
    val metaProviderKey: List<String>,
    val metaProviderReadinessKey: String,
    val hasActiveAddons: Boolean,
    val manifestsLoading: Boolean,
    val manifestErrorMessage: String?,
)

private fun List<ManagedAddon>.toHomeAddonSignals(): HomeAddonSignals =
    HomeAddonSignals(
        metaProviderKey = mapNotNull { addon -> addon.manifest }
            .filter { manifest -> manifest.resources.any { resource -> resource.name == "meta" } }
            .map { manifest -> manifest.transportUrl }
            .sorted(),
        metaProviderReadinessKey = sortedBy { addon -> addon.manifestUrl }
            .joinToString(separator = "|") { addon ->
                "${addon.manifestUrl}:${addon.manifest != null}:${addon.isRefreshing}:${addon.errorMessage.orEmpty()}"
            },
        hasActiveAddons = any { it.manifest != null },
        manifestsLoading = any { it.isRefreshing },
        manifestErrorMessage = firstEnabledManifestError(),
    )
