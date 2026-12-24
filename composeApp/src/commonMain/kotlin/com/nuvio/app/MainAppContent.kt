package com.nuvio.app

import com.nuvio.app.core.i18n.userMessage
import com.nuvio.app.features.wetrakr.rememberWeTrakrDropConfirmation
import com.nuvio.app.features.wetrakr.weTrakrDropAction
import com.nuvio.app.features.wetrakr.weTrakrDropReference
import nuvio.composeapp.generated.resources.we_trakr_drop_action
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.animation.ExperimentalSharedTransitionApi
import com.nuvio.app.core.ui.LaunchIntro
import com.nuvio.app.core.ui.LocalRedesignMenuSurface
import com.nuvio.app.core.ui.LocalShellMenuSurfaceHolder
import com.nuvio.app.core.ui.ShellMenuSurfaceHolder
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.LocalNuvioShelfHeaderStyle
import com.nuvio.app.core.ui.NuvioShelfHeaderStyle
import com.nuvio.app.features.home.homeBoardHeroHeight
import com.nuvio.app.features.home.components.HomeBoard
import com.nuvio.app.features.home.components.HomeBoardSide
import com.nuvio.app.features.home.components.HomeBoardSideColumnMinWidth
import com.nuvio.app.features.home.components.LocalHomeHeroHeightCap
import com.nuvio.app.features.home.components.homeSectionHorizontalPaddingForWidth
import com.nuvio.app.features.home.components.HomeSkeletonHero
import com.nuvio.app.features.home.components.HomeSkeletonRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.nuvio.app.core.ui.LocalPosterZoomOverlayHost
import com.nuvio.app.core.ui.PosterZoomOverlayHostState
import com.nuvio.app.features.history.LocalHistorySource
import com.nuvio.app.features.tracking.TrackingHistorySource
import com.nuvio.app.features.tracking.TrackingProviderRegistry
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import com.nuvio.app.navigation.rememberHistorySavedStateDecorator
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.isMouseBackButton
import com.nuvio.app.core.ui.LocalPosterClickAnchor
import com.nuvio.app.core.ui.LocalVerticalBarPadding
import com.nuvio.app.core.ui.collectMappedAsState
import com.nuvio.app.navigation.PosterNavigationState
import com.nuvio.app.navigation.posterNavigationEntry
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.auth.DeviceSessionRegistration
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.core.deeplink.AppDeepLink
import com.nuvio.app.core.deeplink.AppDeepLinkRepository
import com.nuvio.app.core.format.formatReleaseDateForDisplay
import com.nuvio.app.core.network.NetworkCondition
import com.nuvio.app.core.network.NetworkStatusRepository
import com.nuvio.app.core.sync.AppForegroundMonitor
import com.nuvio.app.core.sync.AppVisibility
import com.nuvio.app.core.sync.ProfileSettingsSync
import com.nuvio.app.core.sync.SyncManager
import com.nuvio.app.core.ui.DisintegrationRequestController
import com.nuvio.app.core.ui.NativeTabBridge
import com.nuvio.app.core.ui.NuvioCardDepthSurface
import com.nuvio.app.core.ui.NuvioContinueWatchingActionSheet
import com.nuvio.app.core.ui.NuvioFloatingPrompt
import com.nuvio.app.core.ui.NuvioPosterZoomActionOverlay
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.core.deeplink.handleAppUrl
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.NuvioToastHost
import com.nuvio.app.core.ui.PosterZoomAnchor
import com.nuvio.app.core.ui.PosterZoomAnchorHolder
import com.nuvio.app.core.ui.PosterZoomOverlayCoordinator
import com.nuvio.app.core.ui.PosterZoomOverlayAction
import com.nuvio.app.core.ui.PosterZoomOverlayExitAnimation
import com.nuvio.app.core.ui.TrackingListPickerDialog
import com.nuvio.app.core.ui.isLiquidGlassNativeTabBarSupported
import com.nuvio.app.core.ui.localizedContinueWatchingSubtitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.platformExitApp
import com.nuvio.app.features.addons.AddonLinkInstall
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.addons.isWaitingForFirstEnabledManifest
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.cloud.CloudLibraryContentType
import com.nuvio.app.features.cloud.CloudLibraryFile
import com.nuvio.app.features.cloud.CloudLibraryItem
import com.nuvio.app.features.cloud.CloudLibraryPlaybackResult
import com.nuvio.app.features.cloud.CloudLibraryPlaybackTargetLookupResult
import com.nuvio.app.features.cloud.CloudLibraryRepository
import com.nuvio.app.features.cloud.cloudLibraryDisplayArtworkUrl
import com.nuvio.app.features.cloud.playbackVideoId
import com.nuvio.app.features.cloud.providerPosterUrl
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.collection.CollectionSyncService
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaScreenSettingsRepository
import com.nuvio.app.features.downloads.DownloadItem
import com.nuvio.app.features.downloads.DownloadSubtitles
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.components.HomeRowStylePicker
import androidx.compose.material.icons.rounded.Menu
import com.nuvio.app.features.home.HomeRepository
import com.nuvio.app.features.home.buildAddonCatalogRefreshSignature
import com.nuvio.app.features.home.opensDetails
import com.nuvio.app.features.home.components.shouldBlurContinueWatchingArtwork
import com.nuvio.app.features.home.components.HomeCardContextMenu
import com.nuvio.app.features.home.components.homeCardMenuRowStyleAction
import com.nuvio.app.features.home.supportsHomeRowStyle
import com.nuvio.app.features.home.components.HomeUndoToast
import com.nuvio.app.features.details.components.BoardMenuAction
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.LibrarySection
import com.nuvio.app.features.library.rememberLibrarySectionTitleResolver
import com.nuvio.app.features.library.LibrarySortOption
import com.nuvio.app.features.library.LibrarySourceMode
import com.nuvio.app.features.library.PendingTrackingMembershipRemoval
import com.nuvio.app.features.library.TrackingMembershipRemovalConfirmationHost
import com.nuvio.app.features.library.executeTrackingMembershipOperation
import com.nuvio.app.features.library.librarySectionItemKey
import com.nuvio.app.features.library.showTrackingMembershipRewriteFeedback
import com.nuvio.app.features.library.toLibraryItem
import com.nuvio.app.features.library.toMetaPreview
import com.nuvio.app.features.membership.MemberAccessRepository
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationsRepository
import com.nuvio.app.features.p2p.P2pSettingsRepository
import com.nuvio.app.features.party.PartyMedia
import com.nuvio.app.features.party.PartyRepository
import com.nuvio.app.features.party.PartyScreen
import com.nuvio.app.features.party.PartySync
import com.nuvio.app.features.party.message
import com.nuvio.app.features.player.ExternalPlayerIntentResult
import com.nuvio.app.features.player.externalPlaybackSession
import com.nuvio.app.features.player.infusePlaybackCallbacks
import com.nuvio.app.features.player.recordExternalPlaybackProgress
import com.nuvio.app.features.player.ExternalPlayerPlatform
import com.nuvio.app.features.player.PlayerLaunch
import com.nuvio.app.features.player.PlayerLaunchStore
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.player.SubtitleLanguageOption
import com.nuvio.app.features.player.prepareExternalPlayerLaunch
import com.nuvio.app.features.player.LockPlayerToLandscape
import com.nuvio.app.features.player.HidePlayerSystemBars
import com.nuvio.app.features.player.rememberExternalPlayerLauncher
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.settings.AccountSettingsScreen
import com.nuvio.app.features.settings.AddonsSettingsScreen
import com.nuvio.app.features.settings.ContinueWatchingSettingsScreen
import com.nuvio.app.features.settings.HomescreenSettingsScreen
import com.nuvio.app.features.settings.LicensesAttributionsSettingsScreen
import com.nuvio.app.features.settings.MetaScreenSettingsScreen
import com.nuvio.app.features.settings.PluginsSettingsScreen
import com.nuvio.app.features.settings.SupportersContributorsSettingsScreen
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.features.streams.BingeGroupCacheRepository
import com.nuvio.app.features.streams.StreamAutoPlayPolicy
import com.nuvio.app.features.streams.StreamLaunch
import com.nuvio.app.features.streams.PlaybackAvailability
import com.nuvio.app.features.streams.rememberPlaybackAvailability
import com.nuvio.app.features.streams.StreamLaunchStore
import com.nuvio.app.features.streams.StreamsRepository
import com.nuvio.app.features.tracking.TrackingLibraryTab
import com.nuvio.app.features.tracking.TrackingMembershipApplyResult
import com.nuvio.app.features.tracking.TrackingProviderId
import com.nuvio.app.features.tracking.toggleTrackingLibraryMembership
import com.nuvio.app.features.updater.AppUpdaterHost
import com.nuvio.app.features.updater.AppUpdaterPlatform
import com.nuvio.app.features.updater.rememberAppUpdaterController
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watching.application.WatchingActions
import com.nuvio.app.features.watching.application.WatchingState
import com.nuvio.app.features.watching.application.canMarkWatched
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesRepository
import com.nuvio.app.features.watchprogress.ResumePromptRepository
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watchprogress.WatchProgressSourceCoordinator
import com.nuvio.app.features.watchprogress.continueWatchingItemKey
import com.nuvio.app.features.watchprogress.nextUpDismissKey
import com.nuvio.app.features.watchprogress.storedResumeFraction
import com.nuvio.app.features.watchprogress.toContinueWatchingItem
import com.nuvio.app.navigation.*
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.nuvio.app.features.servers.ServerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString
import nuvio.composeapp.generated.resources.compose_settings_page_content_discovery
import org.jetbrains.compose.resources.stringResource
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import com.nuvio.app.core.ui.AppPresenceState
import com.nuvio.app.core.ui.PresenceSnapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import com.nuvio.app.features.player.dispatchNavigationBack
import com.nuvio.app.core.ui.PlatformEscapeShortcut
import com.nuvio.app.controller.ControllerMainOverlay
import com.nuvio.app.controller.ControllerNavigationHost

@Composable
private fun StartupHomePlaceholder(modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background)) {
        val boardHeight = homeBoardHeroHeight(maxHeight, expanded = false)
        val sectionPadding = homeSectionHorizontalPaddingForWidth(maxWidth.value)
        val sideLoading = maxWidth >= HomeBoardSideColumnMinWidth
        CompositionLocalProvider(
            LocalHomeHeroHeightCap provides boardHeight,
            LocalNuvioShelfHeaderStyle provides NuvioShelfHeaderStyle.Editorial,
        ) {
            Column {
                HomeBoard(
                    height = boardHeight,
                    expanded = false,
                    side = HomeBoardSide.Empty,
                    sideLoading = sideLoading,
                    onResumeClick = null,
                    onResumeLongPress = null,
                    modifier = Modifier.padding(horizontal = sectionPadding).padding(top = 4.dp, bottom = 18.dp),
                    featured = { HomeSkeletonHero() },
                )
                HomeSkeletonRow(horizontalPadding = sectionPadding)
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun MainAppContent(
    initialTab: AppScreenTab = AppScreenTab.Home,
    initialRoute: AppRoute = TabsRoute,
    useNativeNavigation: Boolean = false,
    useNativeTabBar: Boolean = false,
    useTabletFloatingTabBar: Boolean = false,
    ownsAppRuntime: Boolean = true,
    showLaunchOverlay: Boolean = true,
    deferHomeForFallback: Boolean = false,
    onNavigate: ((AppRoute, launchSingleTop: Boolean) -> Unit)? = null,
    onGoBack: (() -> Unit)? = null,
    onReplace: ((AppRoute) -> Unit)? = null,
    onActivate: ((AppScreenTab) -> Unit)? = null,
    onTabTitles: ((home: String, search: String, library: String, profile: String, switchProfile: String, addProfile: String) -> Unit)? = null,
    appGateController: AppGateController? = null,
    onRootContentReady: ((Boolean) -> Unit)? = null,
    onSwitchProfile: () -> Unit = {},
    onAddProfile: () -> Unit = onSwitchProfile,
) {
    // Start the existing catalog collector before composing navigation and the first Home layout.
    remember { AddonRepository.initialize() }
    val appContentGeneration = if (ownsAppRuntime && appGateController != null) {
        val generation by appGateController.contentGeneration.collectAsStateWithLifecycle()
        generation
    } else {
        0
    }
    val serversRevision by remember {
        ServerRepository.ensureLoaded()
        ServerRepository.uiState
    }.collectMappedAsState { it.revision }

    LaunchedEffect(appContentGeneration, serversRevision) {
        if (!ownsAppRuntime) return@LaunchedEffect
        AddonRepository.uiState
            .map { state -> buildAddonCatalogRefreshSignature(state.addons) }
            .distinctUntilChanged()
            .collectLatest {
                val enabledAddons = AddonRepository.uiState.value.addons.enabledAddons()
                if (enabledAddons.isWaitingForFirstEnabledManifest()) return@collectLatest
                HomeCatalogSettingsRepository.syncCatalogs(enabledAddons)
                HomeRepository.refresh(enabledAddons)
            }
    }

    val revealLoadingHome = ownsAppRuntime && LaunchIntro.revealLoadingHome
    val startedUnderIntro = remember { revealLoadingHome }
    var homeLaidOut by remember { mutableStateOf(false) }
    if (startedUnderIntro) {
        // Submit a loading frame before the expensive first composition. Keep it above Home
        // until layout completes, even if the native fade finished while Compose was busy.
        var loadingFrameLaidOut by remember { mutableStateOf(false) }
        androidx.compose.animation.AnimatedVisibility(
            visible = !homeLaidOut,
            enter = EnterTransition.None,
            exit = fadeOut(tween(320)),
            modifier = Modifier.fillMaxSize().zIndex(1f),
        ) {
            StartupHomePlaceholder(Modifier.onGloballyPositioned { loadingFrameLaidOut = true })
        }
        if (!loadingFrameLaidOut || deferHomeForFallback) return
    }

        val profileState by ProfileRepository.state.collectAsStateWithLifecycle()
        val profileId = profileState.activeProfile?.profileIndex ?: ProfileRepository.activeProfileId
        val historySource = if (isDesktop) rememberHistorySource(profileId) else null
        val historyAvailable = rememberUpdatedState(historySource != null)
        val favoritesAvailableValue by remember { com.nuvio.app.features.tracking.TrackingFavorites.observeAvailable() }
            .collectAsStateWithLifecycle(initialValue = false)
        val favoritesAvailable = rememberUpdatedState(isDesktop && favoritesAvailableValue)
        val navBackStack = rememberNavBackStack(navigationSavedStateConfiguration, initialRoute)
        val desktopHistory = remember(navBackStack) {
            if (isDesktop && !useNativeNavigation) DesktopNavigationHistory(
                DesktopNavigationLocation(tab = initialTab, routes = navBackStack.filterIsInstance<AppRoute>(), homeTab = com.nuvio.app.features.home.HomeTabSelection.tab),
                tabAvailable = { (it != AppScreenTab.History || historyAvailable.value) && (it != AppScreenTab.Favorites || favoritesAvailable.value) },
                routeAvailable = { route ->
                    when (route) {
                        is PlayerRoute -> false
                        is StreamRoute -> StreamLaunchStore.get(route.launchId) != null
                        is CatalogRoute -> CatalogLaunchStore.get(route.launchId) != null
                        else -> true
                    }
                },
            ) else null
        }
        val posterNavigation = remember { PosterNavigationState() }
        val posterTransitionEnabled by remember {
            MetaScreenSettingsRepository.ensureLoaded()
            MetaScreenSettingsRepository.uiState
        }.collectMappedAsState { it.posterTransitionEnabled }
        val posterNavigationEnabled = supportsPosterNavigationMotion &&
            posterTransitionEnabled && onNavigate == null
        val routeDisposalDecorator = remember {
            RouteDisposalNavEntryDecorator<NavKey> { key ->
                if (key is AppRoute) {
                    desktopHistory?.invalidateRoute(key)
                    disposeRoute(key)
                }
            }
        }
        // Keep route history stable even when callbacks or transition preferences change.
        val externalNavigate = rememberUpdatedState(onNavigate)
        val externalBack = rememberUpdatedState(onGoBack)
        val externalReplace = rememberUpdatedState(onReplace)
        val usePosterNavigation = rememberUpdatedState(posterNavigationEnabled)
        val navController = remember(navBackStack, onNavigate != null, onGoBack != null, onReplace != null) {
            NuvioNavigator(
                backStack = navBackStack,
                desktopHistory = desktopHistory,
                onExternalNavigate = if (onNavigate != null) { route, singleTop ->
                    externalNavigate.value?.invoke(route, singleTop)
                } else null,
                onExternalBack = if (onGoBack != null) { { externalBack.value?.invoke() } } else null,
                onExternalReplace = if (onReplace != null) { { route -> externalReplace.value?.invoke(route) } } else null,
                onLocalNavigate = { previous, next ->
                    if (usePosterNavigation.value) posterNavigation.navigate(previous, next)
                },
                onLocalPop = { if (usePosterNavigation.value) posterNavigation.clear() },
            )
        }
        if (desktopHistory != null) {
            DisposableEffect(navController) {
                val select: (com.nuvio.app.features.home.HomeTab) -> Unit = navController::selectHomeTab
                com.nuvio.app.features.home.HomeTabSelection.navigator = select
                onDispose {
                    if (com.nuvio.app.features.home.HomeTabSelection.navigator === select) {
                        com.nuvio.app.features.home.HomeTabSelection.navigator = null
                    }
                }
            }
        }
        LaunchedEffect(historyAvailable.value, favoritesAvailable.value) {
            if (!historyAvailable.value || !favoritesAvailable.value) navController.removeUnavailableDesktopTabs()
        }
        val appUpdaterController = rememberAppUpdaterController()
        val hapticFeedback = LocalHapticFeedback.current
        val focusManager = LocalFocusManager.current
        val uriHandler = LocalUriHandler.current
        val coroutineScope = rememberCoroutineScope()
        val requestMarkDropped = rememberWeTrakrDropConfirmation()
        var mobileSelectedTab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
        // Keep a State delegate: remembered callbacks and snapshotFlow must read the
        // latest selection, rather than capture a composition-time enum value.
        val selectedTab by remember(desktopHistory, initialTab) {
            derivedStateOf { desktopHistory?.current?.tab ?: mobileSelectedTab }
        }
        var searchFocusRequestCount by remember { mutableStateOf(0) }
        val homeScrollToTopRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        val searchScrollToTopRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        val searchListState = rememberLazyListState()
        val libraryScrollToTopRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        val settingsRootActionRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }

        LaunchedEffect(ownsAppRuntime) {
            if (!ownsAppRuntime) return@LaunchedEffect
            warmProfileBoundRepositories()
        }
        val currentRoute = navBackStack.lastOrNull() as? AppRoute
        var registeredPlayerSystemBack by remember {
            mutableStateOf<Pair<PlayerRoute, () -> Unit>?>(null)
        }
        LaunchedEffect(currentRoute, posterNavigationEnabled) {
            val request = posterNavigation.active
            if (!posterNavigationEnabled || (request != null && currentRoute != request.to)) posterNavigation.clear()
        }
        LaunchedEffect(posterNavigation.active?.to) {
            posterNavigation.active?.to?.let { route ->
                MetaDetailsRepository.load(route.type, route.id)
            }
        }
        DisposableEffect(posterNavigation) {
            onDispose { posterNavigation.clear() }
        }
        val liquidGlassNativeTabBarEnabled by remember {
            ThemeSettingsRepository.liquidGlassNativeTabBarEnabled
        }.collectAsStateWithLifecycle()
        val desktopNavigationLayout by remember {
            ThemeSettingsRepository.desktopNavigationLayout
        }.collectAsStateWithLifecycle()
        val liquidGlassNativeTabBarSupported = remember { isLiquidGlassNativeTabBarSupported() }
        var showExitConfirmation by rememberSaveable { mutableStateOf(false) }
        var selectedPosterActionTarget by remember { mutableStateOf<PosterActionTarget?>(null) }
        var selectedPosterAnchor by remember { mutableStateOf<PosterZoomAnchor?>(null) }
        val shellMenuSurface = remember { ShellMenuSurfaceHolder() }
        val posterOverlayHazeState = rememberHazeState()
        val featurePosterOverlay = remember { PosterZoomOverlayHostState() }
        var selectedContinueWatchingForActions by remember { mutableStateOf<ContinueWatchingItem?>(null) }
        var selectedContinueWatchingZoomAnchor by remember { mutableStateOf<PosterZoomAnchor?>(null) }
        // Movies' Up next: the saved film whose library menu is open, and its lifted still.
        var selectedSavedFilm by remember { mutableStateOf<com.nuvio.app.features.home.components.HomeSavedFilm?>(null) }
        var selectedSavedFilmAnchor by remember { mutableStateOf<PosterZoomAnchor?>(null) }
        val libraryDisintegrationRequests = remember { DisintegrationRequestController<String>() }
        val continueWatchingDisintegrationRequests = remember { DisintegrationRequestController<String>() }
        var requestedSettingsPageName by rememberSaveable { mutableStateOf<String?>(null) }
        var showLibraryListPicker by remember { mutableStateOf(false) }
        var pickerItem by remember { mutableStateOf<LibraryItem?>(null) }
        var pickerTitle by remember { mutableStateOf("") }
        var pickerTabs by remember { mutableStateOf<List<TrackingLibraryTab>>(emptyList()) }
        var pickerMembership by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
        var pickerPending by remember { mutableStateOf(false) }
        var pickerError by remember { mutableStateOf<String?>(null) }
        var pendingTrackingRemoval by remember { mutableStateOf<PendingTrackingMembershipRemoval?>(null) }
        val trackingListsUpdateFailedMessage = stringResource(Res.string.tracking_lists_update_failed)
        val librarySourceMode by remember {
            LibraryRepository.ensureLoaded()
            LibraryRepository.uiState
        }.collectMappedAsState { it.sourceMode }
        val authState by AuthRepository.state.collectAsStateWithLifecycle()
        val openPosterActions: (PosterActionTarget) -> Unit = { target ->
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
            focusManager.clearFocus(force = true)
            selectedPosterAnchor = PosterZoomAnchorHolder.consume()
            coroutineScope.launch {
                withFrameNanos { }
                selectedPosterActionTarget = target
            }
        }
        var rowStyleShelfKey by remember(profileState.activeProfile?.id) { mutableStateOf<String?>(null) }
        var rowStyleAnchor by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
        val desktopProfileIdentity = (authState as? AuthState.Authenticated)?.userId to profileState.activeProfile?.profileIndex
        LaunchedEffect(desktopProfileIdentity) {
            if (navController.changeDesktopProfile(desktopProfileIdentity)) {
                selectedPosterActionTarget = null
                showLibraryListPicker = false
                showExitConfirmation = false
                requestedSettingsPageName = null
            }
        }
        val launchOverlayProfile by ProfileRepository.state.collectMappedAsState { state ->
            state.activeProfile ?: state.profiles.firstOrNull()
        }
        val activeProfileIndex by ProfileRepository.state.collectMappedAsState { it.activeProfile?.profileIndex }
    val playerSettingsUiState by remember {
        PlayerSettingsRepository.ensureLoaded()
        PlayerSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val streamAutoPlayEnabled by PlayerSettingsRepository.uiState.collectMappedAsState(
        StreamAutoPlayPolicy::isEffectivelyEnabled,
    )
    var visiblePlayerEntries by remember { mutableIntStateOf(0) }
    var streamLandscapeLoadingVisible by remember(currentRoute) { mutableStateOf(false) }
    if (currentRoute is PlayerRoute || visiblePlayerEntries > 0 || streamLandscapeLoadingVisible) {
        LockPlayerToLandscape()
        HidePlayerSystemBars()
    }
    val p2pSettingsUiState by remember {
        P2pSettingsRepository.ensureLoaded()
        P2pSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val watchedUiState by remember {
        WatchedRepository.ensureLoaded()
        WatchedRepository.uiState
    }.collectAsStateWithLifecycle()
    val fullyWatchedSeriesKeys by WatchedRepository.fullyWatchedSeriesKeys.collectAsStateWithLifecycle()
    val completedDownloads by remember {
        DownloadsRepository.ensureLoaded()
        DownloadsRepository.uiState
    }.collectMappedAsState { it.completedItems }
    val networkCondition by NetworkStatusRepository.uiState.collectMappedAsState { it.condition }
    val playbackAvailability = rememberPlaybackAvailability()
    val playbackUnavailableMessage = stringResource(Res.string.playback_unavailable_message)
    val downloadedProviderLabel = stringResource(Res.string.provider_downloaded)
    val externalPlayerNotConfiguredText = stringResource(Res.string.external_player_not_configured)
    val externalPlayerUnavailableText = stringResource(Res.string.external_player_unavailable)
    val externalPlayerFailedText = stringResource(Res.string.external_player_failed)
    val failedOpenBrowserText = stringResource(Res.string.settings_trakt_failed_open_browser)
    val cloudLibraryPlayFailedText = stringResource(Res.string.cloud_library_play_failed)
    val cloudLibraryPlayDisabledText = stringResource(Res.string.cloud_library_play_disabled)
    val cloudLibraryPlayNotConnectedText = stringResource(Res.string.cloud_library_play_not_connected)
    val nativeTabHomeTitle = stringResource(Res.string.compose_nav_home)
    val nativeTabSearchTitle = stringResource(Res.string.compose_nav_search)
    val nativeTabLibraryTitle = stringResource(Res.string.compose_nav_library)
    val nativeTabProfileTitle = stringResource(Res.string.compose_nav_profile)
    val nativeSwitchProfileTitle = stringResource(Res.string.compose_settings_root_switch_profile_title)
    val nativeAddProfileTitle = stringResource(Res.string.compose_profile_add_profile)
    val homescreenSettingsTitle = stringResource(Res.string.compose_settings_page_homescreen)
    val metaScreenSettingsTitle = stringResource(Res.string.compose_settings_page_meta_screen)
    val continueWatchingSettingsTitle = stringResource(Res.string.compose_settings_page_continue_watching)
    val debridSettingsTitle = stringResource(Res.string.compose_settings_page_debrid)
    val integrationsSettingsTitle = stringResource(Res.string.compose_settings_page_integrations)
    val streamingCountryPageTitle = stringResource(Res.string.compose_settings_page_content_discovery)
    val downloadsTitle = stringResource(Res.string.compose_settings_root_downloads_title)
    val addonsSettingsTitle = stringResource(Res.string.compose_settings_page_addons)
    val pluginsSettingsTitle = stringResource(Res.string.compose_settings_page_plugins)
    val accountSettingsTitle = stringResource(Res.string.compose_settings_page_account)
    val supportersSettingsTitle = stringResource(Res.string.compose_settings_page_supporters_contributors)
    val licensesSettingsTitle = stringResource(Res.string.compose_settings_page_licenses_attributions)
    val collectionsTitle = stringResource(Res.string.collections_header)
    val newCollectionTitle = stringResource(Res.string.collections_new)
    val detailsFallbackTitle = stringResource(Res.string.meta_section_details_title)
    val watchPartyTitle = stringResource(Res.string.party_title)
    val isRemoteLibrarySource = librarySourceMode != LibrarySourceMode.LOCAL
    val searchDiscoverySession = remember(profileId, appContentGeneration) {
        com.nuvio.app.features.search.SearchDiscoverySession()
    }
    var initialHomeReady by rememberSaveable(ownsAppRuntime, appContentGeneration) {
        mutableStateOf(!ownsAppRuntime)
    }
    var offlineLaunchRouteHandled by rememberSaveable { mutableStateOf(false) }
    var networkToastBaselineReady by rememberSaveable { mutableStateOf(false) }
    var lastNetworkToastCondition by rememberSaveable { mutableStateOf(NetworkCondition.Unknown.name) }
    var watchSourceReconnectPending by remember { mutableStateOf(false) }
    fun activateTab(tab: AppScreenTab) {
        if (useNativeNavigation && onActivate != null) {
            onActivate(tab)
        } else {
            if (desktopHistory != null) navController.selectDesktopTab(tab) else mobileSelectedTab = tab
        }
    }

    fun handleRootTabClick(tab: AppScreenTab) {
        if (desktopHistory == null) navController.clearForwardHistory()
        if (selectedTab != tab) {
            activateTab(tab)
            // On desktop the first click on Search puts the cursor in its field; the second-tap
            // focus is a phone gesture (NUVIO-BUG-81).
            if (isDesktop && tab == AppScreenTab.Search) searchFocusRequestCount++
            return
        }

        when (tab) {
            AppScreenTab.Home -> homeScrollToTopRequests.tryEmit(Unit)
            AppScreenTab.Search -> {
                searchFocusRequestCount++
                searchScrollToTopRequests.tryEmit(Unit)
            }
            AppScreenTab.Calendar, AppScreenTab.History, AppScreenTab.Favorites -> Unit
            AppScreenTab.Library -> libraryScrollToTopRequests.tryEmit(Unit)
            AppScreenTab.Settings -> settingsRootActionRequests.tryEmit(Unit)
        }
    }

    LaunchedEffect(
        liquidGlassNativeTabBarSupported,
        liquidGlassNativeTabBarEnabled,
        useNativeNavigation,
        onActivate,
        initialTab,
        currentRoute,
    ) {
        NativeTabBridge.requestedTabs.collectLatest { requestedTab ->
            val requestedAppTab = requestedTab.toAppScreenTab()
            if (
                useNativeNavigation &&
                currentRoute is TabsRoute &&
                requestedAppTab == selectedTab
            ) {
                handleRootTabClick(requestedAppTab)
            } else if (
                !useNativeNavigation &&
                liquidGlassNativeTabBarSupported &&
                liquidGlassNativeTabBarEnabled
            ) {
                handleRootTabClick(requestedAppTab)
            }
        }
    }

    LaunchedEffect(
        nativeTabHomeTitle,
        nativeTabSearchTitle,
        nativeTabLibraryTitle,
        nativeTabProfileTitle,
        nativeSwitchProfileTitle,
        nativeAddProfileTitle,
        onTabTitles,
    ) {
        NativeTabBridge.publishTabTitles(
            home = nativeTabHomeTitle,
            search = nativeTabSearchTitle,
            library = nativeTabLibraryTitle,
            profile = nativeTabProfileTitle,
        )
        onTabTitles?.invoke(
            nativeTabHomeTitle,
            nativeTabSearchTitle,
            nativeTabLibraryTitle,
            nativeTabProfileTitle,
            nativeSwitchProfileTitle,
            nativeAddProfileTitle,
        )
    }

    LaunchedEffect(initialTab) {
        snapshotFlow { selectedTab }.collectLatest { tab ->
            NativeTabBridge.publishSelectedTab(tab.toNativeNavigationTab())
            if (tab != AppScreenTab.Search) {
                searchFocusRequestCount = 0
            }
        }
    }

    val commandPalette = remember { com.nuvio.app.features.palette.CommandPaletteState() }
    LaunchedEffect(Unit) {
        AppKeyboardShortcuts.commandPaletteRequests.collect {
            when {
                commandPalette.isOpen -> commandPalette.close(com.nuvio.app.features.palette.PaletteDismissal.Toggle)
                // Not available during playback (v1).
                desktopHistory == null || navController.currentRoute is PlayerRoute -> Unit
                else -> commandPalette.open()
            }
        }
    }
    LaunchedEffect(currentRoute) {
        if (currentRoute is PlayerRoute) commandPalette.close(com.nuvio.app.features.palette.PaletteDismissal.Toggle)
    }

    LaunchedEffect(Unit) {
        AppKeyboardShortcuts.focusSearchRequests.collect {
            if (selectedTab != AppScreenTab.Search) activateTab(AppScreenTab.Search)
            searchFocusRequestCount++
        }
    }

    LaunchedEffect(selectedTab, navBackStack.lastOrNull()) {
        val topRoute = navBackStack.lastOrNull()
        if (topRoute is PlayerRoute) return@LaunchedEffect
        val detailTitle = (topRoute as? DetailRoute)?.title
        AppPresenceState.publish(
            if (!detailTitle.isNullOrBlank()) {
                PresenceSnapshot.Details(detailTitle)
            } else {
                PresenceSnapshot.Tab(selectedTab)
            },
        )
    }

    var profileSwitchLoading by remember { mutableStateOf(false) }

    val rootContentReady = !ownsAppRuntime || (initialHomeReady && !profileSwitchLoading)
    val launchOverlayVisible = ownsAppRuntime && showLaunchOverlay && !rootContentReady &&
        (!revealLoadingHome || profileSwitchLoading)
    val launchOverlayState = remember(ownsAppRuntime, showLaunchOverlay) {
        MutableTransitionState(
            launchOverlayVisible,
        )
    }
    launchOverlayState.targetState = launchOverlayVisible

    LaunchedEffect(
        rootContentReady,
        ownsAppRuntime,
        onRootContentReady,
    ) {
        if (ownsAppRuntime) {
            LaunchIntro.reportReady(rootContentReady)
            onRootContentReady?.invoke(rootContentReady)
        }
    }

    LaunchedEffect(
        currentRoute,
        liquidGlassNativeTabBarSupported,
        liquidGlassNativeTabBarEnabled,
        initialHomeReady,
        profileSwitchLoading,
        useNativeNavigation,
    ) {
        val visible = !useNativeNavigation &&
            liquidGlassNativeTabBarSupported &&
            liquidGlassNativeTabBarEnabled &&
            initialHomeReady &&
            !profileSwitchLoading &&
            currentRoute is TabsRoute
        NativeTabBridge.publishTabBarVisible(visible)
    }

    DisposableEffect(Unit) {
        onDispose {
            NativeTabBridge.publishTabBarVisible(false)
        }
    }

    LaunchedEffect(appContentGeneration) {
        if (!ownsAppRuntime) return@LaunchedEffect
        NetworkStatusRepository.ensureStarted()
        EpisodeReleaseNotificationsRepository.refreshAsync()
        kotlinx.coroutines.delay(5_000)
        initialHomeReady = true
    }

    LaunchedEffect(networkCondition) {
        if (!ownsAppRuntime) return@LaunchedEffect
        val condition = networkCondition
        if (!networkToastBaselineReady) {
            networkToastBaselineReady = true
            lastNetworkToastCondition = condition.name
            return@LaunchedEffect
        }

        val previousConditionName = lastNetworkToastCondition
        if (previousConditionName == condition.name) return@LaunchedEffect

        when (condition) {
            NetworkCondition.NoInternet -> {
                NuvioToastController.show(getString(Res.string.network_no_internet_connection))
            }

            NetworkCondition.ServersUnreachable -> {
                NuvioToastController.show(getString(Res.string.network_cannot_reach_servers))
            }

            NetworkCondition.Online -> {
                if (
                    previousConditionName == NetworkCondition.NoInternet.name ||
                    previousConditionName == NetworkCondition.ServersUnreachable.name
                ) {
                    MemberAccessRepository.refresh()
                    NuvioToastController.show(getString(Res.string.network_back_online))
                }
            }

            NetworkCondition.Unknown,
            NetworkCondition.Checking,
            -> Unit
        }

        lastNetworkToastCondition = condition.name
    }

    LaunchedEffect(
        networkCondition,
        (authState as? AuthState.Authenticated)?.userId,
        activeProfileIndex,
    ) {
        if (!ownsAppRuntime) return@LaunchedEffect
        when (networkCondition) {
            NetworkCondition.NoInternet,
            NetworkCondition.ServersUnreachable,
            -> watchSourceReconnectPending = true

            NetworkCondition.Online -> {
                if (!watchSourceReconnectPending) return@LaunchedEffect

                val profileId = activeProfileIndex
                    ?: ProfileRepository.activeProfileId
                val authenticatedState = authState as? AuthState.Authenticated
                if (authenticatedState != null && !authenticatedState.isAnonymous) {
                    SyncManager.requestForegroundPull(profileId = profileId)
                    watchSourceReconnectPending = false
                } else {
                    val result = WatchProgressSourceCoordinator.refreshActiveSource(
                        profileId = profileId,
                        force = true,
                    )
                    if (result.succeeded) {
                        watchSourceReconnectPending = false
                    }
                }
            }

            NetworkCondition.Unknown,
            NetworkCondition.Checking,
            -> Unit
        }
    }

    LaunchedEffect(
        initialHomeReady,
        offlineLaunchRouteHandled,
        networkCondition,
        completedDownloads,
    ) {
        if (!ownsAppRuntime) return@LaunchedEffect
        if (!initialHomeReady || offlineLaunchRouteHandled) return@LaunchedEffect

        when (networkCondition) {
            NetworkCondition.Unknown,
            NetworkCondition.Checking,
            -> return@LaunchedEffect

            NetworkCondition.Online -> {
                offlineLaunchRouteHandled = true
            }

            NetworkCondition.NoInternet,
            NetworkCondition.ServersUnreachable,
            -> {
                offlineLaunchRouteHandled = true
                if (!AppFeaturePolicy.downloadsEnabled) return@LaunchedEffect
                val hasPlayableDownload = completedDownloads.any {
                    DownloadsRepository.playableLocalFileUri(it) != null
                }
                if (hasPlayableDownload) {
                    activateTab(AppScreenTab.Library)
                    navController.navigate(DownloadsRoute(downloadsTitle)) {
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    LaunchedEffect(authState, activeProfileIndex) {
        if (!ownsAppRuntime) return@LaunchedEffect
        val authenticatedState = authState as? AuthState.Authenticated
        val activeProfileId = activeProfileIndex
        val syncProfileId = activeProfileId?.takeIf {
            authenticatedState != null && !authenticatedState.isAnonymous
        }
        if (syncProfileId != null) {
            withContext(Dispatchers.Default) {
                SyncManager.pullAllForProfile(syncProfileId)
            }
        }
        try {
            AppForegroundMonitor.events().collect { visibility ->
                when (visibility) {
                    AppVisibility.Foreground -> {
                        NetworkStatusRepository.requestForegroundRefresh()
                        DeviceSessionRegistration.registerIfAuthenticated()
                        MemberAccessRepository.refreshIfStale()
                        if (syncProfileId != null) {
                            SyncManager.startPeriodicNuvioSyncPull(syncProfileId)
                            SyncManager.requestForegroundPull(syncProfileId)
                        } else {
                            SyncManager.stopPeriodicNuvioSyncPull()
                        }
                    }
                    AppVisibility.Background -> SyncManager.stopPeriodicNuvioSyncPull()
                }
            }
        } finally {
            SyncManager.stopPeriodicNuvioSyncPull()
        }
    }
    var resumePromptItem by remember { mutableStateOf<ContinueWatchingItem?>(null) }
    var lastExternalPlayerLaunch by remember { mutableStateOf<PlayerLaunch?>(null) }
    val activePlaybackProfileId = activeProfileIndex ?: ProfileRepository.activeProfileId
    val launchExternalPlayer = rememberExternalPlayerLauncher { result ->
        if (result != null) {
            val fallbackSession = lastExternalPlayerLaunch?.externalPlaybackSession()
            coroutineScope.launch {
                recordExternalPlaybackProgress(result, fallbackSession)
                result.callbackId?.let(infusePlaybackCallbacks::consume)
            }
        }
    }
    val continueWatchingPreferencesUiState by remember {
        ContinueWatchingPreferencesRepository.ensureLoaded()
        ContinueWatchingPreferencesRepository.uiState
    }.collectAsStateWithLifecycle()
    val showResumePromptOnLaunch by ContinueWatchingPreferencesRepository.uiState.collectMappedAsState {
        it.showResumePromptOnLaunch
    }

    LaunchedEffect(
        initialHomeReady,
        profileSwitchLoading,
        activeProfileIndex,
        showResumePromptOnLaunch,
    ) {
        if (!ownsAppRuntime) return@LaunchedEffect
        if (!initialHomeReady || profileSwitchLoading) return@LaunchedEffect
        if (resumePromptItem != null) return@LaunchedEffect
        if (currentRoute is StreamRoute || currentRoute is PlayerRoute || currentRoute is PartyRoute) return@LaunchedEffect
        if (showResumePromptOnLaunch) {
            resumePromptItem = ResumePromptRepository.consumeResumePrompt()
        }
    }

    LaunchedEffect(currentRoute) {
        val inPlaybackFlow = currentRoute is StreamRoute || currentRoute is PlayerRoute || currentRoute is PartyRoute
        if (inPlaybackFlow) {
            resumePromptItem = null
        }
    }

        LaunchedEffect(navController) {
            if (!ownsAppRuntime) return@LaunchedEffect
            AppDeepLinkRepository.pendingDeepLink.collectLatest { deepLink ->
                when (deepLink) {
                    is AppDeepLink.Meta -> {
                        activateTab(AppScreenTab.Home)
                        val routeTitle = runCatching {
                            MetaDetailsRepository.fetch(deepLink.type, deepLink.id, userInitiated = true)?.name
                        }.getOrNull().orEmpty().ifBlank { detailsFallbackTitle }
                        navController.navigate(
                            DetailRoute(
                                type = deepLink.type,
                                id = deepLink.id,
                                title = routeTitle,
                            )
                        ) {
                            launchSingleTop = true
                        }
                        AppDeepLinkRepository.markConsumed(deepLink)
                    }

                    is AppDeepLink.AddonInstall -> {
                        // A link only asks: the Addons page shows the addon, Install installs it (NUVIO-BUG-147).
                        if (desktopHistory != null) {
                            navController.openDesktopSettings(com.nuvio.app.features.settings.SettingsPage.Addons.name, leavePage = true)
                        } else {
                            activateTab(AppScreenTab.Settings)
                            navController.navigate(AddonsSettingsRoute(addonsSettingsTitle)) {
                                launchSingleTop = true
                            }
                        }
                        AddonRepository.initialize()
                        AddonLinkInstall.open(deepLink.manifestUrl)
                        AppDeepLinkRepository.markConsumed(deepLink)
                    }

                    AppDeepLink.TrailerReels -> {
                        if (isDesktop) navController.navigate(trailerReelsRoute(null)) { launchSingleTop = true }
                        AppDeepLinkRepository.markConsumed(deepLink)
                    }

                    AppDeepLink.Downloads -> {
                        if (AppFeaturePolicy.downloadsEnabled) {
                            activateTab(AppScreenTab.Library)
                            navController.navigate(DownloadsRoute(downloadsTitle)) {
                                launchSingleTop = true
                            }
                        }
                        AppDeepLinkRepository.markConsumed(deepLink)
                    }

                    is AppDeepLink.Party -> {
                        appGateController?.appReady?.first { it }
                        navController.navigate(PartyRoute(code = deepLink.code, title = watchPartyTitle)) {
                            launchSingleTop = true
                        }
                        AppDeepLinkRepository.markConsumed(deepLink)
                    }

                    null -> Unit
                }
            }
        }

        suspend fun openExternalPlayback(launch: PlayerLaunch): Boolean {
            if (!externalPlayerSupported) return false

            lastExternalPlayerLaunch = launch

            val bingeGroup = launch.bingeGroup
            if (bingeGroup != null && launch.parentMetaId.isNotBlank()) {
                BingeGroupCacheRepository.save(launch.parentMetaId, bingeGroup)
            }

            val baseRequest = launch.toExternalPlayerPlaybackRequest()
            val shouldForwardSubtitles = playerSettingsUiState.externalPlayerForwardSubtitles &&
                !playerSettingsUiState.preferredSubtitleLanguage.equals(SubtitleLanguageOption.NONE, ignoreCase = true)
            val shouldSendSkipSegments = playerSettingsUiState.externalPlayerSendSkipSegments
            if (shouldForwardSubtitles) {
                StreamsRepository.setOverlayVisible(true, getString(Res.string.streams_loading_subtitles))
            } else if (shouldSendSkipSegments) {
                StreamsRepository.setOverlayVisible(true, getString(Res.string.streams_loading_skip_segments))
            }
            val enrichedRequest = prepareExternalPlayerLaunch(
                request = baseRequest,
                type = launch.contentType ?: launch.parentMetaType,
                videoId = launch.videoId ?: launch.parentMetaId,
                contentId = launch.parentMetaId,
                forwardSubtitles = playerSettingsUiState.externalPlayerForwardSubtitles,
                sendSkipSegments = shouldSendSkipSegments,
                preferredLanguage = playerSettingsUiState.preferredSubtitleLanguage,
                secondaryLanguage = playerSettingsUiState.secondaryPreferredSubtitleLanguage,
                subtitleExtras = launch.subtitleExtras,
                onOverlayMessage = { message -> StreamsRepository.setOverlayVisible(true, message) },
            )
            StreamsRepository.setOverlayVisible(false)
            return when (
                val intentResult = ExternalPlayerPlatform.buildIntent(
                    request = enrichedRequest,
                    playerId = playerSettingsUiState.externalPlayerId,
                )
            ) {
                is ExternalPlayerIntentResult.Success -> {
                    val launched = launchExternalPlayer(intentResult)
                    if (!launched) {
                        NuvioToastController.show(externalPlayerFailedText)
                    }
                    launched
                }
                ExternalPlayerIntentResult.NotConfigured -> {
                    NuvioToastController.show(externalPlayerNotConfiguredText)
                    false
                }
                ExternalPlayerIntentResult.Failed -> {
                    NuvioToastController.show(externalPlayerFailedText)
                    false
                }
            }
        }

        fun openDownloadedItem(item: DownloadItem) {
            val sourceUrl = DownloadsRepository.playableLocalFileUri(item) ?: return
            val resumeEntry = item.videoId
                .takeIf { it.isNotBlank() }
                ?.let(WatchProgressRepository::progressForVideo)
                ?.takeIf { it.isResumable }

            val playerLaunch = PlayerLaunch(
                profileId = activePlaybackProfileId,
                title = item.title,
                sourceUrl = sourceUrl,
                sourceHeaders = emptyMap(),
                sourceResponseHeaders = emptyMap(),
                externalSubtitles = DownloadSubtitles.localSubtitles(sourceUrl),
                streamType = null,
                logo = item.logo,
                poster = item.poster,
                background = item.background,
                seasonNumber = item.seasonNumber,
                episodeNumber = item.episodeNumber,
                episodeTitle = item.episodeTitle,
                episodeThumbnail = item.episodeThumbnail,
                streamTitle = item.streamTitle,
                streamSubtitle = item.streamSubtitle,
                providerName = item.providerName,
                providerAddonId = item.providerAddonId,
                contentType = item.contentType,
                videoId = item.videoId,
                parentMetaId = item.parentMetaId,
                parentMetaType = item.parentMetaType,
                initialPositionMs = resumeEntry?.lastPositionMs?.takeIf { it > 0L } ?: 0L,
                initialProgressFraction = resumeEntry?.progressFraction?.takeIf { it > 0f },
            )
            if (playerSettingsUiState.externalPlayerEnabled) {
                coroutineScope.launch { openExternalPlayback(playerLaunch) }
                return
            }
            val launchId = PlayerLaunchStore.put(playerLaunch)
            navController.navigate(PlayerRoute(launchId = launchId, title = playerLaunch.title))
        }

        fun openExternalStreamUrl(url: String): Boolean {
            if (!com.nuvio.app.features.streams.isExternalWebLink(url)) {
                NuvioToastController.show(failedOpenBrowserText)
                return false
            }
            if (Go3Playback.isWatchUrl(url) && Go3Playback.open != null) {
                val opened = Go3Playback.open?.invoke(Go3Playback.Request(url)) == true
                if (!opened) NuvioToastController.show("Go3 player unavailable. Check the Go3 runtime configuration.")
                return opened
            }
            val opened = runCatching {
                uriHandler.openUri(url)
            }.isSuccess
            if (!opened) {
                NuvioToastController.show(failedOpenBrowserText)
            }
            return opened
        }

        suspend fun launchCloudLibraryFile(
            item: CloudLibraryItem,
            file: CloudLibraryFile,
            resumePositionMs: Long? = null,
            resumeProgressFraction: Float? = null,
            startFromBeginning: Boolean = false,
        ): Boolean {
            return when (
                val resolved = CloudLibraryRepository.resolvePlayback(
                    item = item,
                    file = file,
                )
            ) {
                is CloudLibraryPlaybackResult.Success -> {
                    val playbackTitle = resolved.filename
                        ?.takeIf { it.isNotBlank() }
                        ?: file.name.ifBlank { item.name }
                    val playerLaunch = PlayerLaunch(
                        profileId = activePlaybackProfileId,
                        title = playbackTitle,
                        sourceUrl = resolved.url,
                        streamTitle = playbackTitle,
                        streamSubtitle = item.name.takeIf { it != playbackTitle },
                        providerName = item.providerName,
                        providerAddonId = "cloud:${item.providerId}",
                        poster = item.providerPosterUrl(),
                        contentType = CloudLibraryContentType,
                        videoId = item.playbackVideoId(file),
                        parentMetaId = item.stableKey,
                        parentMetaType = CloudLibraryContentType,
                        initialPositionMs = if (startFromBeginning) 0L else (resumePositionMs ?: 0L),
                        initialProgressFraction = if (startFromBeginning) null else resumeProgressFraction,
                    )
                    if (externalPlayerSupported && playerSettingsUiState.externalPlayerEnabled) {
                        openExternalPlayback(playerLaunch)
                        true
                    } else {
                        val launchId = PlayerLaunchStore.put(playerLaunch)
                        navController.navigate(PlayerRoute(launchId = launchId, title = playerLaunch.title))
                        true
                    }
                }

                else -> false
            }
        }

        fun launchPlaybackWithDownloadPreference(
            type: String,
            videoId: String,
            parentMetaId: String,
            parentMetaType: String,
            title: String,
            logo: String?,
            poster: String?,
            background: String?,
            seasonNumber: Int?,
            episodeNumber: Int?,
            episodeTitle: String?,
            episodeThumbnail: String?,
            pauseDescription: String?,
            resumePositionMs: Long?,
            resumeProgressFraction: Float?,
            manualSelection: Boolean,
            startFromBeginning: Boolean,
            downloadMode: Boolean = false,
        ) {
            val targetResumePositionMs = if (startFromBeginning) 0L else (resumePositionMs ?: 0L)
            val targetResumeProgressFraction = if (startFromBeginning) null else resumeProgressFraction

            if (!manualSelection && AppFeaturePolicy.downloadsEnabled) {
                val downloadedItem = DownloadsRepository.findPlayableDownload(
                    parentMetaId = parentMetaId,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    videoId = videoId,
                )
                val localSourceUrl = downloadedItem?.let(DownloadsRepository::playableLocalFileUri)
                if (!localSourceUrl.isNullOrBlank()) {
                    val playerLaunch = PlayerLaunch(
                        profileId = activePlaybackProfileId,
                        title = title,
                        sourceUrl = localSourceUrl,
                        sourceHeaders = emptyMap(),
                        sourceResponseHeaders = emptyMap(),
                        externalSubtitles = DownloadSubtitles.localSubtitles(localSourceUrl),
                        logo = logo,
                        poster = poster,
                        background = background,
                        seasonNumber = seasonNumber,
                        episodeNumber = episodeNumber,
                        episodeTitle = episodeTitle,
                        episodeThumbnail = episodeThumbnail,
                        streamTitle = downloadedItem.streamTitle.ifBlank { title },
                        streamSubtitle = downloadedItem.streamSubtitle,
                        pauseDescription = pauseDescription,
                        providerName = downloadedItem.providerName.ifBlank { downloadedProviderLabel },
                        providerAddonId = downloadedItem.providerAddonId,
                        contentType = type,
                        videoId = videoId,
                        parentMetaId = parentMetaId,
                        parentMetaType = parentMetaType,
                        initialPositionMs = targetResumePositionMs,
                        initialProgressFraction = targetResumeProgressFraction,
                    )
                    if (externalPlayerSupported && playerSettingsUiState.externalPlayerEnabled) {
                        coroutineScope.launch { openExternalPlayback(playerLaunch) }
                        return
                    }
                    val launchId = PlayerLaunchStore.put(playerLaunch)
                    navController.navigate(PlayerRoute(launchId = launchId, title = playerLaunch.title))
                    return
                }
            }

            if (!PlaybackAvailability.current().canStream(type, videoId)) {
                NuvioToastController.show(playbackUnavailableMessage)
                return
            }

            val streamLaunchId = StreamLaunchStore.put(
                StreamLaunch(
                    profileId = activePlaybackProfileId,
                    type = type,
                    videoId = videoId,
                    parentMetaId = parentMetaId,
                    parentMetaType = parentMetaType,
                    title = title,
                    logo = logo,
                    poster = poster,
                    background = background,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    episodeThumbnail = episodeThumbnail,
                    pauseDescription = pauseDescription,
                    resumePositionMs = if (startFromBeginning) 0L else resumePositionMs,
                    resumeProgressFraction = targetResumeProgressFraction,
                    manualSelection = manualSelection,
                    startFromBeginning = startFromBeginning,
                    downloadMode = downloadMode,
                ),
            )
            if (isDesktop) com.nuvio.app.core.ui.NavLayerExitHold.arm()
            navController.navigate(
                StreamRoute(launchId = streamLaunchId, title = title),
            )
        }

        fun openPartyMedia(media: PartyMedia) {
            if (navController.currentRoute is PlayerRoute) navController.popBackStack()
            val partyPositionMs = PartyRepository.playback.value
                ?.takeIf { it.mediaKey == null || it.mediaKey == media.key }
                ?.let { PartySync.expectedPositionMs(it, PartyRepository.nowMs()) }
            // Before anyone plays, the host starts from their own progress (the lobby says "Starts from
            // 18:22") and through Quick pick or autoplay; guests keep the source list, which shows the
            // host's shared stream.
            val isHost = PartyRepository.state.value.party?.isHost == true
            val ownProgress = if (partyPositionMs == null && isHost) {
                WatchProgressRepository.progressForVideo(media.videoId ?: media.metaId, media.metaId, media.season, media.episode)
                    ?.takeUnless { it.isEffectivelyCompleted }
            } else {
                null
            }
            val resumePositionMs = partyPositionMs ?: ownProgress?.lastPositionMs?.takeIf { it > 0L }
            val resumeFraction = if (partyPositionMs == null) storedResumeFraction(resumePositionMs, ownProgress) else null
            launchPlaybackWithDownloadPreference(
                type = media.type,
                videoId = media.videoId ?: media.metaId,
                parentMetaId = media.metaId,
                parentMetaType = media.metaType,
                title = media.title,
                logo = media.logo,
                poster = media.poster,
                background = media.background,
                seasonNumber = media.season,
                episodeNumber = media.episode,
                episodeTitle = media.episodeTitle,
                episodeThumbnail = null,
                pauseDescription = null,
                resumePositionMs = resumePositionMs,
                resumeProgressFraction = resumeFraction,
                manualSelection = !isHost,
                startFromBeginning = resumePositionMs == null && resumeFraction == null,
            )
        }

        fun contentPlayAction(startFromBeginning: Boolean): ContentPlayAction =
            { type, videoId, parentMetaId, parentMetaType, title, logo, poster, background, seasonNumber, episodeNumber, episodeTitle, episodeThumbnail, pauseDescription, resumePositionMs ->
                launchPlaybackWithDownloadPreference(
                    type = type,
                    videoId = videoId,
                    parentMetaId = parentMetaId,
                    parentMetaType = parentMetaType,
                    title = title,
                    logo = logo,
                    poster = poster,
                    background = background,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    episodeThumbnail = episodeThumbnail,
                    pauseDescription = pauseDescription,
                    resumePositionMs = resumePositionMs,
                    resumeProgressFraction = if (startFromBeginning) null else storedResumeFraction(
                        resumePositionMs,
                        WatchProgressRepository.progressForVideo(videoId, parentMetaId, seasonNumber, episodeNumber),
                    ),
                    manualSelection = false,
                    startFromBeginning = startFromBeginning,
                )
            }

        val onPlay = contentPlayAction(startFromBeginning = false)
        val onRestartPlayback = contentPlayAction(startFromBeginning = true)

        val onPlayManually: ContentPlayAction =
            { type, videoId, parentMetaId, parentMetaType, title, logo, poster, background, seasonNumber, episodeNumber, episodeTitle, episodeThumbnail, pauseDescription, resumePositionMs ->
                launchPlaybackWithDownloadPreference(
                    type = type,
                    videoId = videoId,
                    parentMetaId = parentMetaId,
                    parentMetaType = parentMetaType,
                    title = title,
                    logo = logo,
                    poster = poster,
                    background = background,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    episodeThumbnail = episodeThumbnail,
                    pauseDescription = pauseDescription,
                    resumePositionMs = resumePositionMs,
                    resumeProgressFraction = storedResumeFraction(
                        resumePositionMs,
                        WatchProgressRepository.progressForVideo(videoId, parentMetaId, seasonNumber, episodeNumber),
                    ),
                    manualSelection = true,
                    startFromBeginning = false,
                )
            }

        // Details' Download: the Sources sheet for that episode or film, where a source is downloaded.
        val onDownloadManually: ContentPlayAction =
            { type, videoId, parentMetaId, parentMetaType, title, logo, poster, background, seasonNumber, episodeNumber, episodeTitle, episodeThumbnail, pauseDescription, _ ->
                launchPlaybackWithDownloadPreference(
                    type = type,
                    videoId = videoId,
                    parentMetaId = parentMetaId,
                    parentMetaType = parentMetaType,
                    title = title,
                    logo = logo,
                    poster = poster,
                    background = background,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    episodeThumbnail = episodeThumbnail,
                    pauseDescription = pauseDescription,
                    resumePositionMs = null,
                    resumeProgressFraction = null,
                    manualSelection = true,
                    startFromBeginning = true,
                    downloadMode = true,
                )
            }

        LaunchedEffect(Unit) {
            if (!ownsAppRuntime) return@LaunchedEffect
            PartyRepository.events.collect { event ->
                NuvioToastController.show(event.message())
            }
        }

        val onCatalogClick: (HomeCatalogSection) -> Unit = { section ->
            val seasonal = section.target as? CatalogTarget.Seasonal
            val seasonalFolder = seasonal?.let { target ->
                CollectionRepository.getCollection(com.nuvio.app.features.collection.SeasonalCollection.ID)
                    ?.folders?.firstOrNull { it.seasonalThemeId == target.themeId }
            }
            if (seasonalFolder != null) {
                navController.navigate(FolderDetailRoute(
                    collectionId = com.nuvio.app.features.collection.SeasonalCollection.ID,
                    folderId = seasonalFolder.id, title = seasonalFolder.title))
            } else {
                val launchId = CatalogLaunchStore.put(
                    CatalogLaunch(
                        title = section.title,
                        subtitle = section.subtitle,
                        target = section.target,
                        fromCollectionFolder = navController.currentRoute is FolderDetailRoute ||
                            navController.currentRoute is StreamingProviderRoute,
                    ),
                )
                navController.navigate(
                    CatalogRoute(
                        launchId = launchId,
                        title = section.title,
                        subtitle = section.subtitle,
                    ),
                )
            }
        }

        val librarySectionSubtitle = when (librarySourceMode) {
            LibrarySourceMode.LOCAL -> stringResource(Res.string.compose_catalog_subtitle_library)
            LibrarySourceMode.TRAKT -> stringResource(Res.string.compose_catalog_subtitle_trakt_library)
            LibrarySourceMode.SIMKL -> stringResource(Res.string.compose_catalog_subtitle_simkl_library)
                                    LibrarySourceMode.MDBLIST -> stringResource(Res.string.library_mdblist_title)
            LibrarySourceMode.WETRAKR -> stringResource(Res.string.library_wetrakr_title)
        }

        val resolveLibrarySectionTitle = rememberLibrarySectionTitleResolver()

        val onLibrarySectionViewAllClick: (LibrarySection, LibrarySortOption) -> Unit = { section, sortOption ->
            val sectionTitle = resolveLibrarySectionTitle(section.type, section.displayTitle)
            val launchId = CatalogLaunchStore.put(
                CatalogLaunch(
                    title = sectionTitle,
                    subtitle = librarySectionSubtitle,
                    target = CatalogTarget.Library(
                        contentType = section.items.firstOrNull()?.type ?: "movie",
                        sectionType = section.type,
                        sortOption = sortOption,
                    ),
                ),
            )
            navController.navigate(
                CatalogRoute(
                    launchId = launchId,
                    title = sectionTitle,
                    subtitle = librarySectionSubtitle,
                ),
            )
        }

        fun canPlayContinueWatching(item: ContinueWatchingItem): Boolean =
            item.isCloudLibraryContinueWatchingItem() || playbackAvailability.canPlay(
                type = item.parentMetaType,
                videoId = item.videoId,
                parentMetaId = item.parentMetaId,
                seasonNumber = item.seasonNumber,
                episodeNumber = item.episodeNumber,
            )

        fun canSelectContinueWatchingStreams(item: ContinueWatchingItem): Boolean =
            !item.isCloudLibraryContinueWatchingItem() &&
                playbackAvailability.canStream(item.parentMetaType, item.videoId)

        val openContinueWatching: (ContinueWatchingItem, Boolean, Boolean) -> Unit = { item, manualSelection, startFromBeginning ->
            resumePromptItem = null
            if (item.isCloudLibraryContinueWatchingItem()) {
                coroutineScope.launch {
                    when (
                        val lookup = CloudLibraryRepository.findPlaybackTargetForProgressResult(
                            contentId = item.parentMetaId,
                            videoId = item.videoId,
                        )
                    ) {
                        is CloudLibraryPlaybackTargetLookupResult.Found -> {
                            val launched = launchCloudLibraryFile(
                                item = lookup.target.item,
                                file = lookup.target.file,
                                resumePositionMs = item.resumePositionMs,
                                resumeProgressFraction = item.resumeProgressFraction,
                                startFromBeginning = startFromBeginning,
                            )
                            if (!launched) {
                                NuvioToastController.show(cloudLibraryPlayFailedText)
                            }
                        }

                        CloudLibraryPlaybackTargetLookupResult.Disabled -> {
                            NuvioToastController.show(cloudLibraryPlayDisabledText)
                        }

                        is CloudLibraryPlaybackTargetLookupResult.NotConnected -> {
                            val providerName = lookup.providerName?.takeIf { it.isNotBlank() }
                            NuvioToastController.show(
                                providerName?.let { name ->
                                    getString(Res.string.cloud_library_play_provider_not_connected, name)
                                }
                                    ?: cloudLibraryPlayNotConnectedText,
                            )
                        }

                        CloudLibraryPlaybackTargetLookupResult.NotFound -> {
                            NuvioToastController.show(cloudLibraryPlayFailedText)
                        }
                    }
                }
            } else {
                launchPlaybackWithDownloadPreference(
                    type = item.parentMetaType,
                    videoId = item.videoId,
                    parentMetaId = item.parentMetaId,
                    parentMetaType = item.parentMetaType,
                    title = item.title,
                    logo = item.logo,
                    poster = item.poster,
                    background = item.background,
                    seasonNumber = item.seasonNumber,
                    episodeNumber = item.episodeNumber,
                    episodeTitle = item.episodeTitle,
                    episodeThumbnail = item.episodeThumbnail,
                    pauseDescription = item.pauseDescription,
                    resumePositionMs = item.resumePositionMs,
                    resumeProgressFraction = item.resumeProgressFraction,
                    manualSelection = manualSelection,
                    startFromBeginning = startFromBeginning,
                )
            }
        }

        val onContinueWatchingClick: (ContinueWatchingItem) -> Unit = { item ->
            if (
                !item.isCloudLibraryContinueWatchingItem() &&
                continueWatchingPreferencesUiState.clickAction.opensDetails(item)
            ) {
                navController.navigate(
                    DetailRoute(
                        type = item.parentMetaType,
                        id = item.parentMetaId,
                        title = item.title,
                    ),
                )
            } else {
                openContinueWatching(item, false, false)
            }
        }

        val onContinueWatchingStartFromBeginning: (ContinueWatchingItem) -> Unit = { item ->
            openContinueWatching(item, false, true)
        }

        val onContinueWatchingPlayManually: (ContinueWatchingItem) -> Unit = { item ->
            openContinueWatching(item, true, false)
        }

        val onContinueWatchingRemove: (ContinueWatchingItem) -> Unit = { item ->
            continueWatchingDisintegrationRequests.arm(continueWatchingItemKey(item))
            if (item.isNextUp) {
                ContinueWatchingPreferencesRepository.addDismissedNextUpKey(
                    nextUpDismissKey(
                        item.parentMetaId,
                        item.nextUpSeedSeasonNumber,
                        item.nextUpSeedEpisodeNumber,
                    ),
                )
            } else {
                WatchProgressRepository.removeProgress(contentId = item.parentMetaId)
            }
        }

        val onContinueWatchingMarkWatched: (ContinueWatchingItem) -> Unit = { item ->
            continueWatchingDisintegrationRequests.arm(continueWatchingItemKey(item))
            WatchingActions.markContinueWatchingWatched(item)
        }

        val onContinueWatchingDetails: (ContinueWatchingItem) -> Unit = { item ->
            navController.navigate(
                DetailRoute(
                    type = item.parentMetaType,
                    id = item.parentMetaId,
                    title = item.title,
                ),
            )
        }

        val onContinueWatchingLongPress: (ContinueWatchingItem) -> Unit = { item ->
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
            val zoomAnchor = PosterZoomAnchorHolder.consume()
            selectedContinueWatchingZoomAnchor = zoomAnchor
            selectedContinueWatchingForActions = item
        }

        val onSavedFilmLongPress: (com.nuvio.app.features.home.components.HomeSavedFilm) -> Unit = { film ->
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
            selectedSavedFilmAnchor = PosterZoomAnchorHolder.consume()
            selectedSavedFilm = film
        }

        fun selectDetailNavigationTab(tab: AppScreenTab) {
            if (desktopHistory != null) {
                navController.selectDesktopTab(tab, resetToRoot = true)
            } else {
                navController.navigate(TabsRoute) {
                    popUpTo<TabsRoute>()
                    launchSingleTop = true
                }
                handleRootTabClick(tab)
            }
        }

        val selectNavigationProfile: (com.nuvio.app.features.profiles.NuvioProfile) -> Unit = { profile ->
            navController.clearForwardHistory()
            profileSwitchLoading = true
            NativeTabBridge.publishTabBarVisible(false)
            if (isDesktop && currentRoute !is TabsRoute) {
                selectDetailNavigationTab(AppScreenTab.Home)
            } else {
                activateTab(AppScreenTab.Home)
            }
            coroutineScope.launch {
                try {
                    ProfileRepository.switchToProfile(profile.profileIndex)
                    warmProfileBoundRepositories()
                    withContext(Dispatchers.Default) {
                        SyncManager.pullAllForProfile(profile.profileIndex)
                    }
                    delay(300)
                } finally {
                    profileSwitchLoading = false
                }
            }
        }

        @Composable
        fun CollectionNavigationFrame(route: AppRoute, content: @Composable () -> Unit) {
            DetailNavigationFrame(
                route = route,
                selectedTab = selectedTab,
                onTabSelected = ::selectDetailNavigationTab,
                onProfileSelected = selectNavigationProfile,
                onAddProfileRequested = onAddProfile,
                content = content,
            )
        }

        // Desktop has no system back, so mouse Back joins Esc in Compose's window back
        // dispatcher; open dialogs then take it before screen-level handlers.
        val mouseBackInput = remember { DirectNavigationEventInput() }
        if (isDesktop) {
            val navigationEventDispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
            DisposableEffect(navigationEventDispatcher) {
                navigationEventDispatcher?.addInput(mouseBackInput)
                onDispose { navigationEventDispatcher?.removeInput(mouseBackInput) }
            }
        }

        PlatformBackHandler(
            enabled = desktopHistory != null && currentRoute is TabsRoute && navController.canPopBackStack(),
            onBack = { navController.popBackStack() },
        )

        AppUpdaterHost(
            controller = appUpdaterController,
            modifier = Modifier.fillMaxSize(),
        ) {
            DesktopHistoryNavigationHost(
                enabled = currentRoute !is PlayerRoute && selectedPosterActionTarget == null && featurePosterOverlay.content == null,
                canGoBack = navController.canPopBackStack(),
                canGoForward = navController.canGoForward,
                gestureResetKey = desktopHistory?.generation to desktopProfileIdentity,
                onBack = {
                    if (navController.currentRoute is PersonDetailRoute) mouseBackInput.backCompleted()
                    else navController.popBackStack()
                },
                onForward = { navController.goForward() },
            ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.nuvio.colors.background)
                    .then(
                        if (startedUnderIntro && !homeLaidOut) Modifier.onGloballyPositioned { homeLaidOut = true }
                        else Modifier,
                    )
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Press) {
                                    if (!event.changes.any { it.isConsumed }) {
                                        if (event.isMouseBackButton) {
                                            event.changes.forEach { it.consume() }
                                            if (isDesktop) {
                                                mouseBackInput.backCompleted()
                                            } else {
                                                navController.popBackStack()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
            ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (selectedPosterActionTarget != null || selectedContinueWatchingZoomAnchor != null || featurePosterOverlay.content != null) {
                            Modifier.hazeSource(state = posterOverlayHazeState)
                        } else {
                            Modifier
                        },
                    )
                    .background(MaterialTheme.nuvio.colors.background),
            ) {
            val verticalBarPadding = LocalVerticalBarPadding.current
            val drawsUnderVerticalBar = currentRoute.drawsUnderVerticalBar(selectedTab)
            SharedTransitionLayout {
                CompositionLocalProvider(
                    LocalPosterClickAnchor provides if (posterNavigationEnabled) posterNavigation::prepare else null,
                    LocalUseNativeNavigation provides useNativeNavigation,
                    LocalHistorySource provides historySource,
                    com.nuvio.app.features.favorites.LocalFavoritesAvailable provides favoritesAvailable.value,
                    LocalPosterZoomOverlayHost provides featurePosterOverlay,
                    LocalNativeNavigationBarHidden provides (currentRoute?.hidesNavigationBar == true),
                    LocalTrailerReelsLauncher provides if (isDesktop) {
                        { item -> navController.navigate(trailerReelsRoute(item)) }
                    } else {
                        null
                    },
                    LocalVerticalBarPadding provides if (drawsUnderVerticalBar) verticalBarPadding else PaddingValues(),
                ) {
                val navigateBack = {
                    val routeAtRequest = navController.currentRoute
                    dispatchNavigationBack(
                        isPlayerRoute = routeAtRequest is PlayerRoute,
                        playerBack = registeredPlayerSystemBack
                            ?.takeIf { (route, _) -> route == routeAtRequest }
                            ?.second,
                        pop = {
                            // A top-level tab has nothing to pop, so Back used to do nothing
                            // there. Treat it as "return to Home" instead.
                            if (!navController.popBackStack()) {
                                activateTab(AppScreenTab.Home)
                            }
                        },
                    )
                }

                // Home's poster Quick look and its strip's trailer, drawn above navigation.
                com.nuvio.app.features.home.components.PosterQuickLookHost(
                    onPlay = onPlay,
                    openMeta = { item -> navController.navigate(DetailRoute(type = item.type, id = item.id, title = item.name)) },
                )

                PlatformEscapeShortcut {
                    if (AppKeyboardShortcuts.overlayEscape?.invoke() == true) return@PlatformEscapeShortcut
                    val handledBySearch = currentRoute is TabsRoute && selectedTab == AppScreenTab.Search &&
                        selectedPosterActionTarget == null && featurePosterOverlay.content == null &&
                        AppKeyboardShortcuts.searchEscape?.invoke() == true
                    if (!handledBySearch) navigateBack()
                }

                ControllerNavigationHost(
                    currentRoute = currentRoute,
                    selectedTab = selectedTab,
                    onBack = {
                        navigateBack()
                        true
                    },
                )

                val pageTransitionStyle by remember {
                    com.nuvio.app.features.settings.ThemeSettingsRepository.ensureLoaded()
                    com.nuvio.app.features.settings.ThemeSettingsRepository.pageTransition
                }.collectAsStateWithLifecycle()
                val shellBackdropMode by remember {
                    com.nuvio.app.features.settings.ThemeSettingsRepository.shellBackdrop
                }.collectAsStateWithLifecycle()
                // Downloads on desktop: the shared bar and a frosted sidebar over its own backdrop, with
                // the nav-layer scope so its background and content animate like Person's.
                @Composable
                fun DownloadsFrame(route: Any, content: @Composable () -> Unit) {
                    CompositionLocalProvider(
                        com.nuvio.app.core.ui.LocalNavLayerScope provides LocalNavAnimatedContentScope.current,
                        com.nuvio.app.core.ui.LocalNavTransitionStyle provides pageTransitionStyle,
                        com.nuvio.app.core.ui.LocalShellBackdropMode provides shellBackdropMode,
                    ) {
                        DetailNavigationFrame(
                            route = route,
                            selectedTab = selectedTab,
                            onTabSelected = ::selectDetailNavigationTab,
                            onProfileSelected = selectNavigationProfile,
                            onAddProfileRequested = onAddProfile,
                            frostedSidebar = shellBackdropMode != com.nuvio.app.core.ui.ShellBackdropMode.Solid,
                            sidebarHandedOff = currentRoute is TabsRoute && selectedTab in com.nuvio.app.core.ui.ShellBackdropTabs,
                            content = content,
                        )
                    }
                }
                NavDisplay(
                    backStack = navBackStack,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (drawsUnderVerticalBar) PaddingValues() else verticalBarPadding),
                    onBack = navigateBack,
                    entryDecorators = listOf(
                        rememberHistorySavedStateDecorator<NavKey>(desktopHistory),
                        routeDisposalDecorator,
                    ),
                    sharedTransitionScope = this@SharedTransitionLayout,
                    entryProvider = entryProvider<NavKey> {
                entry<TabsRoute> {
                    val tabsRouteActiveState = rememberUpdatedState(currentRoute is TabsRoute)
                    // Screens inside the tabs (Search) animate their own layers when a detail opens over them.
                    CompositionLocalProvider(
                        com.nuvio.app.core.ui.LocalNavLayerScope provides LocalNavAnimatedContentScope.current,
                        com.nuvio.app.core.ui.LocalNavTransitionStyle provides pageTransitionStyle,
                        com.nuvio.app.core.ui.LocalShellBackdropMode provides shellBackdropMode,
                        LocalShellMenuSurfaceHolder provides shellMenuSurface,
                    ) {
                    MainTabsDestination(
                        selectedTab = selectedTab,
                        // Reveal the normal loading, empty and offline states without reporting
                        // the catalog ready to startup effects that actually depend on its data.
                        initialHomeReady = initialHomeReady || revealLoadingHome,
                        rootRouteActive = currentRoute is TabsRoute,
                        sidebarHandedOff = currentRoute is PersonDetailRoute &&
                            shellBackdropMode != com.nuvio.app.core.ui.ShellBackdropMode.Solid,
                        useTabletFloatingTabBar = useTabletFloatingTabBar,
                        useNativeNavigation = useNativeNavigation,
                        useNativeTabBar = useNativeTabBar,
                        liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                        liquidGlassNativeTabBarEnabled = liquidGlassNativeTabBarEnabled,
                        desktopNavigationLayout = desktopNavigationLayout,
                        requests = remember(
                            homeScrollToTopRequests,
                            searchScrollToTopRequests,
                            libraryScrollToTopRequests,
                            settingsRootActionRequests,
                        ) {
                            AppTabRequests(
                                homeScrollToTopRequests = homeScrollToTopRequests,
                                searchScrollToTopRequests = searchScrollToTopRequests,
                                libraryScrollToTopRequests = libraryScrollToTopRequests,
                                settingsRootActionRequests = settingsRootActionRequests,
                            )
                        },
                        state = remember(
                            searchListState,
                            searchDiscoverySession,
                            appContentGeneration,
                            activeProfileIndex,
                            searchFocusRequestCount,
                            tabsRouteActiveState,
                            libraryDisintegrationRequests.current,
                            continueWatchingDisintegrationRequests.current,
                            requestedSettingsPageName,
                            desktopHistory?.current?.settingsPage?.name,
                            desktopHistory?.current?.settingsCategory?.name,
                        ) {
                            AppTabState(
                                searchListState = searchListState,
                                searchDiscoverySession = searchDiscoverySession,
                                homeContentGeneration = appContentGeneration,
                                profileId = activeProfileIndex,
                                searchFocusRequestCount = searchFocusRequestCount,
                                tabsRouteActiveState = tabsRouteActiveState,
                                libraryDisintegrationRequest = libraryDisintegrationRequests.current,
                                continueWatchingDisintegrationRequest = continueWatchingDisintegrationRequests.current,
                                requestedSettingsPageName = requestedSettingsPageName,
                                desktopSettingsPageName = desktopHistory?.current?.settingsPage?.name,
                                desktopSettingsCategoryName = desktopHistory?.current?.settingsCategory?.name,
                            )
                        },
                        actions = { isTabletLayout ->
                            AppTabActions(
                                onCatalogClick = onCatalogClick,
                                onPosterClick = navController::openPreview,
                                onPosterLongClick = { meta ->
                                    openPosterActions(PosterActionTarget(preview = meta))
                                },
                                onSearchPersonClick = { person ->
                                    navController.navigate(
                                        PersonDetailRoute(
                                            personId = person.tmdbId,
                                            personName = person.name,
                                            personPhoto = person.profilePhoto,
                                            preferCrew = person.isDirector,
                                        ),
                                    )
                                },
                                onHomePosterLongClick = { shelfKey, meta ->
                                    openPosterActions(PosterActionTarget(preview = meta, homeShelfKey = shelfKey))
                                },
                                onLibraryPosterClick = { item ->
                                    navController.navigate(
                                        DetailRoute(type = item.type, id = item.id, title = item.name),
                                    )
                                },
                                onLibraryPosterLongClick = { item, section ->
                                    openPosterActions(
                                        PosterActionTarget(
                                            preview = item.toMetaPreview(),
                                            libraryItem = item,
                                            libraryListKey = section.type,
                                        ),
                                    )
                                },
                                onLibrarySectionViewAllClick = onLibrarySectionViewAllClick,
                                onCloudFilePlay = { item, file ->
                                    coroutineScope.launch {
                                        val resumeItem = WatchProgressRepository
                                            .progressForVideo(
                                                videoId = item.playbackVideoId(file),
                                                parentMetaId = item.id,
                                            )
                                            ?.takeIf { it.isResumable }
                                            ?.toContinueWatchingItem()
                                        if (
                                            !launchCloudLibraryFile(
                                                item = item,
                                                file = file,
                                                resumePositionMs = resumeItem?.resumePositionMs,
                                                resumeProgressFraction = resumeItem?.resumeProgressFraction,
                                            )
                                        ) {
                                            NuvioToastController.show(cloudLibraryPlayFailedText)
                                        }
                                    }
                                },
                                onStreamingCountrySettings = {
                                    val page = "ContentDiscovery"
                                    when {
                                        desktopHistory != null -> navController.openDesktopSettings(page)
                                        useNativeNavigation && !isTabletLayout -> {
                                            activateTab(AppScreenTab.Settings)
                                            navController.navigate(SettingsPageRoute(page, streamingCountryPageTitle))
                                        }
                                        else -> {
                                            requestedSettingsPageName = page
                                            activateTab(AppScreenTab.Settings)
                                        }
                                    }
                                },
                                onConnectCloudClick = {
                                    if (useNativeNavigation && !isTabletLayout) {
                                        activateTab(AppScreenTab.Settings)
                                        navController.navigate(
                                            SettingsPageRoute(
                                                pageName = "Debrid",
                                                title = debridSettingsTitle,
                                            )
                                        )
                                    } else {
                                        requestedSettingsPageName = "Debrid"
                                        activateTab(AppScreenTab.Settings)
                                    }
                                },
                                onLibraryPlay = { item ->
                                    if (item.type == "movie") {
                                        onPlay(
                                            item.type, item.id, item.id, item.type, item.name, item.logo, item.poster, item.banner,
                                            null, null, null, null, item.description, null,
                                        )
                                    } else {
                                        navController.navigate(DetailRoute(type = item.type, id = item.id, title = item.name))
                                    }
                                },
                                onConnectTrackingClick = {
                                    when {
                                        // Desktop's Integrations page has no trackers: they are on Tracking.
                                        desktopHistory != null -> navController.openDesktopSettings(com.nuvio.app.features.settings.SettingsPage.TraktAuthentication.name)
                                        useNativeNavigation && !isTabletLayout -> {
                                            activateTab(AppScreenTab.Settings)
                                            navController.navigate(SettingsPageRoute(pageName = "Integrations", title = integrationsSettingsTitle))
                                        }
                                        else -> {
                                            requestedSettingsPageName = "Integrations"
                                            activateTab(AppScreenTab.Settings)
                                        }
                                    }
                                },
                                onBrowseHomeClick = { activateTab(AppScreenTab.Home) },
                                onDownloadsClick = { navController.navigate(DownloadsRoute(downloadsTitle)) },
                                onContinueWatchingClick = onContinueWatchingClick,
                                onContinueWatchingLongPress = onContinueWatchingLongPress,
                                onContinueWatchingDetails = onContinueWatchingDetails,
                                onSavedFilmLongPress = onSavedFilmLongPress,
                                onSwitchProfile = onSwitchProfile,
                                onAddProfile = onAddProfile,
                                onDesktopSettingsPageChange = if (desktopHistory != null) {
                                    { page -> navController.openDesktopSettings(page) }
                                } else null,
                                onDesktopSettingsCategoryChange = if (desktopHistory != null) {
                                    { category -> navController.openDesktopSettings("Root", category) }
                                } else null,
                                onDesktopSettingsBack = if (desktopHistory != null) {
                                    { navController.popBackStack() }
                                } else null,
                                onSettingsPageClick = if (useNativeNavigation && !isTabletLayout) {
                                    { pageName, title ->
                                        navController.navigate(SettingsPageRoute(pageName, title))
                                    }
                                } else {
                                    null
                                },
                                onHomescreenSettingsClick = { navController.navigate(HomescreenSettingsRoute(homescreenSettingsTitle)) },
                                onMetaScreenSettingsClick = { navController.navigate(MetaScreenSettingsRoute(metaScreenSettingsTitle)) },
                                onContinueWatchingSettingsClick = { navController.navigate(ContinueWatchingSettingsRoute(continueWatchingSettingsTitle)) },
                                onAddonsSettingsClick = { navController.navigate(AddonsSettingsRoute(addonsSettingsTitle)) },
                                onPluginsSettingsClick = {
                                    if (AppFeaturePolicy.pluginsEnabled) {
                                        navController.navigate(PluginsSettingsRoute(pluginsSettingsTitle))
                                    }
                                },
                                onAccountSettingsClick = { navController.navigate(AccountSettingsRoute(accountSettingsTitle)) },
                                onSupportersContributorsSettingsClick = {
                                    if (AppFeaturePolicy.supportersContributorsPageEnabled) {
                                        navController.navigate(SupportersContributorsSettingsRoute(supportersSettingsTitle))
                                    }
                                },
                                onLicensesAttributionsSettingsClick = {
                                    navController.navigate(LicensesAttributionsSettingsRoute(licensesSettingsTitle))
                                },
                                onCheckForUpdatesClick = if (AppFeaturePolicy.inAppUpdaterEnabled) {
                                    {
                                        appUpdaterController.checkForUpdates(
                                            force = true,
                                            showNoUpdateFeedback = true,
                                        )
                                    }
                                } else {
                                    null
                                },
                                updaterState = appUpdaterController.uiState.takeIf { AppFeaturePolicy.inAppUpdaterEnabled },
                                onTestUpdateBannerClick = if (
                                    AppFeaturePolicy.inAppUpdaterEnabled && AppUpdaterPlatform.isDebugBuild
                                ) {
                                    appUpdaterController::showDebugTestUpdate
                                } else {
                                    null
                                },
                                onCollectionsSettingsClick = { navController.navigate(CollectionsRoute(collectionsTitle)) },
                                onNewCollectionSettingsClick = {
                                    navController.navigate(CollectionEditorRoute(collectionId = null, title = newCollectionTitle))
                                },
                                onWatchPartySettingsClick = { navController.navigate(PartyRoute(title = watchPartyTitle)) },
                                onSettingsProfileSelected = selectNavigationProfile,
                                onOpenWatchParty = { code -> navController.navigate(PartyRoute(code = code, title = watchPartyTitle)) },
                                onFolderClick = { collectionId, folderId ->
                                    val folderTitle = CollectionRepository.collections.value
                                        .firstOrNull { it.id == collectionId }
                                        ?.folders
                                        ?.firstOrNull { it.id == folderId }
                                        ?.title
                                        .orEmpty()
                                    // A service folder of the streaming collection opens the page Search's
                                    // provider tag shows; mobile has no tag page, so it keeps the folder view.
                                    val opensServicePage = isDesktop &&
                                        com.nuvio.app.features.collection.StreamingCollection.provider(collectionId, folderId) != null
                                    navController.navigate(
                                        if (opensServicePage) {
                                            StreamingProviderRoute(collectionId = collectionId, folderId = folderId, title = folderTitle)
                                        } else {
                                            FolderDetailRoute(
                                                collectionId = collectionId,
                                                folderId = folderId,
                                                title = folderTitle.ifBlank { collectionsTitle },
                                            )
                                        }
                                    )
                                },
                                onRequestedSettingsPageConsumed = {
                                    requestedSettingsPageName = null
                                },
                                onInitialHomeContentRendered = { initialHomeReady = true },
                            )
                        },
                        onBack = {
                            if (selectedTab != AppScreenTab.Home) {
                                activateTab(AppScreenTab.Home)
                            } else {
                                showExitConfirmation = !showExitConfirmation
                            }
                        },
                        onTabSelected = ::handleRootTabClick,
                        onProfileSelected = selectNavigationProfile,
                        onAddProfileRequested = onAddProfile,
                    )
                    }
                }
                entry<DetailRoute> { route ->
                    // The desktop Details board draws the ambient backdrop, so it follows the Background
                    // setting and gets the frosted sidebar the other backdrop pages have.
                    CompositionLocalProvider(
                        com.nuvio.app.core.ui.LocalShellBackdropMode provides shellBackdropMode,
                    ) {
                    DetailNavigationFrame(
                        route = route,
                        selectedTab = selectedTab,
                        onTabSelected = ::selectDetailNavigationTab,
                        onProfileSelected = selectNavigationProfile,
                        onAddProfileRequested = onAddProfile,
                        frostedSidebar = shellBackdropMode != com.nuvio.app.core.ui.ShellBackdropMode.Solid,
                        sidebarHandedOff = currentRoute is TabsRoute && selectedTab in com.nuvio.app.core.ui.ShellBackdropTabs,
                    ) {
                        DetailsDestination(
                            route = route,
                            navController = navController,
                            onPlay = onPlay,
                            onPlayManually = onPlayManually,
                            onRestartPlayback = onRestartPlayback,
                            onDownload = onDownloadManually.takeIf { AppFeaturePolicy.downloadsEnabled },
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = LocalNavAnimatedContentScope.current,
                        )
                    }
                    }
                }
                entry<PersonDetailRoute>(
                    // The entry switches instantly; Search and PersonDetailScreen animate their own layers
                    // (navTransitionLayer), so the app sidebar both entries draw stays still.
                    metadata = if (isDesktop) {
                        NavDisplay.transitionSpec { EnterTransition.None togetherWith ExitTransition.None } +
                            NavDisplay.popTransitionSpec { EnterTransition.None togetherWith ExitTransition.None }
                    } else {
                        emptyMap()
                    },
                ) { route ->
                    CompositionLocalProvider(
                        com.nuvio.app.core.ui.LocalNavLayerScope provides LocalNavAnimatedContentScope.current,
                        com.nuvio.app.core.ui.LocalNavTransitionStyle provides pageTransitionStyle,
                        com.nuvio.app.core.ui.LocalShellBackdropMode provides shellBackdropMode,
                    ) {
                    DetailNavigationFrame(
                        route = route,
                        selectedTab = selectedTab,
                        onTabSelected = ::selectDetailNavigationTab,
                        onProfileSelected = selectNavigationProfile,
                        onAddProfileRequested = onAddProfile,
                        frostedSidebar = shellBackdropMode != com.nuvio.app.core.ui.ShellBackdropMode.Solid,
                        sidebarHandedOff = currentRoute is TabsRoute && selectedTab in com.nuvio.app.core.ui.ShellBackdropTabs,
                    ) {
                        PersonDestination(
                            route = route,
                            navController = navController,
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = LocalNavAnimatedContentScope.current,
                        )
                    }
                    }
                }
                entry<EntityBrowseRoute>(
                    // On desktop this is the streaming service page's layout, hosted the same way:
                    // the entry switches instantly and the page animates its own layers.
                    metadata = if (isDesktop) {
                        NavDisplay.transitionSpec { EnterTransition.None togetherWith ExitTransition.None } +
                            NavDisplay.popTransitionSpec { EnterTransition.None togetherWith ExitTransition.None }
                    } else {
                        emptyMap()
                    },
                ) { route ->
                    CompositionLocalProvider(
                        com.nuvio.app.core.ui.LocalNavLayerScope provides LocalNavAnimatedContentScope.current,
                        com.nuvio.app.core.ui.LocalNavTransitionStyle provides pageTransitionStyle,
                        com.nuvio.app.core.ui.LocalShellBackdropMode provides shellBackdropMode,
                    ) {
                        DetailNavigationFrame(
                            route = route,
                            selectedTab = selectedTab,
                            onTabSelected = ::selectDetailNavigationTab,
                            onProfileSelected = selectNavigationProfile,
                            onAddProfileRequested = onAddProfile,
                            frostedSidebar = shellBackdropMode != com.nuvio.app.core.ui.ShellBackdropMode.Solid,
                            highlightHomeTab = false,
                        ) {
                            EntityDestination(route = route, navController = navController, onPosterLongClick = openPosterActions)
                        }
                    }
                }
                entry<StreamRoute>(
                    metadata = if (isDesktop) {
                        // The page it opens from stays fully drawn underneath until the opening
                        // (which appears once its backdrop has painted, ≤ 600 ms) covers it; fading
                        // both at once dipped through black.
                        // Drawn above the page it leaves (no clip, so the opening can cover the update banner).
                        NavDisplay.transitionSpec {
                            ContentTransform(
                                targetContentEnter = EnterTransition.None,
                                initialContentExit = fadeOut(animationSpec = tween(160, delayMillis = 820)),
                                targetContentZIndex = 1f,
                                sizeTransform = null,
                            )
                        } + NavDisplay.popTransitionSpec {
                            fadeIn(animationSpec = tween(160)) togetherWith
                                fadeOut(animationSpec = tween(160))
                        }
                    } else {
                        emptyMap()
                    },
                ) { route ->
                    val openingRevealGate = remember(route) { com.nuvio.app.features.player.OpeningRevealGate() }
                    var streamOpeningShown by remember(route) { mutableStateOf(false) }
                    if (isDesktop) com.nuvio.app.core.ui.NavLayerExitHold.While()
                    LaunchedEffect(openingRevealGate) {
                        delay(650)
                        openingRevealGate.ready = true
                    }
                    val openingRevealAlpha by animateFloatAsState(
                        targetValue = if (!isDesktop || openingRevealGate.ready) 1f else 0f,
                        animationSpec = tween(160),
                        label = "streamRouteReveal",
                    )
                    // The desktop Sources sheet draws the ambient backdrop, like the Details board it opens from.
                    CompositionLocalProvider(
                        com.nuvio.app.core.ui.LocalShellBackdropMode provides shellBackdropMode,
                        com.nuvio.app.features.player.LocalOpeningRevealGate provides openingRevealGate.takeIf { isDesktop },
                    ) {
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = openingRevealAlpha }) {
                    DetailNavigationFrame(
                        route = route,
                        selectedTab = selectedTab,
                        onTabSelected = ::selectDetailNavigationTab,
                        onProfileSelected = selectNavigationProfile,
                        onAddProfileRequested = onAddProfile,
                        frostedSidebar = shellBackdropMode != com.nuvio.app.core.ui.ShellBackdropMode.Solid,
                        topBarHidden = streamOpeningShown,
                    ) {
                        StreamDestination(
                            route = route,
                            onLandscapeLoadingChanged = { visible ->
                                if (currentRoute == route) streamLandscapeLoadingVisible = visible
                            },
                            onOpeningShownChanged = { streamOpeningShown = it },
                            navController = navController,
                            p2pEnabled = p2pSettingsUiState.p2pEnabled,
                            openExternalPlayback = ::openExternalPlayback,
                            openExternalStreamUrl = ::openExternalStreamUrl,
                        )
                    }
                    }
                    }
                }
                entry<PlayerRoute>(
                    metadata = if (isIos) {
                        NavDisplay.transitionSpec {
                            fadeIn(animationSpec = tween(220)) togetherWith
                                fadeOut(animationSpec = tween(220))
                        } + NavDisplay.popTransitionSpec {
                            fadeIn(animationSpec = tween(220)) togetherWith
                                fadeOut(animationSpec = tween(220))
                        }
                    } else {
                        emptyMap()
                    },
                ) { route ->
                    if (!isIos) {
                        DisposableEffect(route) {
                            visiblePlayerEntries += 1
                            onDispose { visiblePlayerEntries -= 1 }
                        }
                    }
                    PlayerDestination(
                        route = route,
                        navController = navController,
                        externalPlayerId = playerSettingsUiState.externalPlayerId,
                        externalPlayerNotConfiguredText = externalPlayerNotConfiguredText,
                        externalPlayerFailedText = externalPlayerFailedText,
                        onExternalPlayerLaunch = { launch -> lastExternalPlayerLaunch = launch },
                        launchExternalPlayer = launchExternalPlayer,
                        openExternalStreamUrl = ::openExternalStreamUrl,
                        onSystemBackHandlerChanged = { playerRoute, handler ->
                            if (handler == null) {
                                if (registeredPlayerSystemBack?.first == playerRoute) {
                                    registeredPlayerSystemBack = null
                                }
                            } else {
                                registeredPlayerSystemBack = playerRoute to handler
                            }
                        },
                        onOpenPartyMedia = ::openPartyMedia,
                    )
                }
                entry<CatalogRoute> { route ->
                    val content: @Composable () -> Unit = {
                        CatalogDestination(
                            route = route,
                            navController = navController,
                            onPosterLongClick = openPosterActions,
                        )
                    }
                    val launch = CatalogLaunchStore.get(route.launchId)
                    // Desktop See all keeps Home's top bar (Home design, "See all · catalog grid").
                    if (isDesktop || launch?.fromCollectionFolder == true ||
                        launch?.target is CatalogTarget.CollectionSource || launch?.target is CatalogTarget.Seasonal
                    ) {
                        CollectionNavigationFrame(route, content)
                    } else {
                        content()
                    }
                }
                entry<HomescreenSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        HomescreenSettingsScreen(onBack = onBack)
                    }
                }
                entry<MetaScreenSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        MetaScreenSettingsScreen(onBack = onBack)
                    }
                }
                entry<ContinueWatchingSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        ContinueWatchingSettingsScreen(onBack = onBack)
                    }
                }
                entry<SettingsPageRoute> { route ->
                    SettingsRootDestination(
                        route = route,
                        navController = navController,
                        useNativeNavigation = useNativeNavigation,
                        collectionsTitle = collectionsTitle,
                        onCheckForUpdates = if (AppFeaturePolicy.inAppUpdaterEnabled) {
                            { appUpdaterController.checkForUpdates(force = true, showNoUpdateFeedback = true) }
                        } else null,
                        onTestUpdateBanner = if (
                            AppFeaturePolicy.inAppUpdaterEnabled && AppUpdaterPlatform.isDebugBuild
                        ) appUpdaterController::showDebugTestUpdate else null,
                    )
                }
                entry<DownloadsRoute> { route ->
                    // Desktop: under the merged top bar on its own ambient backdrop, like a service page.
                    DownloadsFrame(route) {
                        DownloadsDestination(
                            route = route,
                            navController = navController,
                            useNativeNavigation = useNativeNavigation,
                            onOpenDownload = ::openDownloadedItem,
                        )
                    }
                }
                entry<DownloadShowRoute> { route ->
                    DownloadsFrame(route) {
                        DownloadShowDestination(
                            route = route,
                            navController = navController,
                            onOpenDownload = ::openDownloadedItem,
                        )
                    }
                }
                entry<AddonsSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        AddonsSettingsScreen(onBack = onBack)
                    }
                }
                if (AppFeaturePolicy.pluginsEnabled) {
                    entry<PluginsSettingsRoute> { route ->
                        SettingsDestination(route, navController) { onBack ->
                            PluginsSettingsScreen(onBack = onBack)
                        }
                    }
                }
                entry<PartyRoute> { route ->
                    val party: @Composable () -> Unit = {
                        SettingsDestination(route, navController) { onBack ->
                            PartyScreen(
                                initialCode = route.code,
                                onBack = onBack,
                                onWatch = ::openPartyMedia,
                            )
                        }
                    }
                    // Desktop: the redesigned shell, under the merged top bar on the media's ambient backdrop.
                    if (isDesktop) DownloadsFrame(route, party) else party()
                }
                entry<AccountSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        AccountSettingsScreen(onBack = onBack)
                    }
                }
                entry<SupportersContributorsSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        if (AppFeaturePolicy.supportersContributorsPageEnabled) {
                            SupportersContributorsSettingsScreen(onBack = onBack)
                        } else {
                            LaunchedEffect(Unit) { onBack() }
                        }
                    }
                }
                entry<LicensesAttributionsSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        LicensesAttributionsSettingsScreen(onBack = onBack)
                    }
                }
                entry<CollectionsRoute> { route ->
                    CollectionNavigationFrame(route) {
                        CollectionsDestination(
                            route = route,
                            navController = navController,
                            newCollectionTitle = newCollectionTitle,
                        )
                    }
                }
                entry<CollectionEditorRoute> { route ->
                    CollectionNavigationFrame(route) {
                        CollectionEditorDestination(
                            route = route,
                            navController = navController,
                            useNativeNavigation = useNativeNavigation,
                        )
                    }
                }
                entry<CollectionEditorPageRoute> { route ->
                    CollectionNavigationFrame(route) {
                        CollectionEditorPageDestination(
                            route = route,
                            navController = navController,
                        )
                    }
                }
                entry<StreamingProviderRoute>(
                    // Like Person Details: the entry switches instantly and the page animates its own
                    // layers (navTransitionLayer), so the sidebar both entries draw stays still.
                    metadata = NavDisplay.transitionSpec { EnterTransition.None togetherWith ExitTransition.None } +
                        NavDisplay.popTransitionSpec { EnterTransition.None togetherWith ExitTransition.None },
                ) { route ->
                    CompositionLocalProvider(
                        com.nuvio.app.core.ui.LocalNavLayerScope provides LocalNavAnimatedContentScope.current,
                        com.nuvio.app.core.ui.LocalNavTransitionStyle provides pageTransitionStyle,
                        com.nuvio.app.core.ui.LocalShellBackdropMode provides shellBackdropMode,
                    ) {
                        DetailNavigationFrame(
                            route = route,
                            selectedTab = selectedTab,
                            onTabSelected = ::selectDetailNavigationTab,
                            onProfileSelected = selectNavigationProfile,
                            onAddProfileRequested = onAddProfile,
                            frostedSidebar = shellBackdropMode != com.nuvio.app.core.ui.ShellBackdropMode.Solid,
                            sidebarHandedOff = currentRoute is TabsRoute && selectedTab in com.nuvio.app.core.ui.ShellBackdropTabs,
                            highlightHomeTab = false,
                        ) {
                            StreamingProviderDestination(
                                route = route,
                                navController = navController,
                                onCatalogClick = onCatalogClick,
                                onPosterLongClick = openPosterActions,
                            )
                        }
                    }
                }
                entry<TrailerReelsRoute>(
                    // The feed covers the window (no top bar): it fades in over Home and back out.
                    metadata = NavDisplay.transitionSpec { fadeIn(androidx.compose.animation.core.tween(260)) togetherWith ExitTransition.KeepUntilTransitionsFinished } +
                        NavDisplay.popTransitionSpec { EnterTransition.None togetherWith fadeOut(androidx.compose.animation.core.tween(220)) },
                ) { route ->
                    CompositionLocalProvider(com.nuvio.app.core.ui.LocalShellBackdropMode provides shellBackdropMode) {
                        TrailerReelsDestination(route = route, navController = navController, onPlay = onPlay)
                    }
                }
                entry<FolderDetailRoute> { route ->
                    CollectionNavigationFrame(route) {
                        FolderDestination(
                            route = route,
                            navController = navController,
                            onCatalogClick = onCatalogClick,
                            onPosterLongClick = openPosterActions,
                        )
                    }
                }
                    }.let { provider ->
                        { key ->
                            routeDisposalDecorator.register(
                                key = key,
                                entry = if (posterNavigationEnabled) {
                                    posterNavigationEntry(key, provider(key), posterNavigation)
                                } else {
                                    provider(key)
                                },
                            )
                        }
                    },
                )
                }
            }
            }

            rowStyleShelfKey?.let { shelfKey ->
                // Drawn here, outside the tabs: take Home's backdrop colour like the ⋯ picker.
                CompositionLocalProvider(LocalRedesignMenuSurface provides shellMenuSurface.color) {
                    HomeRowStylePicker(shelfKey, onDismiss = { rowStyleShelfKey = null }, anchor = rowStyleAnchor)
                }
            }

            featurePosterOverlay.content?.invoke(posterOverlayHazeState)

            selectedPosterActionTarget?.let { posterActionTarget ->
                key(posterActionTarget) {
                    val preview = posterActionTarget.preview
                    val markDropped = weTrakrDropAction(preview.weTrakrDropReference(), coroutineScope)
                    val isSaved = LibraryRepository.isSaved(preview.id, preview.type)
                    val isWatched = WatchingState.isPosterWatched(
                        watchedKeys = watchedUiState.watchedKeys,
                        item = preview,
                        fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                    )
                    val removesFromLibrary = isSaved &&
                        (posterActionTarget.libraryItem != null || !isRemoteLibrarySource)
                    val toggleLibrary: () -> Unit = {
                            val libraryItem = posterActionTarget.libraryItem
                                ?: preview.toLibraryItem(savedAtEpochMs = 0L)
                            if (posterActionTarget.libraryItem != null) {
                                val animationKey = posterActionTarget.libraryListKey
                                    ?.let { listKey -> librarySectionItemKey(listKey, libraryItem) }
                                if (isRemoteLibrarySource) {
                                    coroutineScope.launch {
                                        val listKey = posterActionTarget.libraryListKey
                                        val removeMembership: suspend (Set<TrackingProviderId>) ->
                                            TrackingMembershipApplyResult = { confirmedProviders ->
                                            if (listKey.isNullOrBlank()) {
                                                val currentMembership = LibraryRepository.getMembershipSnapshot(libraryItem)
                                                LibraryRepository.applyMembershipChanges(
                                                    item = libraryItem,
                                                    desiredMembership = currentMembership.mapValues { false },
                                                    confirmedRemovalProviders = confirmedProviders,
                                                )
                                            } else {
                                                LibraryRepository.removeFromList(
                                                    item = libraryItem,
                                                    listKey = listKey,
                                                    confirmedRemovalProviders = confirmedProviders,
                                                )
                                            }
                                        }
                                        val removeMembershipWithAnimation:
                                            suspend (Set<TrackingProviderId>) -> TrackingMembershipApplyResult =
                                            { confirmedProviders ->
                                                val request = if (removesFromLibrary) {
                                                    animationKey?.let(libraryDisintegrationRequests::arm)
                                                } else {
                                                    null
                                                }
                                                try {
                                                    removeMembership(confirmedProviders).also { result ->
                                                        if (result.requiresRemovalConfirmation && request != null) {
                                                            libraryDisintegrationRequests.cancel(request)
                                                        }
                                                    }
                                                } catch (error: Throwable) {
                                                    request?.let(libraryDisintegrationRequests::cancel)
                                                    throw error
                                                }
                                            }
                                        executeTrackingMembershipOperation(
                                            operation = { removeMembershipWithAnimation(emptySet()) },
                                            onSuccess = { result ->
                                                if (result.requiresRemovalConfirmation) {
                                                    pendingTrackingRemoval = PendingTrackingMembershipRemoval(
                                                        itemTitle = libraryItem.name,
                                                        confirmations = result.requiredRemovalConfirmations,
                                                        retry = removeMembershipWithAnimation,
                                                        onApplied = {},
                                                        onFailure = { error ->
                                                            NuvioToastController.show(
                                                                error.message
                                                                    ?: trackingListsUpdateFailedMessage,
                                                            )
                                                        },
                                                    )
                                                }
                                            },
                                            onFailure = { error ->
                                                NuvioToastController.show(
                                                    error.userMessage() ?: trackingListsUpdateFailedMessage,
                                                )
                                            },
                                        )
                                    }
                                } else {
                                    if (removesFromLibrary) {
                                        animationKey?.let(libraryDisintegrationRequests::arm)
                                    }
                                    LibraryRepository.remove(libraryItem.id)
                                }
                            } else {
                                if (!isRemoteLibrarySource) {
                                    LibraryRepository.toggleLocalSaved(libraryItem)
                                } else {
                                    pickerItem = libraryItem
                                    pickerTitle = preview.name
                                    pickerTabs = LibraryRepository.libraryListTabs(libraryItem)
                                    pickerMembership = pickerTabs.associate { it.key to false }
                                    pickerPending = true
                                    pickerError = null
                                    showLibraryListPicker = true
                                    coroutineScope.launch {
                                        runCatching {
                                            val snapshot = LibraryRepository.getMembershipSnapshot(libraryItem)
                                            val tabs = LibraryRepository.libraryListTabs(libraryItem)
                                            pickerTabs = tabs
                                            pickerMembership = tabs.associate { tab ->
                                                tab.key to (snapshot[tab.key] == true)
                                            }
                                        }.onFailure { error ->
                                            pickerError = error.userMessage() ?: getString(Res.string.trakt_lists_load_failed)
                                        }
                                        pickerPending = false
                                    }
                                }
                            }
                    }
                    if (isDesktop) {
                        // Home design "Poster · menu": the frosted menu under the lifted poster, not the zoom overlay.
                        val rowStyleKey = posterActionTarget.homeShelfKey?.takeIf(::supportsHomeRowStyle)
                        CompositionLocalProvider(LocalRedesignMenuSurface provides shellMenuSurface.color) {
                            HomeCardContextMenu(
                                title = listOfNotNull(preview.name, preview.releaseInfo?.take(4)?.takeIf { it.isNotBlank() }).joinToString(" · "),
                                anchor = selectedPosterAnchor,
                                actions = listOfNotNull(
                                    BoardMenuAction(
                                        stringResource(if (isSaved) Res.string.hero_remove_from_library else Res.string.hero_add_to_library),
                                        if (isSaved) Icons.Default.DeleteOutline else Icons.Default.Add,
                                        "poster_menu_library",
                                        destructive = removesFromLibrary,
                                        onClick = toggleLibrary,
                                    ),
                                    BoardMenuAction(
                                        stringResource(if (isWatched) Res.string.hero_mark_unwatched else Res.string.hero_mark_watched),
                                        if (isWatched) Icons.Default.CheckCircle else Icons.Default.CheckCircleOutline,
                                        "poster_menu_watched",
                                    ) { coroutineScope.launch { WatchingActions.togglePosterWatched(preview) } },
                                    BoardMenuAction(stringResource(Res.string.cw_action_go_to_details), Icons.Default.Info, "poster_menu_details") {
                                        navController.openPreview(preview)
                                    },
                                    markDropped?.let {
                                        BoardMenuAction(stringResource(Res.string.we_trakr_drop_action), Icons.Default.VisibilityOff, "poster_menu_dropped") {
                                            requestMarkDropped(it)
                                        }
                                    },
                                    rowStyleKey?.let { homeCardMenuRowStyleAction() },
                                ),
                                rowStyleKey = rowStyleKey,
                                // A Library card burns in its own grid (libraryDisintegrationRequests); a poster that
                                // stays on the page burns in the menu's layer and fades back in.
                                disintegrateTag = "poster_menu_library".takeIf {
                                    removesFromLibrary && !isRemoteLibrarySource && posterActionTarget.libraryItem == null
                                },
                                onDismiss = {
                                    selectedPosterActionTarget = null
                                    selectedPosterAnchor = null
                                    PosterZoomOverlayCoordinator.hide()
                                },
                            )
                        }
                    } else {
                        // Kept for Row style: the overlay clears its anchor before running the action.
                        val posterBounds = remember { selectedPosterAnchor?.boundsInRoot }
                        NuvioPosterZoomActionOverlay(
                            imageUrl = selectedPosterAnchor?.imageUrl ?: preview.poster,
                            title = preview.name,
                            subtitle = preview.releaseInfo
                                ?.takeIf { it.isNotBlank() }
                                ?.let { formatReleaseDateForDisplay(it) }
                                ?: preview.type.replaceFirstChar { char ->
                                    if (char.isLowerCase()) char.titlecase() else char.toString()
                                },
                            isWatched = isWatched,
                            anchor = selectedPosterAnchor,
                            actions = listOf(
                                PosterZoomOverlayAction(
                                    icon = if (isSaved) Icons.Default.DeleteOutline else Icons.Default.Add,
                                    label = if (isSaved) {
                                        stringResource(Res.string.hero_remove_from_library)
                                    } else {
                                        stringResource(Res.string.hero_add_to_library)
                                    },
                                    isDestructive = removesFromLibrary,
                                    exitAnimation = if (removesFromLibrary && !isRemoteLibrarySource) {
                                        PosterZoomOverlayExitAnimation.DISINTEGRATE
                                    } else {
                                        PosterZoomOverlayExitAnimation.COLLAPSE
                                    },
                                    onSelected = toggleLibrary,
                                ),
                                PosterZoomOverlayAction(
                                    icon = if (isWatched) Icons.Default.CheckCircle else Icons.Default.CheckCircleOutline,
                                    label = if (isWatched) {
                                        stringResource(Res.string.hero_mark_unwatched)
                                    } else {
                                        stringResource(Res.string.hero_mark_watched)
                                    },
                                    onSelected = {
                                        coroutineScope.launch {
                                            WatchingActions.togglePosterWatched(preview)
                                        }
                                    },
                                ),
                            ) + listOfNotNull(markDropped?.let {
                                PosterZoomOverlayAction(
                                    icon = Icons.Default.VisibilityOff,
                                    label = stringResource(Res.string.we_trakr_drop_action),
                                    onSelected = { requestMarkDropped(it) },
                                )
                            }, posterActionTarget.homeShelfKey?.let { shelfKey ->
                                PosterZoomOverlayAction(
                                    icon = Icons.Rounded.Menu,
                                    label = stringResource(Res.string.home_row_style),
                                    onSelected = {
                                        rowStyleAnchor = posterBounds
                                        rowStyleShelfKey = shelfKey
                                    },
                                )
                            }),
                            hazeState = posterOverlayHazeState,
                            onDismissed = {
                                selectedPosterActionTarget = null
                                selectedPosterAnchor = null
                            },
                        )
                    }
                }
            }

            if (isDesktop) selectedContinueWatchingForActions?.let { item ->
                // Desktop: the Details board's frosted menu beside the card, lifted in place over a dim.
                key(item.videoId, selectedContinueWatchingZoomAnchor) {
                    val showManualPlayOption = streamAutoPlayEnabled && canSelectContinueWatchingStreams(item)
                    val episodeCode = if (item.seasonNumber != null && item.episodeNumber != null) {
                        stringResource(Res.string.streams_episode_badge, item.seasonNumber, item.episodeNumber)
                    } else null
                    CompositionLocalProvider(LocalRedesignMenuSurface provides shellMenuSurface.color) {
                    HomeCardContextMenu(
                        title = listOfNotNull(item.title, episodeCode).joinToString(" · "),
                        anchor = selectedContinueWatchingZoomAnchor,
                        actions = buildList {
                            if (!item.isCloudLibraryContinueWatchingItem()) {
                                add(BoardMenuAction(stringResource(Res.string.cw_action_go_to_details), Icons.Default.Info, "cw_menu_details") {
                                    onContinueWatchingDetails(item)
                                })
                            }
                            if (showManualPlayOption) {
                                add(BoardMenuAction(stringResource(Res.string.play_manually), Icons.Default.PlayArrow, "cw_menu_play_manually") {
                                    onContinueWatchingPlayManually(item)
                                })
                            }
                            if (!item.isNextUp && item.progressFraction > 0f && canPlayContinueWatching(item)) {
                                add(BoardMenuAction(stringResource(Res.string.cw_action_start_from_beginning), Icons.Default.Replay, "cw_menu_restart") {
                                    onContinueWatchingStartFromBeginning(item)
                                })
                            }
                            if (item.canMarkWatched()) {
                                add(BoardMenuAction(stringResource(Res.string.hero_mark_watched), Icons.Default.CheckCircle, "cw_menu_watched") {
                                    onContinueWatchingMarkWatched(item)
                                })
                            }
                            add(BoardMenuAction(
                                stringResource(Res.string.cw_action_remove_from_continue_watching),
                                Icons.Default.DeleteOutline,
                                "cw_menu_remove",
                                destructive = true,
                                separatorBefore = true,
                            ) { onContinueWatchingRemove(item) })
                        },
                        onDismiss = {
                            selectedContinueWatchingForActions = null
                            selectedContinueWatchingZoomAnchor = null
                            PosterZoomOverlayCoordinator.hide()
                        },
                    )
                    }
                }
            }

            if (isDesktop) selectedSavedFilm?.let { film ->
                // Home design "Movies · Up next row menu": the library's actions for a saved film, on the
                // same lifted-card menu as Continue Watching. Remove and Mark as watched offer Undo.
                key(film.item.id, selectedSavedFilmAnchor) {
                    val item = film.item
                    val listName = film.listTitle
                    val removeLabel = listName?.let { stringResource(Res.string.home_up_next_remove_from, it) }
                        ?: stringResource(Res.string.hero_remove_from_library)
                    val removedText = stringResource(Res.string.home_up_next_removed_from, item.name, listName ?: stringResource(Res.string.compose_nav_library))
                    val watchedText = stringResource(Res.string.home_up_next_marked_watched, item.name)
                    val allProviders = com.nuvio.app.features.tracking.TrackingProviderId.entries.toSet()
                    CompositionLocalProvider(LocalRedesignMenuSurface provides shellMenuSurface.color) {
                    HomeCardContextMenu(
                        title = listOfNotNull(item.name, item.releaseInfo?.take(4)).joinToString(" · "),
                        anchor = selectedSavedFilmAnchor,
                        actions = listOf(
                            BoardMenuAction(stringResource(Res.string.action_play), Icons.Default.PlayArrow, "film_menu_play") {
                                onPlay(item.type, item.id, item.id, item.type, item.name, item.logo, item.poster, item.banner, null, null, null, null, item.description, null)
                            },
                            BoardMenuAction(stringResource(Res.string.cw_action_go_to_details), Icons.Default.Info, "film_menu_details") {
                                navController.navigate(DetailRoute(type = item.type, id = item.id, title = item.name))
                            },
                            BoardMenuAction(stringResource(Res.string.hero_mark_watched), Icons.Default.CheckCircle, "film_menu_watched") {
                                coroutineScope.launch {
                                    WatchingActions.togglePosterWatched(item.toMetaPreview())
                                    HomeUndoToast.show(watchedText) {
                                        coroutineScope.launch { WatchingActions.togglePosterWatched(item.toMetaPreview()) }
                                    }
                                }
                            },
                            BoardMenuAction(removeLabel, Icons.Default.DeleteOutline, "film_menu_remove", destructive = true, separatorBefore = true) {
                                coroutineScope.launch {
                                    // Picking Remove is the confirmation; Undo puts it back in the same list.
                                    runCatching { LibraryRepository.toggleSaved(item, confirmedRemovalProviders = allProviders) }
                                        .onSuccess {
                                            HomeUndoToast.show(removedText) {
                                                coroutineScope.launch { runCatching { LibraryRepository.toggleSaved(item) } }
                                            }
                                        }
                                        .onFailure { error -> if (error is kotlinx.coroutines.CancellationException) throw error }
                                }
                            },
                        ),
                        onDismiss = {
                            selectedSavedFilm = null
                            selectedSavedFilmAnchor = null
                            PosterZoomOverlayCoordinator.hide()
                        },
                    )
                    }
                }
            }

            if (!isDesktop) selectedContinueWatchingForActions?.let { item ->
                selectedContinueWatchingZoomAnchor?.let { anchor ->
                    key(item.videoId, anchor) {
                        val showManualPlayOption = streamAutoPlayEnabled && canSelectContinueWatchingStreams(item)
                        val showDetailsOption = !item.isCloudLibraryContinueWatchingItem()
                        NuvioPosterZoomActionOverlay(
                            imageUrl = cloudLibraryDisplayArtworkUrl(anchor.imageUrl ?: item.poster ?: item.imageUrl),
                            title = item.title,
                            subtitle = localizedContinueWatchingSubtitle(item),
                            blurred = item.shouldBlurContinueWatchingArtwork(
                                blurUnwatchedEpisodes = continueWatchingPreferencesUiState.blurNextUp,
                                useEpisodeThumbnails = continueWatchingPreferencesUiState.useEpisodeThumbnails,
                                artworkUrl = anchor.imageUrl ?: item.poster ?: item.imageUrl,
                            ),
                            depthSurface = NuvioCardDepthSurface.ContinueWatching,
                            anchor = anchor,
                            actions = buildList {
                                if (showDetailsOption) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.Info,
                                            label = stringResource(Res.string.cw_action_go_to_details),
                                            onSelected = {
                                                navController.navigate(
                                                    DetailRoute(
                                                        type = item.parentMetaType,
                                                        id = item.parentMetaId,
                                                        title = item.title,
                                                    ),
                                                )
                                            },
                                        ),
                                    )
                                }
                                if (showManualPlayOption) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.PlayArrow,
                                            label = stringResource(Res.string.play_manually),
                                            onSelected = { onContinueWatchingPlayManually(item) },
                                        ),
                                    )
                                }
                                if (!item.isNextUp && canPlayContinueWatching(item)) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.Replay,
                                            label = stringResource(Res.string.cw_action_start_from_beginning),
                                            onSelected = { onContinueWatchingStartFromBeginning(item) },
                                        ),
                                    )
                                }
                                if (item.canMarkWatched()) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.CheckCircle,
                                            label = stringResource(Res.string.hero_mark_watched),
                                            onSelected = { onContinueWatchingMarkWatched(item) },
                                        ),
                                    )
                                }
                                add(
                                    PosterZoomOverlayAction(
                                        icon = Icons.Default.DeleteOutline,
                                        label = stringResource(Res.string.cw_action_remove),
                                        isDestructive = true,
                                        onSelected = { onContinueWatchingRemove(item) },
                                    ),
                                )
                            },
                            hazeState = posterOverlayHazeState,
                            onDismissed = {
                                selectedContinueWatchingForActions = null
                                selectedContinueWatchingZoomAnchor = null
                            },
                        )
                    }
                }
            }

            NuvioContinueWatchingActionSheet(
                item = selectedContinueWatchingForActions.takeIf { !isDesktop && selectedContinueWatchingZoomAnchor == null },
                showManualPlayOption = streamAutoPlayEnabled &&
                    selectedContinueWatchingForActions?.let(::canSelectContinueWatchingStreams) == true,
                showDetailsOption = selectedContinueWatchingForActions?.isCloudLibraryContinueWatchingItem() != true,
                onDismiss = { selectedContinueWatchingForActions = null },
                onOpenDetails = {
                    selectedContinueWatchingForActions?.let(onContinueWatchingDetails)
                },
                onStartFromBeginning = selectedContinueWatchingForActions
                    ?.takeIf { !it.isNextUp && canPlayContinueWatching(it) }
                    ?.let { item -> { onContinueWatchingStartFromBeginning(item) } },
                onPlayManually = selectedContinueWatchingForActions
                    ?.let { item -> { onContinueWatchingPlayManually(item) } },
                onMarkWatched = selectedContinueWatchingForActions
                    ?.takeIf { it.canMarkWatched() }
                    ?.let { item -> { onContinueWatchingMarkWatched(item) } },
                onRemove = {
                    selectedContinueWatchingForActions?.let(onContinueWatchingRemove)
                },
            )

            TrackingListPickerDialog(
                visible = showLibraryListPicker,
                title = pickerTitle,
                tabs = pickerTabs,
                membership = pickerMembership,
                isPending = pickerPending,
                errorMessage = pickerError,
                onToggle = { listKey ->
                    pickerMembership = toggleTrackingLibraryMembership(
                        tabs = pickerTabs,
                        membership = pickerMembership,
                        key = listKey,
                    )
                },
                onDismiss = {
                    if (!pickerPending) {
                        showLibraryListPicker = false
                        pickerItem = null
                        pickerError = null
                    }
                },
                onSave = {
                    val item = pickerItem ?: return@TrackingListPickerDialog
                    coroutineScope.launch {
                        pickerPending = true
                        pickerError = null
                        val desiredMembership = pickerMembership.toMap()
                        val applyMembership: suspend (Set<TrackingProviderId>) ->
                            TrackingMembershipApplyResult = { confirmedProviders ->
                            LibraryRepository.applyMembershipChanges(
                                item = item,
                                desiredMembership = desiredMembership,
                                confirmedRemovalProviders = confirmedProviders,
                            )
                        }
                        val completeMembershipUpdate: suspend (TrackingMembershipApplyResult) -> Unit = { result ->
                            showTrackingMembershipRewriteFeedback(result)
                            showLibraryListPicker = false
                            pickerItem = null
                            pickerError = null
                        }
                        executeTrackingMembershipOperation(
                            operation = { applyMembership(emptySet()) },
                            onSuccess = { result ->
                                if (result.requiresRemovalConfirmation) {
                                    pendingTrackingRemoval = PendingTrackingMembershipRemoval(
                                        itemTitle = item.name,
                                        confirmations = result.requiredRemovalConfirmations,
                                        retry = applyMembership,
                                        onApplied = completeMembershipUpdate,
                                        onFailure = { error ->
                                            pickerError = error.userMessage() ?: trackingListsUpdateFailedMessage
                                        },
                                    )
                                } else {
                                    completeMembershipUpdate(result)
                                }
                            },
                            onFailure = { error ->
                                pickerError = error.userMessage() ?: trackingListsUpdateFailedMessage
                            },
                        )
                        pickerPending = false
                    }
                },
            )

            TrackingMembershipRemovalConfirmationHost(
                pending = pendingTrackingRemoval,
                onPendingChange = { pendingTrackingRemoval = it },
            )

            NuvioStatusModal(
                title = stringResource(Res.string.app_exit_title),
                message = stringResource(Res.string.app_exit_message),
                isVisible = showExitConfirmation,
                confirmText = stringResource(Res.string.action_yes),
                dismissText = stringResource(Res.string.action_no),
                onConfirm = {
                    showExitConfirmation = false
                    platformExitApp()
                },
                onDismiss = {
                    showExitConfirmation = false
                },
            )

            androidx.compose.animation.AnimatedVisibility(
                visibleState = launchOverlayState,
                enter = fadeIn(),
                exit = fadeOut(androidx.compose.animation.core.tween(400)),
            ) {
                AppLaunchOverlay(
                    profile = launchOverlayProfile,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            NuvioFloatingPrompt(
                visible = resumePromptItem != null,
                imageUrl = resumePromptItem?.poster ?: resumePromptItem?.imageUrl,
                title = resumePromptItem?.title.orEmpty(),
                subtitle = resumePromptItem?.let { localizedContinueWatchingSubtitle(it) }.orEmpty(),
                progressFraction = resumePromptItem?.progressFraction ?: 0f,
                actionLabel = stringResource(Res.string.resume_prompt_action),
                onAction = {
                    val item = resumePromptItem ?: return@NuvioFloatingPrompt
                    resumePromptItem = null
                    openContinueWatching(item, false, false)
                },
                onDismiss = { resumePromptItem = null },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(15f),
            )

            // ⌘K command palette (Command palette design). Desktop only, never over the player.
            if (desktopHistory != null) {
                fun openPaletteTab(tab: AppScreenTab) {
                    if (navController.currentRoute is TabsRoute) activateTab(tab) else selectDetailNavigationTab(tab)
                }
                fun runPaletteTarget(target: com.nuvio.app.features.palette.PaletteTarget) {
                    when (target) {
                        is com.nuvio.app.features.palette.PaletteTarget.Tab -> openPaletteTab(target.tab)
                        is com.nuvio.app.features.palette.PaletteTarget.HomeSection -> {
                            navController.selectHomeTab(target.tab)
                            openPaletteTab(AppScreenTab.Home)
                        }
                        com.nuvio.app.features.palette.PaletteTarget.Downloads ->
                            navController.navigate(DownloadsRoute(downloadsTitle))
                        is com.nuvio.app.features.palette.PaletteTarget.Folder -> navController.navigate(
                            if (com.nuvio.app.features.collection.StreamingCollection.provider(target.collectionId, target.folderId) != null) {
                                StreamingProviderRoute(collectionId = target.collectionId, folderId = target.folderId, title = target.title)
                            } else {
                                FolderDetailRoute(collectionId = target.collectionId, folderId = target.folderId, title = target.title)
                            },
                        )
                        is com.nuvio.app.features.palette.PaletteTarget.SettingsRailPage ->
                            navController.openDesktopSettings(target.page.name, leavePage = true)
                        is com.nuvio.app.features.palette.PaletteTarget.Setting -> when (val setting = target.target) {
                            is com.nuvio.app.features.settings.SettingsSearchTarget.Page -> {
                                // The page lands on the row (a blank row, from an older recent pick, just opens it).
                                com.nuvio.app.features.settings.desktop.DesktopSettingsRowFocus.request(setting.page, target.row, target.section)
                                navController.openDesktopSettings(setting.page.name, leavePage = true)
                            }
                            com.nuvio.app.features.settings.SettingsSearchTarget.Collections ->
                                navController.openDesktopSettings("ContentDiscovery", leavePage = true)
                            com.nuvio.app.features.settings.SettingsSearchTarget.SwitchProfile -> onSwitchProfile()
                            com.nuvio.app.features.settings.SettingsSearchTarget.CheckForUpdates ->
                                appUpdaterController.checkForUpdates(force = true, showNoUpdateFeedback = true)
                        }
                        // Details, the way a Search result opens (server library items open their collection).
                        is com.nuvio.app.features.palette.PaletteTarget.Title -> navController.openPreview(target.meta)
                        // The person page, exactly as Search's person card opens it.
                        is com.nuvio.app.features.palette.PaletteTarget.Person -> navController.navigate(
                            PersonDetailRoute(
                                personId = target.person.tmdbId,
                                personName = target.person.name,
                                personPhoto = target.person.profilePhoto,
                                preferCrew = target.person.isDirector,
                            ),
                        )
                        // Resume, exactly as the Continue watching card's Resume.
                        is com.nuvio.app.features.palette.PaletteTarget.Resume -> openContinueWatching(target.item, false, false)
                        is com.nuvio.app.features.palette.PaletteTarget.Action -> when (target.action) {
                            com.nuvio.app.features.palette.PaletteAction.SwitchProfile -> onSwitchProfile()
                            com.nuvio.app.features.palette.PaletteAction.CheckForUpdates ->
                                appUpdaterController.checkForUpdates(force = true, showNoUpdateFeedback = true)
                            com.nuvio.app.features.palette.PaletteAction.ToggleFullscreen ->
                                com.nuvio.app.core.ui.toggleFullscreenAction()
                        }
                        // Surprise me: a random saved title's Details, a different one each time.
                        is com.nuvio.app.features.palette.PaletteTarget.Surprise ->
                            com.nuvio.app.features.palette.PaletteSurprise
                                .pick(target.pool, com.nuvio.app.features.profiles.ProfileRepository.activeProfileId)
                                ?.let { navController.openPreview(it) }
                        com.nuvio.app.features.palette.PaletteTarget.TrailerReels -> navController.navigate(trailerReelsRoute(null))
                        // Chips fill the field inside the palette and never reach here.
                        is com.nuvio.app.features.palette.PaletteTarget.Query -> Unit
                    }
                }
                fun searchEverything(query: String, scope: com.nuvio.app.features.palette.PaletteScope) {
                    if (navController.currentRoute !is TabsRoute) selectDetailNavigationTab(AppScreenTab.Search)
                    // Search opens on the palette's Movies or Shows tab.
                    AppKeyboardShortcuts.requestSearchFocus(query, scope.titleType)
                }
                // Development: open the screen a review launch asked for (-Pnuvio.desktop.start), once Home is up.
                LaunchedEffect(Unit) {
                    if (!ownsAppRuntime) return@LaunchedEffect
                    val spec = com.nuvio.app.features.palette.DevStartScreenRequest.pending.filterNotNull().first()
                    appGateController?.appReady?.first { it }
                    snapshotFlow { initialHomeReady }.first { it }
                    com.nuvio.app.features.palette.DevStartScreenRequest.markHandled()
                    when (val start = com.nuvio.app.features.palette.parseDevStartScreen(spec)) {
                        is com.nuvio.app.features.palette.DevStartScreen.Palette -> runPaletteTarget(start.target)
                        is com.nuvio.app.features.palette.DevStartScreen.Search ->
                            searchEverything(start.query, com.nuvio.app.features.palette.PaletteScope.All)
                        is com.nuvio.app.features.palette.DevStartScreen.AppUrl -> handleAppUrl(start.url)
                        com.nuvio.app.features.palette.DevStartScreen.OpenPalette -> commandPalette.open()
                        null -> NuvioToastController.show(
                            "Unknown start screen \"$spec\". Use ${com.nuvio.app.features.palette.DevStartScreenHelp}",
                        )
                    }
                }
                com.nuvio.app.features.palette.CommandPaletteHost(
                    state = commandPalette,
                    surface = shellMenuSurface.color,
                    historyAvailable = historyAvailable.value,
                    favoritesAvailable = favoritesAvailable.value,
                    onRun = ::runPaletteTarget,
                    onSearchEverything = ::searchEverything,
                    modifier = Modifier.zIndex(18f),
                    profileId = profileState.activeProfile?.profileIndex ?: 1,
                )
            }

            NuvioToastHost(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(20f),
            )

            ControllerMainOverlay(currentRoute = currentRoute)

            }
            }
        }
}

@Composable
private fun rememberHistorySource(profileId: Int): TrackingHistorySource? {
    val readers by TrackingProviderRegistry.historyReaders.collectAsStateWithLifecycle()
    return readers.values.sortedBy { it.providerId.ordinal }.mapNotNull { reader ->
        key(reader) {
            val account by reader.account.collectAsStateWithLifecycle()
            account?.takeIf { it.profileId == profileId }?.let { TrackingHistorySource(reader, it) }
        }
    }.firstOrNull()
}

private fun AppRoute?.drawsUnderVerticalBar(selectedTab: AppScreenTab): Boolean =
    when (this) {
        is DetailRoute, is StreamRoute, is PlayerRoute -> true
        is TabsRoute -> selectedTab == AppScreenTab.Home || selectedTab == AppScreenTab.Library
        else -> false
    }
