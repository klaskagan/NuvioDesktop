package com.nuvio.app.features.settings

import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.AppScreenTab
import androidx.compose.runtime.snapshotFlow
import com.nuvio.app.core.ui.LocalNuvioNavBarScrollState
import com.nuvio.app.isDesktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.ContentEntry
import com.nuvio.app.core.ui.LocalScreenActive
import com.nuvio.app.core.ui.ScreenActivityEffect
import com.nuvio.app.core.ui.nuvioContentEntry
import com.nuvio.app.core.ui.AppTheme
import com.nuvio.app.core.ui.LocalNuvioBottomNavigationOverlayPadding
import com.nuvio.app.core.ui.NuvioDesktopVerticalScrollbar
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.isLiquidGlassNativeTabBarSupported
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.details.MetaScreenSettingsRepository
import com.nuvio.app.features.details.MetaScreenSettingsUiState
import com.nuvio.app.core.ui.PosterCardStyleRepository
import com.nuvio.app.core.ui.PosterCardStyleUiState
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.addons.firstEnabledManifestError
import com.nuvio.app.features.addons.hasPendingEnabledManifests
import com.nuvio.app.features.addons.isWaitingForFirstEnabledManifest
import com.nuvio.app.features.debrid.DebridSettings
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.home.HomeCatalogSettingsItem
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.buildAddonCatalogRefreshSignature
import com.nuvio.app.features.mdblist.MdbListSettings
import com.nuvio.app.features.mdblist.MdbListSettingsRepository
import com.nuvio.app.features.mdblist.MdbListTracker
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationsRepository
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationsUiState

import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.simkl.SimklAuthRepository
import com.nuvio.app.features.simkl.SimklAuthUiState
import com.nuvio.app.features.trakt.TraktAuthUiState
import com.nuvio.app.features.trakt.TraktAuthRepository
import com.nuvio.app.features.trakt.TraktCommentsSettings
import com.nuvio.app.features.tracking.TrackingSettingsRepository
import com.nuvio.app.features.tracking.TrackingSettingsUiState
import com.nuvio.app.features.tmdb.TmdbSettings
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesRepository
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesUiState
import com.nuvio.app.navigation.LocalUseNativeNavigation
import com.nuvio.app.features.party.PartyRepository
import com.nuvio.app.features.p2p.P2pSettingsRepository
import com.nuvio.app.isIos
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_settings_page_root
import nuvio.composeapp.generated.resources.settings_redesign_group_watch
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.rounded.Groups
import com.nuvio.app.features.downloads.DownloadsFolder
import com.nuvio.app.features.settings.desktop.DesktopSettingsDestination
import com.nuvio.app.features.settings.desktop.PreloadSettingsStrings
import com.nuvio.app.features.settings.desktop.DesktopSettingsPageLayout
import com.nuvio.app.features.settings.desktop.DesktopSettingsOverview
import com.nuvio.app.features.settings.desktop.DesktopSettingsShell
import com.nuvio.app.features.settings.desktop.DesktopAppearanceSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopAudioSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopAccountSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopProfilesSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopWatchPartySettingsPage
import com.nuvio.app.features.settings.desktop.DesktopStreamsSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopPlayerSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopUpNextSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopVideoSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopDownloadsSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopP2pSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopDetailsSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopHomeSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopNavigationSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopPostersSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopSubtitlesSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopAddonsSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopIntegrationsSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopRatingsSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopTmdbSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopDebridSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopTrackingSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopCatalogsSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopMediaServerSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopDebridFiltersSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopNotificationsSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopAdvancedSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopAboutSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopMediaServersSettingsPage
import com.nuvio.app.features.settings.desktop.desktopCanonicalPage
import com.nuvio.app.features.settings.desktop.desktopDestination
import com.nuvio.app.features.settings.desktop.desktopParentPage
import nuvio.composeapp.generated.resources.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val SettingsSearchRevealThreshold = 28.dp
private const val SettingsSearchRevealAnimationMillis = 240L
private const val SettingsSearchRevealHapticDelayMillis = 90L

@Composable
private fun watchPartyRow(onClick: () -> Unit): (() -> Unit)? {
    val available by PartyRepository.available.collectAsStateWithLifecycle()
    return onClick.takeIf { available }
}

/** Desktop Settings pages already drawn in the redesign's page layout (design doc "Pages"). */
internal fun SettingsPage.usesDesktopRedesignLayout(): Boolean =
    isDesktop && this in DesktopRedesignedPages

/** Rail pages drawn in the redesign so far (build step 4 goes group by group). */
private val DesktopRedesignedPages = setOf(
    SettingsPage.Account,
    SettingsPage.Profiles,
    SettingsPage.WatchParty,
    SettingsPage.PlaybackSubtitles,
    SettingsPage.Appearance,
    SettingsPage.Homescreen,
    SettingsPage.PosterCustomization,
    SettingsPage.MetaScreen,
    SettingsPage.NavigationBackground,
    SettingsPage.PlaybackAudio,
    SettingsPage.PlaybackVideo,
    SettingsPage.Downloads,
    SettingsPage.PlaybackP2p,
    SettingsPage.PlaybackUpNext,
    SettingsPage.PlaybackPlayer,
    SettingsPage.PlaybackStreamSelection,
    SettingsPage.Addons,
    SettingsPage.Plugins,
    SettingsPage.ContentDiscovery,
    SettingsPage.MediaServers,
    SettingsPage.MediaServer,
    SettingsPage.TmdbEnrichment,
    SettingsPage.MdbListRatings,
    SettingsPage.Integrations,
    SettingsPage.TraktAuthentication,
    SettingsPage.Debrid,
    SettingsPage.DebridFilters,
    SettingsPage.Notifications,
    SettingsPage.Advanced,
    SettingsPage.About,
    SettingsPage.LicensesAttributions,
)

/** Desktop Settings sits on the shell backdrop on every page: the rail and columns are frosted. */
@Suppress("UNUSED_PARAMETER")
internal fun settingsPageUsesShellBackdrop(pageName: String?): Boolean = isDesktop

/** The rail as shown: every page this build and profile can open (Settings' rail, the ⌘K palette). */
internal fun desktopSettingsDestinations(profilesAvailable: Boolean, watchPartyAvailable: Boolean): List<DesktopSettingsDestination> =
    DesktopSettingsDestination.entries.filter { destination ->
        when (destination) {
            DesktopSettingsDestination.Profiles -> profilesAvailable
            DesktopSettingsDestination.WatchParty -> watchPartyAvailable
            DesktopSettingsDestination.Plugins -> AppFeaturePolicy.pluginsEnabled
            else -> destination.page.isEnabledByPolicy()
        }
    }

private fun SettingsPage.isEnabledByPolicy(): Boolean =
    when (this) {
        SettingsPage.SupportersContributors -> AppFeaturePolicy.supportersContributorsPageEnabled
        SettingsPage.PlaybackP2p -> P2pSettingsRepository.isVisible
        SettingsPage.PlaybackBuffer -> !isIos && !isDesktop
        SettingsPage.Notifications -> AppFeaturePolicy.notificationsEnabled
        SettingsPage.Profiles, SettingsPage.WatchParty, SettingsPage.NavigationBackground -> isDesktop
        SettingsPage.Downloads -> isDesktop && DownloadsFolder.isSupported && AppFeaturePolicy.downloadsEnabled
        else -> true
    }

@Composable
private fun settingsPageTitles(): Map<SettingsPage, String> {
    val titles = mutableMapOf<SettingsPage, String>()
    for (page in SettingsPage.entries) {
        titles[page] = stringResource(page.titleRes)
    }
    return titles
}

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    topChromePadding: Dp? = null,
    rootActionRequests: Flow<Unit> = emptyFlow(),
    initialPageName: String = SettingsPage.Root.name,
    requestedPageName: String? = null,
    onRequestedPageConsumed: () -> Unit = {},
    rootActionsEnabled: Boolean = true,
    isSelectedTab: Boolean = true,
    onNavigatePage: ((pageName: String, title: String) -> Unit)? = null,
    onExternalBack: (() -> Unit)? = null,
    desktopPageName: String? = null,
    desktopCategoryName: String? = null,
    onDesktopPageChange: ((String) -> Unit)? = null,
    onDesktopCategoryChange: ((String) -> Unit)? = null,
    onDesktopBack: (() -> Unit)? = null,
    showInternalHeader: Boolean = true,
    onSwitchProfile: (() -> Unit)? = null,
    onAddProfile: (() -> Unit)? = null,
    onHomescreenClick: () -> Unit = {},
    onMetaScreenClick: () -> Unit = {},
    onContinueWatchingClick: () -> Unit = {},
    onAddonsClick: () -> Unit = {},
    onPluginsClick: () -> Unit = {},
    onAccountClick: () -> Unit = {},
    onSupportersContributorsClick: () -> Unit = {},
    onLicensesAttributionsClick: () -> Unit = {},
    onCheckForUpdatesClick: (() -> Unit)? = null,
    onTestUpdateBannerClick: (() -> Unit)? = null,
    onCollectionsClick: () -> Unit = {},
    /** Desktop Catalogs & discovery: open the collection editor on a new collection. */
    onWatchPartyClick: () -> Unit = {},
    /** Desktop Profiles page: switch to a profile (the top bar switcher's route, after any PIN). */
    onProfileSelected: ((com.nuvio.app.features.profiles.NuvioProfile) -> Unit)? = null,
    /** Desktop Watch party page: open the party screen, with a code to join or "" for the current party. */
    onOpenWatchParty: ((code: String) -> Unit)? = null,
    onNewCollectionClick: (() -> Unit)? = null,
    /** Desktop Overview's Update tile: whether an update is ready. */
    updaterState: kotlinx.coroutines.flow.StateFlow<com.nuvio.app.features.updater.AppUpdaterUiState>? = null,
) {
    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
    ) {
        val screenActive = LocalScreenActive.current
        val pageStateHolder = rememberSaveableStateHolder()

        val selectedTheme by remember {
            ThemeSettingsRepository.ensureLoaded()
            ThemeSettingsRepository.selectedTheme
        }.collectAsStateWithLifecycle()
        val amoledEnabled by remember { ThemeSettingsRepository.amoledEnabled }.collectAsStateWithLifecycle()
        val useNativeNavigation = LocalUseNativeNavigation.current
        val liquidGlassNativeTabBarSupported = remember(useNativeNavigation) {
            !useNativeNavigation && isLiquidGlassNativeTabBarSupported()
        }
        val selectedAppLanguage by remember { ThemeSettingsRepository.selectedAppLanguage }.collectAsStateWithLifecycle()
        val appIconState by remember {
            AppIconRepository.ensureLoaded()
            AppIconRepository.state
        }.collectAsStateWithLifecycle()
        val appIconScope = rememberCoroutineScope()
        val onAppIconSelected: (AppIconOption) -> Unit = { icon ->
            appIconScope.launch { AppIconRepository.select(icon) }
        }
        val tmdbSettings by remember {
            TmdbSettingsRepository.ensureLoaded()
            TmdbSettingsRepository.uiState
        }.collectAsStateWithLifecycle()
        val mdbListSettings by remember {
            MdbListSettingsRepository.ensureLoaded()
            MdbListSettingsRepository.uiState
        }.collectAsStateWithLifecycle()
        val debridSettings by remember {
            DebridSettingsRepository.ensureLoaded()
            DebridSettingsRepository.uiState
        }.collectAsStateWithLifecycle()
        val traktAuthUiState by remember {
            TraktAuthRepository.ensureLoaded()
            TraktAuthRepository.uiState
        }.collectAsStateWithLifecycle()
        val simklAuthUiState by remember {
            SimklAuthRepository.ensureLoaded()
            SimklAuthRepository.uiState
        }.collectAsStateWithLifecycle()
        val traktCommentsEnabled by remember {
            TraktCommentsSettings.ensureLoaded()
            TraktCommentsSettings.enabled
        }.collectAsStateWithLifecycle()
        val mdbListConnected by remember {
            MdbListTracker.ensureLoaded()
            MdbListTracker.isAuthenticated
        }.collectAsStateWithLifecycle()
        val trackingSettingsUiState by remember {
            TrackingSettingsRepository.ensureLoaded()
            TrackingSettingsRepository.uiState
        }.collectAsStateWithLifecycle()
        val addonsUiState by remember {
            AddonRepository.initialize()
            AddonRepository.uiState
        }.collectAsStateWithLifecycle()
        val homescreenCatalogRefreshKey = remember(addonsUiState.addons) {
            buildAddonCatalogRefreshSignature(addonsUiState.addons)
        }
        val addonManifestsLoading = addonsUiState.addons.hasPendingEnabledManifests()
        val addonManifestErrorMessage = addonsUiState.addons.firstEnabledManifestError()
        val homescreenSettingsUiState by remember {
            HomeCatalogSettingsRepository.snapshot()
            HomeCatalogSettingsRepository.uiState
        }.collectAsStateWithLifecycle()
        val collections by CollectionRepository.collections.collectAsStateWithLifecycle()
        val metaScreenSettingsUiState by remember {
            MetaScreenSettingsRepository.ensureLoaded()
            MetaScreenSettingsRepository.uiState
        }.collectAsStateWithLifecycle()
        val continueWatchingPreferencesUiState by remember {
            ContinueWatchingPreferencesRepository.ensureLoaded()
            ContinueWatchingPreferencesRepository.uiState
        }.collectAsStateWithLifecycle()
        val posterCardStyleUiState by remember {
            PosterCardStyleRepository.ensureLoaded()
            PosterCardStyleRepository.uiState
        }.collectAsStateWithLifecycle()
        val episodeReleaseNotificationsUiState by remember {
            EpisodeReleaseNotificationsRepository.ensureLoaded()
            EpisodeReleaseNotificationsRepository.uiState
        }.collectAsStateWithLifecycle()
        val profileSettingsState by remember {
            ProfileRepository.state
        }.collectAsStateWithLifecycle()

        LaunchedEffect(homescreenCatalogRefreshKey) {
            val enabledAddons = addonsUiState.addons.enabledAddons()
            if (!enabledAddons.isWaitingForFirstEnabledManifest()) {
                HomeCatalogSettingsRepository.syncCatalogs(enabledAddons)
            }
        }

        LaunchedEffect(Unit) {
            CollectionRepository.initialize()
        }

        LaunchedEffect(collections) {
            HomeCatalogSettingsRepository.syncCollections(collections)
        }

        val initialPage = remember(initialPageName) {
            runCatching { SettingsPage.valueOf(initialPageName) }
                .getOrDefault(SettingsPage.Root)
                .takeIf { it.isEnabledByPolicy() }
                ?: SettingsPage.Root
        }
        var localPage by rememberSaveable(initialPageName) { mutableStateOf(initialPage.name) }
        val currentPage = desktopPageName ?: localPage
        fun setCurrentPage(value: String) {
            if (desktopPageName != null && onDesktopPageChange != null) onDesktopPageChange(value)
            else localPage = value
        }
        val scrollToTopRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        val pageTitles = if (onNavigatePage != null) settingsPageTitles() else emptyMap()
        val page = remember(currentPage) {
            runCatching { SettingsPage.valueOf(currentPage) }
                .getOrDefault(SettingsPage.Root)
                // Desktop: an old page name opens the rail page that holds it now.
                .let { if (isDesktop) it.desktopCanonicalPage() else it }
                .takeIf { it.isEnabledByPolicy() }
                ?: SettingsPage.Root
        }
        val previousPage = page.previousPage()

        fun openPage(targetPage: SettingsPage) {
            if (!targetPage.isEnabledByPolicy()) return
            val externalNavigator = onNavigatePage
            if (externalNavigator == null) {
                setCurrentPage(targetPage.name)
                return
            }
            if (targetPage == SettingsPage.Root && onExternalBack != null) {
                onExternalBack()
                return
            }
            externalNavigator(
                targetPage.name,
                pageTitles.getValue(targetPage),
            )
        }

        fun navigateBack() {
            if (desktopPageName != null && onDesktopBack != null) {
                onDesktopBack()
                return
            }
            val parentPage = previousPage ?: return
            if (onNavigatePage != null && onExternalBack != null) {
                onExternalBack()
            } else {
                setCurrentPage(parentPage.name)
            }
        }

        val openHomescreen = if (onNavigatePage != null || desktopPageName != null) ({ openPage(SettingsPage.Homescreen) }) else onHomescreenClick
        val openMetaScreen = if (onNavigatePage != null || desktopPageName != null) ({ openPage(SettingsPage.MetaScreen) }) else onMetaScreenClick
        val openContinueWatching = if (onNavigatePage != null || desktopPageName != null) {
            { openPage(SettingsPage.ContinueWatching) }
        } else onContinueWatchingClick
        val openAddons = if (onNavigatePage != null || desktopPageName != null) ({ openPage(SettingsPage.Addons) }) else onAddonsClick
        val openPlugins = if (onNavigatePage != null || desktopPageName != null) ({ openPage(SettingsPage.Plugins) }) else onPluginsClick
        val openAccount = if (onNavigatePage != null || desktopPageName != null) ({ openPage(SettingsPage.Account) }) else onAccountClick
        val openSupportersContributors = if (onNavigatePage != null || desktopPageName != null) {
            { openPage(SettingsPage.SupportersContributors) }
        } else onSupportersContributorsClick
        val openLicensesAttributions = if (onNavigatePage != null || desktopPageName != null) {
            { openPage(SettingsPage.LicensesAttributions) }
        } else {
            onLicensesAttributionsClick
        }

        LaunchedEffect(page, currentPage) {
            if (page.name != currentPage) {
                setCurrentPage(page.name)
            }
        }

        ScreenActivityEffect(rootActionRequests, rootActionsEnabled, page) { active ->
            if (!active || !rootActionsEnabled) return@ScreenActivityEffect
            rootActionRequests.collect {
                val pageToOpen = page.previousPage()
                if (pageToOpen != null) {
                    navigateBack()
                } else {
                    scrollToTopRequests.tryEmit(Unit)
                }
            }
        }

        ScreenActivityEffect(requestedPageName, rootActionsEnabled) { active ->
            if (!active || !rootActionsEnabled) return@ScreenActivityEffect
            val requestedPage = requestedPageName ?: return@ScreenActivityEffect
            val targetPage = runCatching { SettingsPage.valueOf(requestedPage) }.getOrNull()
            if (targetPage == null || !targetPage.isEnabledByPolicy()) {
                onRequestedPageConsumed()
                return@ScreenActivityEffect
            }
            openPage(targetPage)
            onRequestedPageConsumed()
        }

        PlatformBackHandler(
            enabled = screenActive && previousPage != null && (rootActionsEnabled || onExternalBack != null),
            onBack = ::navigateBack,
        )

        if (isSelectedTab || page == SettingsPage.Root) {
            pageStateHolder.SaveableStateProvider("content") {
                // Desktop always uses the rail shell, whatever the window width.
                if (maxWidth >= 960.dp || isDesktop) {
                    TabletSettingsScreen(
                        page = page,
                        desktopCategoryName = desktopCategoryName,
                        onDesktopCategoryChange = onDesktopCategoryChange,
                        topChromePadding = topChromePadding,
                        scrollToTopRequests = scrollToTopRequests,
                        onPageChange = ::openPage,
                        onNavigateBack = ::navigateBack,
                        showInternalHeader = showInternalHeader,
                        rememberLastProfileEnabled = profileSettingsState.rememberLastProfileEnabled,
                        selectedTheme = selectedTheme,
                        onThemeSelected = ThemeSettingsRepository::setTheme,
                        amoledEnabled = amoledEnabled,
                        onAmoledToggle = ThemeSettingsRepository::setAmoled,
                        liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                        appIconState = appIconState,
                        onAppIconSelected = onAppIconSelected,
                        onAppIconFailureDismissed = AppIconRepository::clearFailure,
                        selectedAppLanguage = selectedAppLanguage,
                        onAppLanguageSelected = ThemeSettingsRepository::setAppLanguage,
                        episodeReleaseNotificationsUiState = episodeReleaseNotificationsUiState,
                        tmdbSettings = tmdbSettings,
                        mdbListSettings = mdbListSettings,
                        debridSettings = debridSettings,
                        traktAuthUiState = traktAuthUiState,
                        simklAuthUiState = simklAuthUiState,
                        traktCommentsEnabled = traktCommentsEnabled,
                        mdbListConnected = mdbListConnected,
                        trackingSettingsUiState = trackingSettingsUiState,
                        homescreenHeroEnabled = homescreenSettingsUiState.heroEnabled,
                        homescreenShowCatalogType = homescreenSettingsUiState.showCatalogType,
                        homescreenHideUnreleasedContent = homescreenSettingsUiState.hideUnreleasedContent,
                        homescreenItems = homescreenSettingsUiState.items,
                        homescreenCatalogLoading = addonManifestsLoading,
                        homescreenCatalogErrorMessage = addonManifestErrorMessage,
                        metaScreenSettingsUiState = metaScreenSettingsUiState,
                        continueWatchingPreferencesUiState = continueWatchingPreferencesUiState,
                        posterCardStyleUiState = posterCardStyleUiState,
                        onSwitchProfile = onSwitchProfile,
                        onAddProfile = onAddProfile,
                        onSupportersContributorsClick = openSupportersContributors,
                        onLicensesAttributionsClick = openLicensesAttributions,
                        onCheckForUpdatesClick = onCheckForUpdatesClick,
                        onTestUpdateBannerClick = onTestUpdateBannerClick,
                        onCollectionsClick = onCollectionsClick,
                        onWatchPartyClick = onWatchPartyClick,
                        onProfileSelected = onProfileSelected,
                        onOpenWatchParty = onOpenWatchParty,
                        onNewCollectionClick = onNewCollectionClick,
                        updaterState = updaterState,
                    )
                } else {
                    MobileSettingsScreen(
                        page = page,
                        isTabletLayout = maxWidth >= 768.dp,
                        topChromePadding = topChromePadding,
                        scrollToTopRequests = scrollToTopRequests,
                        onPageChange = ::openPage,
                        onNavigateBack = ::navigateBack,
                        showInternalHeader = showInternalHeader,
                        rememberLastProfileEnabled = profileSettingsState.rememberLastProfileEnabled,
                        selectedTheme = selectedTheme,
                        onThemeSelected = ThemeSettingsRepository::setTheme,
                        amoledEnabled = amoledEnabled,
                        onAmoledToggle = ThemeSettingsRepository::setAmoled,
                        liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                        appIconState = appIconState,
                        onAppIconSelected = onAppIconSelected,
                        onAppIconFailureDismissed = AppIconRepository::clearFailure,
                        selectedAppLanguage = selectedAppLanguage,
                        onAppLanguageSelected = ThemeSettingsRepository::setAppLanguage,
                        episodeReleaseNotificationsUiState = episodeReleaseNotificationsUiState,
                        tmdbSettings = tmdbSettings,
                        mdbListSettings = mdbListSettings,
                        debridSettings = debridSettings,
                        traktAuthUiState = traktAuthUiState,
                        simklAuthUiState = simklAuthUiState,
                        traktCommentsEnabled = traktCommentsEnabled,
                        mdbListConnected = mdbListConnected,
                        trackingSettingsUiState = trackingSettingsUiState,
                        homescreenHeroEnabled = homescreenSettingsUiState.heroEnabled,
                        homescreenShowCatalogType = homescreenSettingsUiState.showCatalogType,
                        homescreenHideUnreleasedContent = homescreenSettingsUiState.hideUnreleasedContent,
                        homescreenItems = homescreenSettingsUiState.items,
                        homescreenCatalogLoading = addonManifestsLoading,
                        homescreenCatalogErrorMessage = addonManifestErrorMessage,
                        metaScreenSettingsUiState = metaScreenSettingsUiState,
                        continueWatchingPreferencesUiState = continueWatchingPreferencesUiState,
                        posterCardStyleUiState = posterCardStyleUiState,
                        onSwitchProfile = onSwitchProfile,
                        onHomescreenClick = openHomescreen,
                        onMetaScreenClick = openMetaScreen,
                        onContinueWatchingClick = openContinueWatching,
                        onAddonsClick = openAddons,
                        onPluginsClick = openPlugins,
                        onAccountClick = openAccount,
                        onSupportersContributorsClick = openSupportersContributors,
                        onLicensesAttributionsClick = openLicensesAttributions,
                        onCheckForUpdatesClick = onCheckForUpdatesClick,
                        onTestUpdateBannerClick = onTestUpdateBannerClick,
                        onCollectionsClick = onCollectionsClick,
                        onWatchPartyClick = onWatchPartyClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun MobileSettingsScreen(
    page: SettingsPage,
    isTabletLayout: Boolean = false,
    topChromePadding: Dp? = null,
    scrollToTopRequests: Flow<Unit>,
    onPageChange: (SettingsPage) -> Unit,
    onNavigateBack: () -> Unit,
    showInternalHeader: Boolean,
    rememberLastProfileEnabled: Boolean,
    selectedTheme: AppTheme,
    onThemeSelected: (AppTheme) -> Unit,
    amoledEnabled: Boolean,
    onAmoledToggle: (Boolean) -> Unit,
    liquidGlassNativeTabBarSupported: Boolean,
    appIconState: AppIconSettingsState,
    onAppIconSelected: (AppIconOption) -> Unit,
    onAppIconFailureDismissed: () -> Unit,
    selectedAppLanguage: AppLanguage,
    onAppLanguageSelected: (AppLanguage) -> Unit,
    episodeReleaseNotificationsUiState: EpisodeReleaseNotificationsUiState,
    tmdbSettings: TmdbSettings,
    mdbListSettings: MdbListSettings,
    debridSettings: DebridSettings,
    traktAuthUiState: TraktAuthUiState,
    simklAuthUiState: SimklAuthUiState,
    traktCommentsEnabled: Boolean,
    mdbListConnected: Boolean,
    trackingSettingsUiState: TrackingSettingsUiState,
    homescreenHeroEnabled: Boolean,
    homescreenShowCatalogType: Boolean,
    homescreenHideUnreleasedContent: Boolean,
    homescreenItems: List<HomeCatalogSettingsItem>,
    homescreenCatalogLoading: Boolean,
    homescreenCatalogErrorMessage: String?,
    metaScreenSettingsUiState: MetaScreenSettingsUiState,
    continueWatchingPreferencesUiState: ContinueWatchingPreferencesUiState,
    posterCardStyleUiState: PosterCardStyleUiState,
    onSwitchProfile: (() -> Unit)? = null,
    onHomescreenClick: () -> Unit = {},
    onMetaScreenClick: () -> Unit = {},
    onContinueWatchingClick: () -> Unit = {},
    onAddonsClick: () -> Unit = {},
    onPluginsClick: () -> Unit = {},
    onAccountClick: () -> Unit = {},
    onSupportersContributorsClick: () -> Unit = {},
    onLicensesAttributionsClick: () -> Unit = {},
    onCheckForUpdatesClick: (() -> Unit)? = null,
    onTestUpdateBannerClick: (() -> Unit)? = null,
    onCollectionsClick: () -> Unit = {},
    onWatchPartyClick: () -> Unit = {},
) {
    val saveableStateHolder = rememberSaveableStateHolder()
    saveableStateHolder.SaveableStateProvider(page.name) {
        var settingsSearchQuery by rememberSaveable { mutableStateOf("") }
        var rootSearchVisible by rememberSaveable { mutableStateOf(false) }
        var rootSearchRevealAnimating by rememberSaveable { mutableStateOf(false) }
        val listState = rememberLazyListState()
        ScreenActivityEffect(listState) { screenActive ->
            if (!screenActive) listState.stopScroll()
        }
        val hapticFeedback = LocalHapticFeedback.current
        val hapticScope = rememberCoroutineScope()
        val rootSearchRevealConnection = rememberSettingsRootSearchRevealConnection(
            page = page,
            listState = listState,
            query = settingsSearchQuery,
            searchVisible = rootSearchVisible,
        ) {
            rootSearchVisible = true
            rootSearchRevealAnimating = true
            hapticScope.launch {
                delay(SettingsSearchRevealHapticDelayMillis)
                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
        fun openSearchTarget(target: SettingsSearchTarget) {
            when (target) {
                is SettingsSearchTarget.Page -> when (target.page) {
                    SettingsPage.Account -> onAccountClick()
                    SettingsPage.SupportersContributors -> {
                        if (AppFeaturePolicy.supportersContributorsPageEnabled) {
                            onSupportersContributorsClick()
                        }
                    }
                    SettingsPage.LicensesAttributions -> onLicensesAttributionsClick()
                    SettingsPage.ContinueWatching -> onContinueWatchingClick()
                    SettingsPage.Addons -> onAddonsClick()
                    SettingsPage.Plugins -> {
                        if (AppFeaturePolicy.pluginsEnabled) {
                            onPluginsClick()
                        }
                    }
                    SettingsPage.Homescreen -> onHomescreenClick()
                    SettingsPage.MetaScreen -> onMetaScreenClick()
                    else -> onPageChange(target.page)
                }
                SettingsSearchTarget.Collections -> onCollectionsClick()
                SettingsSearchTarget.SwitchProfile -> onSwitchProfile?.invoke()
                SettingsSearchTarget.CheckForUpdates -> onCheckForUpdatesClick?.invoke()
            }
        }

        LaunchedEffect(rootSearchRevealAnimating) {
            if (rootSearchRevealAnimating) {
                delay(SettingsSearchRevealAnimationMillis)
                rootSearchRevealAnimating = false
            }
        }

        LaunchedEffect(scrollToTopRequests) {
            scrollToTopRequests.collect {
                listState.animateScrollToItem(0)
            }
        }

        val watchPartyRowClick = watchPartyRow(onWatchPartyClick)
        NuvioScreen(
            modifier = Modifier.nestedScroll(rootSearchRevealConnection),
            topPadding = if (topChromePadding != null) 0.dp else null,
            listState = listState,
        ) {
            if (showInternalHeader) {
                stickyHeader {
                    val previousPage = page.previousPage()
                    NuvioScreenHeader(
                        title = stringResource(page.titleRes),
                        topPadding = topChromePadding,
                        onBack = previousPage?.let { { onNavigateBack() } },
                    )
                }
            } else {
                item { Spacer(modifier = Modifier.height(44.dp)) }
            }

            when (page) {
                SettingsPage.Root -> {
                    settingsSearchRootContent(
                        query = settingsSearchQuery,
                        entries = {
                            settingsSearchEntries(
                                isTablet = false,
                                pluginsEnabled = AppFeaturePolicy.pluginsEnabled,
                                notificationsEnabled = AppFeaturePolicy.notificationsEnabled,
                                externalPlayerSupported = AppFeaturePolicy.externalPlayerSupported,
                                supportersContributorsPageEnabled = AppFeaturePolicy.supportersContributorsPageEnabled,
                                accountDeletionEnabled = AppFeaturePolicy.accountDeletionEnabled,
                                personalMediaAddonCopyEnabled = AppFeaturePolicy.personalMediaAddonCopyEnabled,
                                liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                                switchProfileAvailable = onSwitchProfile != null,
                                checkForUpdatesAvailable = onCheckForUpdatesClick != null,
                            )
                        },
                        isTablet = false,
                        showSearchField = rootSearchVisible,
                        animateSearchField = rootSearchRevealAnimating,
                        onQueryChange = { settingsSearchQuery = it },
                        onTargetClick = { openSearchTarget(it) },
                    )
                    if (settingsSearchQuery.isBlank()) {
                        settingsRootContent(
                            isTablet = false,
                            onPageClick = { openSearchTarget(SettingsSearchTarget.Page(it)) },
                            onSwitchProfileClick = onSwitchProfile,
                            onWatchPartyClick = watchPartyRowClick,
                            showNotificationsEntry = AppFeaturePolicy.notificationsEnabled,
                        )
                    }
                }
                SettingsPage.Account -> accountSettingsContent(
                    isTablet = false,
                )
                SettingsPage.SupportersContributors -> {
                    if (AppFeaturePolicy.supportersContributorsPageEnabled) {
                        supportersContributorsContent(isTablet = false)
                    }
                }
                SettingsPage.LicensesAttributions -> licensesAttributionsContent(
                    isTablet = false,
                )
                SettingsPage.Playback,
                SettingsPage.PlaybackPlayer,
                SettingsPage.PlaybackStreamSelection,
                SettingsPage.PlaybackUpNext,
                SettingsPage.PlaybackSkipSegments,
                SettingsPage.PlaybackInterface,
                SettingsPage.PlaybackAudio,
                SettingsPage.PlaybackSubtitles,
                SettingsPage.PlaybackVideo,
                SettingsPage.PlaybackBuffer,
                SettingsPage.PlaybackP2p -> playbackSettingsContent(
                    isTablet = false,
                    page = page,
                    onPageChange = onPageChange,
                )
                SettingsPage.Streams -> streamsSettingsContent(
                    isTablet = false,
                )
                SettingsPage.Appearance -> appearanceSettingsContent(
                    isTablet = isTabletLayout,
                    selectedTheme = selectedTheme,
                    onThemeSelected = onThemeSelected,
                    amoledEnabled = amoledEnabled,
                    onAmoledToggle = onAmoledToggle,
                    appIconState = appIconState,
                    onAppIconSelected = onAppIconSelected,
                    onAppIconFailureDismissed = onAppIconFailureDismissed,
                    selectedAppLanguage = selectedAppLanguage,
                    onAppLanguageSelected = onAppLanguageSelected,
                )
                SettingsPage.Layout -> layoutSettingsContent(
                    isTablet = isTabletLayout,
                    liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                    onHomescreenClick = onHomescreenClick,
                    onMetaScreenClick = onMetaScreenClick,
                    onStreamsClick = { onPageChange(SettingsPage.Streams) },
                    onCollectionsClick = onCollectionsClick,
                    onContinueWatchingClick = onContinueWatchingClick,
                    onPosterCustomizationClick = { onPageChange(SettingsPage.PosterCustomization) },
                    onHoverPreviewClick = { onPageChange(SettingsPage.HoverPreview) },
                )
                SettingsPage.HoverPreview -> hoverPreviewSettingsContent(
                    isTablet = isTabletLayout,
                    uiState = posterCardStyleUiState,
                )
                SettingsPage.About -> aboutSettingsContent(
                    isTablet = false,
                    onSupportersContributorsClick = onSupportersContributorsClick,
                    onLicensesAttributionsClick = onLicensesAttributionsClick,
                    onCheckForUpdatesClick = onCheckForUpdatesClick,
                    onTestUpdateBannerClick = onTestUpdateBannerClick,
                    showSupportersContributorsPage = AppFeaturePolicy.supportersContributorsPageEnabled,
                )
                SettingsPage.Advanced -> advancedSettingsContent(
                    isTablet = false,
                    rememberLastProfileEnabled = rememberLastProfileEnabled,
                    onPairedTvsClick = { onPageChange(SettingsPage.PairedTvs) },
                )
                SettingsPage.PairedTvs -> item { com.nuvio.app.features.handoff.PairedTvSettings { onPageChange(SettingsPage.Advanced) } }
                SettingsPage.Notifications -> if (AppFeaturePolicy.notificationsEnabled) {
                    notificationsSettingsContent(
                        isTablet = false,
                        uiState = episodeReleaseNotificationsUiState,
                    )
                }
                SettingsPage.ContinueWatching -> continueWatchingSettingsContent(
                    isTablet = false,
                    isVisible = continueWatchingPreferencesUiState.isVisible,
                    style = continueWatchingPreferencesUiState.style,
                    upNextFromFurthestEpisode = continueWatchingPreferencesUiState.upNextFromFurthestEpisode,
                    useEpisodeThumbnails = continueWatchingPreferencesUiState.useEpisodeThumbnails,
                    showUnairedNextUp = continueWatchingPreferencesUiState.showUnairedNextUp,
                    blurNextUp = continueWatchingPreferencesUiState.blurNextUp,
                    showResumePromptOnLaunch = continueWatchingPreferencesUiState.showResumePromptOnLaunch,
                    sortMode = continueWatchingPreferencesUiState.sortMode,
                    clickAction = continueWatchingPreferencesUiState.clickAction,
                )
                SettingsPage.PosterCustomization -> posterCustomizationSettingsContent(
                    isTablet = false,
                    uiState = posterCardStyleUiState,
                )
                SettingsPage.ContentDiscovery -> contentDiscoveryContent(
                    isTablet = false,
                    showPluginsEntry = AppFeaturePolicy.pluginsEnabled,
                    onAddonsClick = onAddonsClick,
                    onPluginsClick = onPluginsClick,
                    onMediaServersClick = { onPageChange(SettingsPage.MediaServers) },
                    onGo3Click = { onPageChange(SettingsPage.Go3) },
                )
                SettingsPage.Go3 -> go3SettingsContent(isTablet = false)
                SettingsPage.Addons -> addonsSettingsContent()
                SettingsPage.MediaServers -> mediaServersSettingsContent(
                    isTablet = false,
                    onServerClick = { onPageChange(SettingsPage.MediaServer) },
                )
                SettingsPage.MediaServer -> mediaServerSettingsContent(
                    isTablet = false,
                    onBack = onNavigateBack,
                )
                SettingsPage.Plugins -> if (AppFeaturePolicy.pluginsEnabled) pluginsSettingsContent() else addonsSettingsContent()
                SettingsPage.Homescreen -> homescreenSettingsContent(
                    isTablet = false,
                    heroEnabled = homescreenHeroEnabled,
                    showCatalogType = homescreenShowCatalogType,
                    hideUnreleasedContent = homescreenHideUnreleasedContent,
                    items = homescreenItems,
                    isCatalogLoading = homescreenCatalogLoading,
                    catalogErrorMessage = homescreenCatalogErrorMessage,
                )
                SettingsPage.MetaScreen -> metaScreenSettingsContent(
                    isTablet = false,
                    uiState = metaScreenSettingsUiState,
                )
                SettingsPage.Integrations -> integrationsContent(
                    isTablet = false,
                    onTmdbClick = { onPageChange(SettingsPage.TmdbEnrichment) },
                    onMdbListClick = { onPageChange(SettingsPage.MdbListRatings) },
                    onDebridClick = { onPageChange(SettingsPage.Debrid) },
                )
                SettingsPage.TmdbEnrichment -> tmdbSettingsContent(
                    isTablet = false,
                    settings = tmdbSettings,
                )
                SettingsPage.MdbListRatings -> mdbListSettingsContent(
                    isTablet = false,
                    settings = mdbListSettings,
                )
                SettingsPage.Debrid, SettingsPage.DebridFilters -> debridSettingsContent(
                    isTablet = false,
                    settings = debridSettings,
                )
                SettingsPage.Profiles,
                SettingsPage.WatchParty,
                SettingsPage.NavigationBackground,
                SettingsPage.Downloads -> Unit
                SettingsPage.TraktAuthentication -> trackingSettingsContent(
                    isTablet = false,
                    traktUiState = traktAuthUiState,
                    simklUiState = simklAuthUiState,
                    settingsUiState = trackingSettingsUiState,
                    commentsEnabled = traktCommentsEnabled,
                    mdbListConnected = mdbListConnected,
                    onCommentsEnabledChange = TraktCommentsSettings::setEnabled,
                )
            }
        }
    }
}

@Composable
private fun rememberSettingsRootSearchRevealConnection(
    page: SettingsPage,
    listState: LazyListState,
    query: String,
    searchVisible: Boolean,
    onReveal: () -> Unit,
): NestedScrollConnection {
    val revealThresholdPx = with(LocalDensity.current) { SettingsSearchRevealThreshold.toPx() }
    val currentOnReveal by rememberUpdatedState(onReveal)
    var pullDistancePx by remember(page) { mutableStateOf(0f) }
    var revealTriggered by remember(page) { mutableStateOf(false) }

    return remember(page, listState, query, searchVisible, revealThresholdPx) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val isRootAtTop = page == SettingsPage.Root &&
                    listState.firstVisibleItemIndex == 0 &&
                    listState.firstVisibleItemScrollOffset == 0
                val canRevealSearch = isRootAtTop && !searchVisible && !revealTriggered && query.isBlank()

                if (canRevealSearch && available.y > 0f) {
                    pullDistancePx += available.y
                    if (pullDistancePx >= revealThresholdPx) {
                        pullDistancePx = 0f
                        revealTriggered = true
                        currentOnReveal()
                    }
                } else if (!isRootAtTop || available.y < 0f) {
                    pullDistancePx = 0f
                }

                return Offset.Zero
            }
        }
    }
}

@Composable
private fun TabletSettingsScreen(
    page: SettingsPage,
    desktopCategoryName: String? = null,
    onDesktopCategoryChange: ((String) -> Unit)? = null,
    topChromePadding: Dp? = null,
    scrollToTopRequests: Flow<Unit>,
    onPageChange: (SettingsPage) -> Unit,
    onNavigateBack: () -> Unit,
    showInternalHeader: Boolean,
    rememberLastProfileEnabled: Boolean,
    selectedTheme: AppTheme,
    onThemeSelected: (AppTheme) -> Unit,
    amoledEnabled: Boolean,
    onAmoledToggle: (Boolean) -> Unit,
    liquidGlassNativeTabBarSupported: Boolean,
    appIconState: AppIconSettingsState,
    onAppIconSelected: (AppIconOption) -> Unit,
    onAppIconFailureDismissed: () -> Unit,
    selectedAppLanguage: AppLanguage,
    onAppLanguageSelected: (AppLanguage) -> Unit,
    episodeReleaseNotificationsUiState: EpisodeReleaseNotificationsUiState,
    tmdbSettings: TmdbSettings,
    mdbListSettings: MdbListSettings,
    debridSettings: DebridSettings,
    traktAuthUiState: TraktAuthUiState,
    simklAuthUiState: SimklAuthUiState,
    traktCommentsEnabled: Boolean,
    mdbListConnected: Boolean,
    trackingSettingsUiState: TrackingSettingsUiState,
    homescreenHeroEnabled: Boolean,
    homescreenShowCatalogType: Boolean,
    homescreenHideUnreleasedContent: Boolean,
    homescreenItems: List<HomeCatalogSettingsItem>,
    homescreenCatalogLoading: Boolean,
    homescreenCatalogErrorMessage: String?,
    metaScreenSettingsUiState: MetaScreenSettingsUiState,
    continueWatchingPreferencesUiState: ContinueWatchingPreferencesUiState,
    posterCardStyleUiState: PosterCardStyleUiState,
    onSwitchProfile: (() -> Unit)? = null,
    onAddProfile: (() -> Unit)? = null,
    onSupportersContributorsClick: () -> Unit = {},
    onLicensesAttributionsClick: () -> Unit = {},
    onCheckForUpdatesClick: (() -> Unit)? = null,
    onTestUpdateBannerClick: (() -> Unit)? = null,
    onCollectionsClick: () -> Unit = {},
    onWatchPartyClick: () -> Unit = {},
    onProfileSelected: ((com.nuvio.app.features.profiles.NuvioProfile) -> Unit)? = null,
    onOpenWatchParty: ((code: String) -> Unit)? = null,
    onNewCollectionClick: (() -> Unit)? = null,
    updaterState: kotlinx.coroutines.flow.StateFlow<com.nuvio.app.features.updater.AppUpdaterUiState>? = null,
) {
    val navBarScrollState = LocalNuvioNavBarScrollState.current
    var localCategory by rememberSaveable { mutableStateOf(SettingsCategory.Look.name) }
    val selectedCategory = if (desktopCategoryName != null && page != SettingsPage.Root) page.category.name
        else desktopCategoryName ?: localCategory
    val activeCategory = settingsCategoryForName(selectedCategory)
    val statusBarPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // With the desktop sidebar there is no top bar to clear (topChromePadding is null), so the
    // mobile floating-bar fallback left an empty band above Settings (NUVIO-BUG-102).
    val topOffset = topChromePadding ?: if (isDesktop) statusBarPadding + 24.dp
        else (max(statusBarPadding + 24.dp, 48.dp) + 64.dp)

    LaunchedEffect(page) {
        if (page.opensInlineOnTablet) {
            if (desktopCategoryName == null) localCategory = page.category.name
        }
    }

    fun openInlinePage(page: SettingsPage) {
        if (desktopCategoryName == null) localCategory = page.category.name
        navBarScrollState?.expand()
        onPageChange(page)
    }

    val watchPartyClick = watchPartyRow(onWatchPartyClick)
    // Today's page bodies, shared by the tablet layout and the desktop shell (which shows several
    // of them on one rail page until each is redrawn).
    val legacyPageContent: LazyListScope.(SettingsPage) -> Unit = { p ->
                    when (p) {
                        SettingsPage.Root -> Unit
                        SettingsPage.Account -> accountSettingsContent(
                            isTablet = true,
                        )
                        SettingsPage.SupportersContributors -> {
                            if (AppFeaturePolicy.supportersContributorsPageEnabled) {
                                supportersContributorsContent(isTablet = true)
                            }
                        }
                        SettingsPage.LicensesAttributions -> licensesAttributionsContent(
                            isTablet = true,
                        )
                        SettingsPage.Playback,
                        SettingsPage.PlaybackPlayer,
                        SettingsPage.PlaybackStreamSelection,
                        SettingsPage.PlaybackUpNext,
                        SettingsPage.PlaybackSkipSegments,
                        SettingsPage.PlaybackInterface,
                        SettingsPage.PlaybackAudio,
                        SettingsPage.PlaybackSubtitles,
                        SettingsPage.PlaybackVideo,
                        SettingsPage.PlaybackBuffer,
                        SettingsPage.PlaybackP2p -> playbackSettingsContent(
                            isTablet = true,
                            page = p,
                            onPageChange = ::openInlinePage,
                        )
                        SettingsPage.Streams -> streamsSettingsContent(
                            isTablet = true,
                        )
                        SettingsPage.Appearance -> appearanceSettingsContent(
                            isTablet = true,
                            selectedTheme = selectedTheme,
                            onThemeSelected = onThemeSelected,
                            amoledEnabled = amoledEnabled,
                            onAmoledToggle = onAmoledToggle,
                            appIconState = appIconState,
                            onAppIconSelected = onAppIconSelected,
                            onAppIconFailureDismissed = onAppIconFailureDismissed,
                            selectedAppLanguage = selectedAppLanguage,
                            onAppLanguageSelected = onAppLanguageSelected,
                        )
                        SettingsPage.Layout -> layoutSettingsContent(
                            isTablet = true,
                            liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                            onHomescreenClick = { openInlinePage(SettingsPage.Homescreen) },
                            onMetaScreenClick = { openInlinePage(SettingsPage.MetaScreen) },
                            onStreamsClick = { openInlinePage(SettingsPage.Streams) },
                            onCollectionsClick = onCollectionsClick,
                            onContinueWatchingClick = { openInlinePage(SettingsPage.ContinueWatching) },
                            onPosterCustomizationClick = { openInlinePage(SettingsPage.PosterCustomization) },
                            onHoverPreviewClick = { openInlinePage(SettingsPage.HoverPreview) },
                        )
                        SettingsPage.HoverPreview -> hoverPreviewSettingsContent(
                            isTablet = true,
                            uiState = posterCardStyleUiState,
                        )
                        SettingsPage.About -> aboutSettingsContent(
                            isTablet = true,
                            onSupportersContributorsClick = { openInlinePage(SettingsPage.SupportersContributors) },
                            onLicensesAttributionsClick = { openInlinePage(SettingsPage.LicensesAttributions) },
                            onCheckForUpdatesClick = onCheckForUpdatesClick,
                            onTestUpdateBannerClick = onTestUpdateBannerClick,
                            showSupportersContributorsPage = AppFeaturePolicy.supportersContributorsPageEnabled,
                        )
                        SettingsPage.Advanced -> advancedSettingsContent(
                            isTablet = true,
                            rememberLastProfileEnabled = rememberLastProfileEnabled,
                            onPairedTvsClick = { openInlinePage(SettingsPage.PairedTvs) },
                        )
                        SettingsPage.PairedTvs -> item { com.nuvio.app.features.handoff.PairedTvSettings { openInlinePage(SettingsPage.Advanced) } }
                        SettingsPage.Notifications -> notificationsSettingsContent(
                            isTablet = true,
                            uiState = episodeReleaseNotificationsUiState,
                        )
                        SettingsPage.ContinueWatching -> continueWatchingSettingsContent(
                            isTablet = true,
                            isVisible = continueWatchingPreferencesUiState.isVisible,
                            style = continueWatchingPreferencesUiState.style,
                            upNextFromFurthestEpisode = continueWatchingPreferencesUiState.upNextFromFurthestEpisode,
                            useEpisodeThumbnails = continueWatchingPreferencesUiState.useEpisodeThumbnails,
                            showUnairedNextUp = continueWatchingPreferencesUiState.showUnairedNextUp,
                            blurNextUp = continueWatchingPreferencesUiState.blurNextUp,
                            showResumePromptOnLaunch = continueWatchingPreferencesUiState.showResumePromptOnLaunch,
                            sortMode = continueWatchingPreferencesUiState.sortMode,
                            clickAction = continueWatchingPreferencesUiState.clickAction,
                        )
                        SettingsPage.PosterCustomization -> posterCustomizationSettingsContent(
                            isTablet = true,
                            uiState = posterCardStyleUiState,
                        )
                        SettingsPage.ContentDiscovery -> contentDiscoveryContent(
                            isTablet = true,
                            showPluginsEntry = AppFeaturePolicy.pluginsEnabled,
                            onAddonsClick = { openInlinePage(SettingsPage.Addons) },
                            onPluginsClick = { openInlinePage(SettingsPage.Plugins) },
                            onMediaServersClick = { openInlinePage(SettingsPage.MediaServers) },
                            onGo3Click = { openInlinePage(SettingsPage.Go3) },
                        )
                        SettingsPage.Go3 -> go3SettingsContent(isTablet = true)
                        SettingsPage.Addons -> addonsSettingsContent()
                        SettingsPage.MediaServers -> mediaServersSettingsContent(
                            isTablet = true,
                            onServerClick = { openInlinePage(SettingsPage.MediaServer) },
                        )
                        SettingsPage.MediaServer -> mediaServerSettingsContent(
                            isTablet = true,
                            onBack = onNavigateBack,
                        )
                        SettingsPage.Plugins -> if (AppFeaturePolicy.pluginsEnabled) pluginsSettingsContent() else addonsSettingsContent()
                        SettingsPage.Homescreen -> homescreenSettingsContent(
                            isTablet = true,
                            heroEnabled = homescreenHeroEnabled,
                            showCatalogType = homescreenShowCatalogType,
                            hideUnreleasedContent = homescreenHideUnreleasedContent,
                            items = homescreenItems,
                            isCatalogLoading = homescreenCatalogLoading,
                            catalogErrorMessage = homescreenCatalogErrorMessage,
                        )
                        SettingsPage.MetaScreen -> metaScreenSettingsContent(
                            isTablet = true,
                            uiState = metaScreenSettingsUiState,
                        )
                        SettingsPage.Integrations -> integrationsContent(
                            isTablet = true,
                            onTmdbClick = { onPageChange(SettingsPage.TmdbEnrichment) },
                            onMdbListClick = { onPageChange(SettingsPage.MdbListRatings) },
                            onDebridClick = { onPageChange(SettingsPage.Debrid) },
                        )
                        SettingsPage.TmdbEnrichment -> tmdbSettingsContent(
                            isTablet = true,
                            settings = tmdbSettings,
                        )
                        SettingsPage.MdbListRatings -> mdbListSettingsContent(
                            isTablet = true,
                            settings = mdbListSettings,
                        )
                        SettingsPage.Debrid, SettingsPage.DebridFilters -> debridSettingsContent(
                            isTablet = true,
                            settings = debridSettings,
                        )
                        SettingsPage.TraktAuthentication -> trackingSettingsContent(
                            isTablet = true,
                            traktUiState = traktAuthUiState,
                            simklUiState = simklAuthUiState,
                            settingsUiState = trackingSettingsUiState,
                            commentsEnabled = traktCommentsEnabled,
                            mdbListConnected = mdbListConnected,
                            onCommentsEnabledChange = TraktCommentsSettings::setEnabled,
                        )
                        SettingsPage.Profiles -> if (onSwitchProfile != null) item {
                            SettingsGroup(isTablet = true) {
                                SettingsNavigationRow(
                                    title = stringResource(Res.string.compose_settings_root_switch_profile_title),
                                    description = stringResource(Res.string.compose_settings_root_switch_profile_description),
                                    icon = Icons.Default.People,
                                    isTablet = true,
                                    onClick = onSwitchProfile,
                                )
                            }
                        }
                        SettingsPage.WatchParty -> if (watchPartyClick != null) item {
                            SettingsGroup(isTablet = true) {
                                SettingsNavigationRow(
                                    title = stringResource(Res.string.party_title),
                                    description = stringResource(Res.string.party_settings_description),
                                    icon = Icons.Rounded.Groups,
                                    isTablet = true,
                                    onClick = watchPartyClick,
                                )
                            }
                        }
                        SettingsPage.NavigationBackground -> layoutSettingsContent(
                            isTablet = true,
                            liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                            onHomescreenClick = {},
                            onMetaScreenClick = {},
                            onStreamsClick = {},
                            onCollectionsClick = onCollectionsClick,
                            onContinueWatchingClick = {},
                            onPosterCustomizationClick = {},
                            onHoverPreviewClick = {},
                            showPageLinks = false,
                        )
                        SettingsPage.Downloads -> item { PlaybackDownloadFolderSettings(isTablet = true) }
                    }
    }

    val saveableStateHolder = rememberSaveableStateHolder()
    val categoryEntryRequester = remember { FocusRequester() }

    if (isDesktop) {
        val destinations = desktopSettingsDestinations(
            profilesAvailable = onSwitchProfile != null,
            watchPartyAvailable = watchPartyClick != null,
        )
        val openDesktopPage: (SettingsPage) -> Unit = { target ->
            navBarScrollState?.expand()
            onPageChange(target)
        }
        fun openDesktopSearchTarget(target: SettingsSearchTarget) {
            when (target) {
                is SettingsSearchTarget.Page -> if (target.page.isEnabledByPolicy()) openDesktopPage(target.page)
                SettingsSearchTarget.Collections -> onCollectionsClick()
                SettingsSearchTarget.SwitchProfile -> onSwitchProfile?.invoke()
                SettingsSearchTarget.CheckForUpdates -> onCheckForUpdatesClick?.invoke()
            }
        }
        val desktopSearchAddons by AddonRepository.uiState.collectAsStateWithLifecycle()
        // The one setting registry: rail search, Overview's cards and its Add popover.
        val registry: @Composable () -> List<SettingsSearchEntry> = {
            settingsSearchEntries(
                isTablet = true,
                pluginsEnabled = AppFeaturePolicy.pluginsEnabled,
                notificationsEnabled = AppFeaturePolicy.notificationsEnabled,
                externalPlayerSupported = AppFeaturePolicy.externalPlayerSupported,
                supportersContributorsPageEnabled = AppFeaturePolicy.supportersContributorsPageEnabled,
                accountDeletionEnabled = AppFeaturePolicy.accountDeletionEnabled,
                personalMediaAddonCopyEnabled = AppFeaturePolicy.personalMediaAddonCopyEnabled,
                liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                switchProfileAvailable = onSwitchProfile != null,
                checkForUpdatesAvailable = onCheckForUpdatesClick != null,
            )
        }
        val updater = updaterState?.collectAsStateWithLifecycle()?.value
        DesktopSettingsShell(
            page = page,
            destinations = destinations,
            topInset = topOffset,
            onOpenPage = openDesktopPage,
            searchEntries = registry,
            onOpenSearchEntry = { entry ->
                // Lands on the row, not just its page.
                com.nuvio.app.features.settings.desktop.DesktopSettingsRowFocus.request(entry)
                openDesktopSearchTarget(entry.target)
            },
            searchAddons = desktopSearchAddons.addons,
            onAddonEnabledChange = { addon, enabled -> AddonRepository.setAddonEnabled(addon.manifestUrl, enabled) },
        ) { shown, inset ->
            val destination = shown.desktopDestination
            val parent = shown.desktopParentPage
            when {
                shown == SettingsPage.Root -> DesktopSettingsOverview(
                    destinations = destinations,
                    entries = registry(),
                    topInset = inset,
                    onOpenPage = { target -> openDesktopSearchTarget(SettingsSearchTarget.Page(target)) },
                    scrollToTopRequests = scrollToTopRequests,
                    onSwitchProfile = onSwitchProfile,
                    updater = updater,
                    onCheckForUpdates = onCheckForUpdatesClick,
                )
                shown == SettingsPage.Account && shown.usesDesktopRedesignLayout() -> DesktopAccountSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_you),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.Profiles && shown.usesDesktopRedesignLayout() -> DesktopProfilesSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_you),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                    onProfileSelected = onProfileSelected,
                    onManageProfiles = onSwitchProfile,
                    onAddProfile = onAddProfile ?: onSwitchProfile,
                )
                shown == SettingsPage.WatchParty && shown.usesDesktopRedesignLayout() -> DesktopWatchPartySettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_you),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                    onOpenParty = onOpenWatchParty ?: { _ -> onWatchPartyClick() },
                )
                shown == SettingsPage.Appearance && shown.usesDesktopRedesignLayout() -> DesktopAppearanceSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_look),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.Homescreen && shown.usesDesktopRedesignLayout() -> DesktopHomeSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_look),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                    catalogsLoading = homescreenCatalogLoading,
                    catalogsError = homescreenCatalogErrorMessage,
                    onCollectionsClick = onCollectionsClick,
                )
                shown == SettingsPage.PosterCustomization && shown.usesDesktopRedesignLayout() -> DesktopPostersSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_look),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.MetaScreen && shown.usesDesktopRedesignLayout() -> DesktopDetailsSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_look),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.NavigationBackground && shown.usesDesktopRedesignLayout() -> DesktopNavigationSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_look),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.PlaybackAudio && shown.usesDesktopRedesignLayout() -> DesktopAudioSettingsPage(
                    eyebrow = stringResource(Res.string.settings_redesign_group_watch),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.PlaybackVideo && shown.usesDesktopRedesignLayout() -> DesktopVideoSettingsPage(
                    eyebrow = stringResource(Res.string.settings_redesign_group_watch),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.Downloads && shown.usesDesktopRedesignLayout() -> DesktopDownloadsSettingsPage(
                    eyebrow = stringResource(Res.string.settings_redesign_group_watch),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.PlaybackP2p && shown.usesDesktopRedesignLayout() -> DesktopP2pSettingsPage(
                    eyebrow = stringResource(Res.string.settings_redesign_group_watch),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.PlaybackUpNext && shown.usesDesktopRedesignLayout() -> DesktopUpNextSettingsPage(
                    eyebrow = stringResource(Res.string.settings_redesign_group_watch),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.PlaybackPlayer && shown.usesDesktopRedesignLayout() -> DesktopPlayerSettingsPage(
                    eyebrow = stringResource(Res.string.settings_redesign_group_watch),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.PlaybackStreamSelection && shown.usesDesktopRedesignLayout() -> DesktopStreamsSettingsPage(
                    eyebrow = stringResource(Res.string.settings_redesign_group_watch),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.Addons && shown.usesDesktopRedesignLayout() -> DesktopAddonsSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_content),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.Plugins && shown.usesDesktopRedesignLayout() && AppFeaturePolicy.pluginsEnabled -> DesktopPluginsSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_content),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.ContentDiscovery && shown.usesDesktopRedesignLayout() -> DesktopCatalogsSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_content),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                    onCollectionsClick = onCollectionsClick,
                    onNewCollectionClick = onNewCollectionClick,
                )
                shown == SettingsPage.MediaServers && shown.usesDesktopRedesignLayout() -> DesktopMediaServersSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_content),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                    onServerClick = { openDesktopPage(SettingsPage.MediaServer) },
                )
                shown == SettingsPage.MediaServer && shown.usesDesktopRedesignLayout() -> DesktopMediaServerSettingsPage(
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                    onBack = onNavigateBack,
                )
                shown == SettingsPage.TraktAuthentication && shown.usesDesktopRedesignLayout() -> DesktopTrackingSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_services),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.Debrid && shown.usesDesktopRedesignLayout() -> DesktopDebridSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_services),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                    onOpenFilters = { openDesktopPage(SettingsPage.DebridFilters) },
                )
                shown == SettingsPage.Notifications && shown.usesDesktopRedesignLayout() && AppFeaturePolicy.notificationsEnabled -> DesktopNotificationsSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_system),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.LicensesAttributions && shown.usesDesktopRedesignLayout() -> DesktopLicensesAttributionsPage(
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                    onBack = onNavigateBack,
                )
                shown == SettingsPage.About && shown.usesDesktopRedesignLayout() -> DesktopAboutSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_system),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                    onSupportersContributorsClick = { openDesktopPage(SettingsPage.SupportersContributors) },
                    onLicensesAttributionsClick = { openDesktopPage(SettingsPage.LicensesAttributions) },
                    onCheckForUpdatesClick = onCheckForUpdatesClick,
                    onTestUpdateBannerClick = onTestUpdateBannerClick,
                    showSupportersContributorsPage = AppFeaturePolicy.supportersContributorsPageEnabled,
                )
                shown == SettingsPage.Advanced && shown.usesDesktopRedesignLayout() -> DesktopAdvancedSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_system),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.DebridFilters && shown.usesDesktopRedesignLayout() -> DesktopDebridFiltersSettingsPage(
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                    onBack = onNavigateBack,
                )
                shown == SettingsPage.TmdbEnrichment && shown.usesDesktopRedesignLayout() -> DesktopTmdbSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_services),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.MdbListRatings && shown.usesDesktopRedesignLayout() -> DesktopRatingsSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_services),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                    onOpenTracking = { openDesktopPage(SettingsPage.TraktAuthentication) },
                )
                shown == SettingsPage.Integrations && shown.usesDesktopRedesignLayout() -> DesktopIntegrationsSettingsPage(
                    eyebrow = stringResource(Res.string.settings_rail_group_services),
                    topInset = inset,
                    scrollToTopRequests = scrollToTopRequests,
                )
                shown == SettingsPage.PlaybackSubtitles && shown.usesDesktopRedesignLayout() -> DesktopSubtitlesSettingsPage(
                    topInset = inset,
                    onBack = null,
                    backLabel = stringResource(Res.string.settings_redesign_group_watch),
                    scrollToTopRequests = scrollToTopRequests,
                )
                else -> {
                    val collectionsTitle = stringResource(Res.string.collections_header)
                    val collectionsDescription = stringResource(Res.string.settings_content_discovery_collections_description)
                    // Pages not redrawn yet (System and About's sub-pages): today's bodies on the redesigned
                    // layout, drawn with the redesign's rows. Their strings load here first, outside the list.
                    PreloadSettingsStrings(
                        "settings_advanced_", "settings_notifications_", "settings_licenses_", "settings_paired_",
                        "settings_supporters_", "community_", "updates_", "sentry_", "compose_about_",
                        "compose_settings_", "handoff_", "tv_handoff_", "action_",
                    )
                    DesktopSettingsPageLayout(
                        eyebrow = if (parent != null) stringResource(parent.desktopDestination.titleRes)
                            else destination.group?.let { stringResource(it.labelRes) }.orEmpty(),
                        title = stringResource(if (parent != null) shown.titleRes else destination.titleRes),
                        description = if (parent != null) "" else stringResource(destination.descriptionRes),
                        sections = emptyList(),
                        topInset = inset,
                        onBack = if (parent != null) onNavigateBack else null,
                        scrollToTopRequests = scrollToTopRequests,
                    ) {
                        (if (parent != null) listOf(shown) else destination.hosts).forEach { legacyPageContent(it) }
                        if (parent == null && destination == DesktopSettingsDestination.Home) {
                            // Today's Layout page links Collections beside Home's settings.
                            item {
                                SettingsGroup(isTablet = true) {
                                    SettingsNavigationRow(
                                        title = collectionsTitle,
                                        description = collectionsDescription,
                                        isTablet = true,
                                        onClick = onCollectionsClick,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    Row(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier
                .width(280.dp)
                .fillMaxSize(),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topOffset),
            ) {
                Text(
                    text = stringResource(Res.string.compose_settings_page_root),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 20.dp),
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Spacer(modifier = Modifier.height(10.dp))
                SettingsCategory.entries.forEach { category ->
                    SettingsSidebarItem(
                        label = stringResource(category.labelRes),
                        icon = category.icon,
                        selected = category == activeCategory,
                        onClick = {
                            if (category != activeCategory || page != SettingsPage.Root) {
                                if (onDesktopCategoryChange != null) {
                                    onDesktopCategoryChange(category.name)
                                } else localCategory = category.name
                                navBarScrollState?.expand()
                                if (onDesktopCategoryChange == null && page != SettingsPage.Root) {
                                    onPageChange(SettingsPage.Root)
                                }
                            }
                        },
                        modifier = Modifier
                            .focusProperties {
                                if (category == SettingsCategory.entries.first()) {
                                    up = FocusRequester.Cancel
                                }
                                if (category == SettingsCategory.entries.last()) {
                                    down = FocusRequester.Cancel
                                }
                                right = ContentEntry.requester
                            }
                            .then(
                                if (category == activeCategory) {
                                    Modifier.focusRequester(categoryEntryRequester)
                                } else {
                                    Modifier
                                },
                            ),
                    )
                }
            }
        }

        saveableStateHolder.SaveableStateProvider(page.name) {
            var settingsSearchQuery by rememberSaveable { mutableStateOf("") }
            var rootSearchVisible by rememberSaveable { mutableStateOf(false) }
            var rootSearchRevealAnimating by rememberSaveable { mutableStateOf(false) }
            val hapticFeedback = LocalHapticFeedback.current
            val hapticScope = rememberCoroutineScope()
            fun openSearchTarget(target: SettingsSearchTarget) {
                when (target) {
                    is SettingsSearchTarget.Page -> {
                        if (target.page.isEnabledByPolicy()) {
                            openInlinePage(target.page)
                        }
                    }
                    SettingsSearchTarget.Collections -> onCollectionsClick()
                    SettingsSearchTarget.SwitchProfile -> onSwitchProfile?.invoke()
                    SettingsSearchTarget.CheckForUpdates -> onCheckForUpdatesClick?.invoke()
                }
            }

            val listState = rememberLazyListState()
            ScreenActivityEffect(listState) { screenActive ->
                if (!screenActive) listState.stopScroll()
            }
            val bottomOverlayPadding = LocalNuvioBottomNavigationOverlayPadding.current
            val rootSearchRevealConnection = rememberSettingsRootSearchRevealConnection(
                page = page,
                listState = listState,
                query = settingsSearchQuery,
                searchVisible = rootSearchVisible,
            ) {
                rootSearchVisible = true
                rootSearchRevealAnimating = true
                hapticScope.launch {
                    delay(SettingsSearchRevealHapticDelayMillis)
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
            LaunchedEffect(rootSearchRevealAnimating) {
                if (rootSearchRevealAnimating) {
                    delay(SettingsSearchRevealAnimationMillis)
                    rootSearchRevealAnimating = false
                }
            }
            LaunchedEffect(scrollToTopRequests) {
                scrollToTopRequests.collect {
                    listState.animateScrollToItem(0)
                }
            }
            LaunchedEffect(listState, navBarScrollState) {
                snapshotFlow {
                    (listState.firstVisibleItemIndex * 80f) + listState.firstVisibleItemScrollOffset.toFloat()
                }.collect { calculatedOffset ->
                    if (calculatedOffset > 0f || listState.isScrollInProgress || listState.layoutInfo.totalItemsCount > 0) {
                        navBarScrollState?.updateScrollOffset(AppScreenTab.Settings, calculatedOffset)
                    }
                }
            }
            val watchPartyRowClick = watchPartyRow(onWatchPartyClick)
            Box(modifier = Modifier.fillMaxSize().nuvioContentEntry()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(rootSearchRevealConnection),
                    contentPadding = PaddingValues(
                        start = 40.dp,
                        top = topOffset,
                        end = 40.dp,
                        bottom = 40.dp + bottomOverlayPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    if (showInternalHeader) {
                        item {
                            val previousPage = page.previousPage()
                            TabletPageHeader(
                                title = if (page == SettingsPage.Root) {
                                    if (settingsSearchQuery.isBlank()) {
                                        stringResource(activeCategory.labelRes)
                                    } else {
                                        stringResource(Res.string.compose_settings_page_root)
                                    }
                                } else {
                                    stringResource(page.titleRes)
                                },
                                showBack = previousPage != null,
                                onBack = onNavigateBack,
                            )
                        }
                    }
                    when (page) {
                        SettingsPage.Root -> {
                            settingsSearchRootContent(
                                query = settingsSearchQuery,
                                entries = {
                                    settingsSearchEntries(
                                        isTablet = true,
                                        pluginsEnabled = AppFeaturePolicy.pluginsEnabled,
                                        notificationsEnabled = AppFeaturePolicy.notificationsEnabled,
                                        externalPlayerSupported = AppFeaturePolicy.externalPlayerSupported,
                                        supportersContributorsPageEnabled = AppFeaturePolicy.supportersContributorsPageEnabled,
                                        accountDeletionEnabled = AppFeaturePolicy.accountDeletionEnabled,
                                        personalMediaAddonCopyEnabled = AppFeaturePolicy.personalMediaAddonCopyEnabled,
                                        liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                                        switchProfileAvailable = onSwitchProfile != null,
                                        checkForUpdatesAvailable = onCheckForUpdatesClick != null,
                                    )
                                },
                                isTablet = true,
                                showSearchField = rootSearchVisible,
                                animateSearchField = rootSearchRevealAnimating,
                                onQueryChange = { settingsSearchQuery = it },
                                onTargetClick = { openSearchTarget(it) },
                            )
                            if (settingsSearchQuery.isBlank()) {
                                settingsRootContent(
                                    isTablet = true,
                                    onPageClick = ::openInlinePage,
                                    onSwitchProfileClick = onSwitchProfile,
                                    onWatchPartyClick = watchPartyRowClick,
                                    showNotificationsEntry = AppFeaturePolicy.notificationsEnabled,
                                    category = activeCategory,
                                )
                            }
                        }
                        else -> legacyPageContent(page)
                    }
                }
                if (isDesktop) {
                    NuvioDesktopVerticalScrollbar(
                        state = listState,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(top = topOffset, bottom = 8.dp, end = 4.dp),
                    )
                }
            }
        }
    }
}
