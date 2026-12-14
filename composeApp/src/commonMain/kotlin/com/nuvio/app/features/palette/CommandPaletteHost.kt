package com.nuvio.app.features.palette

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.AppScreenTab
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.search.SearchRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.collection.StreamingCollection
import com.nuvio.app.features.home.HomeTab
import com.nuvio.app.features.home.HomeContinueWatchingSnapshot
import com.nuvio.app.features.home.components.continueWatchingCardArtworkUrl
import com.nuvio.app.features.home.components.cwMetaLine
import com.nuvio.app.features.home.components.cwRightLabel
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.search.SearchHistoryRepository
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.continueWatchingItemKey
import com.nuvio.app.core.ui.isFullscreenActionActive
import com.nuvio.app.core.ui.isFullscreenActionSupported
import com.nuvio.app.features.party.PartyRepository
import com.nuvio.app.features.settings.SettingsSearchTarget
import com.nuvio.app.features.settings.desktop.desktopDestination
import com.nuvio.app.features.settings.desktop.desktopSettingsSearch
import com.nuvio.app.features.settings.desktop.rememberOverviewControls
import com.nuvio.app.features.settings.needsLine
import com.nuvio.app.features.settings.desktopSettingsDestinations
import com.nuvio.app.features.settings.icon
import com.nuvio.app.features.settings.settingsSearchEntries
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The palette as MainAppContent hosts it on desktop: Go to from the top bar, Home tabs and
 * collection folders, Settings from the rail and the setting registry.
 */
@Composable
internal fun CommandPaletteHost(
    state: CommandPaletteState,
    surface: Color,
    historyAvailable: Boolean,
    favoritesAvailable: Boolean,
    onRun: (PaletteTarget) -> Unit,
    onSearchEverything: (query: String, scope: PaletteScope) -> Unit,
    modifier: Modifier = Modifier,
    /** The profile Home's Continue watching must belong to (Home's own profile index). */
    profileId: Int,
    checkForUpdatesAvailable: Boolean = AppFeaturePolicy.inAppUpdaterEnabled,
) {
    if (!state.visibility.currentState && !state.visibility.targetState) return
    val goTo = rememberGoToItems(historyAvailable, favoritesAvailable)
    // Continue watching: the list Home shows, never a second one.
    val shelf by HomeContinueWatchingSnapshot.shelf.collectAsStateWithLifecycle()
    val continueWatchingItems = shelf?.takeIf { it.profileId == profileId }?.items.orEmpty()
    val continueWatching = continueWatchingItems.take(PaletteContinueWatchingLimit).map { item ->
        val meta = cwMetaLine(item)
        val left = cwRightLabel(item)
        PaletteItem(
            key = "cw:${continueWatchingItemKey(item)}",
            label = item.title,
            group = PaletteGroup.ContinueWatching,
            target = PaletteTarget.Resume(item),
            subtitle = listOf(meta, left).filter { it.isNotBlank() }.joinToString(" · "),
            still = item.continueWatchingCardArtworkUrl(useEpisodeThumbnails = true, preferBackdropForNextUp = false).orEmpty(),
            progress = item.progressFraction,
            resume = item,
        )
    }
    // Surprise me picks from the list the Library's Save adds to, less what is watched or started.
    val libraryState by remember { LibraryRepository.uiState }.collectAsStateWithLifecycle()
    val watchedState by WatchedRepository.uiState.collectAsStateWithLifecycle()
    val fullyWatchedSeries by WatchedRepository.fullyWatchedSeriesKeys.collectAsStateWithLifecycle()
    val saveList = remember(libraryState) { LibraryRepository.saveList() }
    val surprise = remember(saveList, continueWatchingItems, watchedState.watchedKeys, fullyWatchedSeries) {
        surprisePool(saveList.items, continueWatchingItems, watchedState.watchedKeys, fullyWatchedSeries, CurrentDateProvider.todayIsoDate())
    }
    val actions = rememberActionItems(continueWatchingItems.firstOrNull(), checkForUpdatesAvailable, surprise, saveList.title)
    val inContinueWatching = stringResource(Res.string.palette_in_continue_watching)
    val resumeText = stringResource(Res.string.action_resume)
    // "Resume S3 E2" for an episode, "Resume" for a film (design "Typing · titles").
    val resumeLabels = continueWatchingItems.distinctBy { it.parentMetaId }.associate { item ->
        val season = item.seasonNumber
        val episode = item.episodeNumber
        item.parentMetaId to if (season == null || episode == null) resumeText
        else stringResource(Res.string.palette_resume_episode, stringResource(Res.string.streams_episode_badge, season, episode))
    }
    val annotateTitles: (List<PaletteItem>) -> List<PaletteItem> = { titles ->
        titles.withContinueWatching(continueWatchingItems, inContinueWatching) { resumeLabels[it.parentMetaId] ?: resumeText }
    }
    // Recent picks, per profile: shown as the row looked, places and pages resolved live.
    val savedPicks by remember { PaletteRecentsRepository.picks() }.collectAsStateWithLifecycle()
    val recentSearches by remember { SearchHistoryRepository.ensureLoaded(); SearchHistoryRepository.uiState }.collectAsStateWithLifecycle()
    val partyAvailable by PartyRepository.available.collectAsStateWithLifecycle()
    val destinations = remember(partyAvailable) {
        desktopSettingsDestinations(profilesAvailable = true, watchPartyAvailable = partyAvailable)
    }
    val railTitles = destinations.associateWith { stringResource(it.titleRes) }
    val groupTitles = destinations.mapNotNull { it.group }.distinct().associateWith { stringResource(it.labelRes) }
    val settingsPageLabel = stringResource(Res.string.palette_settings_page)
    val railItems = remember(destinations, railTitles, groupTitles) {
        destinations.map { destination ->
            val group = destination.group?.let(groupTitles::get)
            PaletteItem(
                key = "rail:${destination.name}",
                label = railTitles.getValue(destination),
                group = PaletteGroup.Settings,
                target = PaletteTarget.SettingsRailPage(destination.page),
                subtitle = listOfNotNull(settingsPageLabel, group).joinToString(" · "),
                icon = destination.page.icon,
                keywords = group.orEmpty().lowercase(),
            )
        }
    }
    val recents = remember(savedPicks, goTo, railItems) {
        val live = (goTo + railItems).associateBy { it.key }
        savedPicks.mapNotNull { pick ->
            val target = pick.target() ?: return@mapNotNull null
            val known = live[pick.key]
            // A folder or page that no longer exists drops out.
            if (known == null && (target is PaletteTarget.Folder || target is PaletteTarget.Tab || target is PaletteTarget.HomeSection)) return@mapNotNull null
            (known ?: PaletteItem(
                key = pick.key,
                label = pick.label,
                group = PaletteGroup.Recent,
                target = target,
                subtitle = pick.subtitle,
                icon = (target as? PaletteTarget.Setting)?.let { (it.target as? SettingsSearchTarget.Page)?.page?.icon },
                poster = pick.poster,
            )).copy(key = "recent:${pick.key}", group = PaletteGroup.Recent)
        }
    }
    CommandPalette(
        state = state,
        surface = surface,
        goTo = goTo,
        continueWatching = continueWatching,
        actions = actions,
        recents = recents,
        recentSearches = recentSearches,
        annotateTitles = annotateTitles,
        onPicked = PaletteRecentsRepository::record,
        settingsItems = { query ->
            if (query.isBlank()) emptyList() else {
                // The one registry, filtered exactly like Settings search.
                val entries = settingsSearchEntries(
                    isTablet = true,
                    pluginsEnabled = AppFeaturePolicy.pluginsEnabled,
                    notificationsEnabled = AppFeaturePolicy.notificationsEnabled,
                    externalPlayerSupported = AppFeaturePolicy.externalPlayerSupported,
                    supportersContributorsPageEnabled = AppFeaturePolicy.supportersContributorsPageEnabled,
                    accountDeletionEnabled = AppFeaturePolicy.accountDeletionEnabled,
                    personalMediaAddonCopyEnabled = AppFeaturePolicy.personalMediaAddonCopyEnabled,
                    liquidGlassNativeTabBarSupported = false,
                    switchProfileAvailable = true,
                    checkForUpdatesAvailable = AppFeaturePolicy.inAppUpdaterEnabled,
                )
                val needsPattern = stringResource(Res.string.settings_search_needs, "\u0000")
                val needsChoicePattern = stringResource(Res.string.settings_search_needs_choice, "\u0000", "\u0001")
                val found = remember(query, entries, destinations, railTitles, needsPattern, needsChoicePattern) {
                    val pages = railItems.filter { paletteMatchScore(it.label, query, it.keywords) != null }
                    val rows = desktopSettingsSearch(query, entries, destinations, railTitles).groups.flatMap { group ->
                        val page = railTitles.getValue(group.destination)
                        val crumb = listOfNotNull(group.destination.group?.let(groupTitles::get), page).joinToString(" › ")
                        group.entries
                            // A page's own registry entry is the rail page row above.
                            .filterNot { it.target is SettingsSearchTarget.Page && it.title.equals(page, ignoreCase = true) }
                            .map { entry ->
                                PaletteItem(
                                    key = "setting:${entry.key}",
                                    label = entry.title,
                                    group = PaletteGroup.Settings,
                                    // Lands on the row, or on the switch that shows it while that is off.
                                    target = PaletteTarget.Setting(entry.target, entry.needs ?: entry.title, entry.section),
                                    // A row a switch hides says which switch shows it.
                                    subtitle = listOfNotNull(crumb, entry.needsLine(needsPattern, needsChoicePattern)).joinToString(" · "),
                                    icon = entry.icon,
                                    keywords = entry.searchableText,
                                )
                            }
                    }
                    pages + rows
                }
                // Each setting row shows its value from Overview's own controls, and ⌘↵ changes it.
                val controls = rememberOverviewControls(onOpenTracking = {})
                val hiddenKeys = remember(entries) { entries.filter { it.needs != null }.mapTo(HashSet()) { it.key } }
                found.withSettingValues(controls, hiddenKeys, stringResource(Res.string.compose_action_on), stringResource(Res.string.compose_action_off))
            }
        },
        onRun = onRun,
        onSearchEverything = onSearchEverything,
        modifier = modifier,
        titleSearch = { query, scope -> paletteTitleSearch(query, scope) },
    )
}

/**
 * Full Search's own search (SearchRepository.searchTitles), restarted when the addons change so a
 * palette opened while manifests load still gets its titles. Movies and Shows ask only that type.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
private fun paletteTitleSearch(query: String, scope: PaletteScope): Flow<PaletteTitles> {
    AddonRepository.initialize()
    return AddonRepository.uiState
        .map { it.addons }
        .distinctUntilChanged()
        .flatMapLatest { addons -> SearchRepository.searchTitles(query, addons, scope.titleType) }
        // The people the same search found (Search's People), never a second people request.
        .map { state -> PaletteTitles(state.results, finished = !state.isLoading, people = state.people) }
}

/**
 * Actions (design "Actions"): Resume the latest Continue watching item, Surprise me, Switch profile,
 * Check for updates and full screen. Each runs at once through the app's own handler. The
 * full-screen row shows the window's own shortcut. Surprise me shows only while [surprise] has a
 * title to land on, and names the list it picks from ([surpriseList], null for Nuvio's own library).
 */
@Composable
private fun rememberActionItems(
    latest: ContinueWatchingItem?,
    checkForUpdatesAvailable: Boolean,
    surprise: List<com.nuvio.app.features.home.MetaPreview> = emptyList(),
    surpriseList: String? = null,
): List<PaletteItem> {
    val resumeLatest = latest?.let { stringResource(Res.string.palette_action_resume, it.title) }
    val resumeSub = latest?.let { item -> listOf(cwMetaLine(item), cwRightLabel(item)).filter { it.isNotBlank() }.joinToString(" · ") }
    val surpriseMe = stringResource(Res.string.palette_action_surprise_me)
    val surpriseAbout = stringResource(Res.string.palette_action_surprise_me_sub)
    val switchProfile = stringResource(Res.string.palette_action_switch_profile)
    val switchProfileSub = stringResource(Res.string.palette_action_switch_profile_sub)
    val checkUpdates = stringResource(Res.string.palette_action_check_updates)
    val fullscreen = isFullscreenActionSupported
    val fullscreenOn = if (fullscreen) isFullscreenActionActive() else false
    val fullscreenLabel = stringResource(if (fullscreenOn) Res.string.palette_action_exit_full_screen else Res.string.palette_action_enter_full_screen)
    return remember(latest, resumeLatest, resumeSub, switchProfile, checkUpdates, fullscreenLabel, checkForUpdatesAvailable, surprise, surpriseMe, surpriseAbout, surpriseList) {
        buildList {
            if (latest != null && resumeLatest != null) add(
                PaletteItem("action:resume", resumeLatest, PaletteGroup.Actions, PaletteTarget.Resume(latest), resumeSub, Icons.Rounded.PlayArrow),
            )
            surpriseActionItem(surprise, surpriseMe, surpriseAbout, surpriseList)?.let(::add)
            add(PaletteItem("action:switch-profile", switchProfile, PaletteGroup.Actions, PaletteTarget.Action(PaletteAction.SwitchProfile), switchProfileSub, Icons.Rounded.Groups, keywords = "profile user account"))
            if (checkForUpdatesAvailable) add(
                PaletteItem("action:updates", checkUpdates, PaletteGroup.Actions, PaletteTarget.Action(PaletteAction.CheckForUpdates), icon = Icons.Rounded.CloudDownload, keywords = "update version"),
            )
            if (fullscreen) add(
                PaletteItem(
                    "action:fullscreen", fullscreenLabel, PaletteGroup.Actions, PaletteTarget.Action(PaletteAction.ToggleFullscreen),
                    icon = Icons.Rounded.Fullscreen, keywords = "fullscreen full screen window", shortcut = paletteFullscreenShortcut,
                ),
            )
        }
    }
}

@Composable
private fun rememberGoToItems(historyAvailable: Boolean, favoritesAvailable: Boolean): List<PaletteItem> {
    val home = stringResource(Res.string.compose_nav_home)
    val homeTabs = HomeTab.entries.associateWith { stringResource(it.labelRes) }
    val search = stringResource(Res.string.compose_nav_search)
    val library = stringResource(Res.string.compose_nav_library)
    val calendar = stringResource(Res.string.calendar_screen_title)
    val history = stringResource(Res.string.history_title)
    val favorites = stringResource(Res.string.favorites_title)
    val downloads = stringResource(Res.string.compose_settings_root_downloads_title)
    val reels = stringResource(Res.string.reels_title)
    val settings = stringResource(Res.string.compose_nav_settings)
    val collections by CollectionRepository.collections.collectAsStateWithLifecycle()
    return remember(historyAvailable, favoritesAvailable, collections, homeTabs, reels) {
        buildList {
            fun place(key: String, label: String, target: PaletteTarget, icon: androidx.compose.ui.graphics.vector.ImageVector, subtitle: String? = null) =
                add(PaletteItem("goto:$key", label, PaletteGroup.GoTo, target, subtitle, icon, keywords = subtitle.orEmpty().lowercase()))
            place("home", home, PaletteTarget.Tab(AppScreenTab.Home), Icons.Rounded.Home)
            HomeTab.entries.forEach { tab -> place("home-${tab.name}", homeTabs.getValue(tab), PaletteTarget.HomeSection(tab), Icons.Rounded.Home, home) }
            place("search", search, PaletteTarget.Tab(AppScreenTab.Search), Icons.Rounded.Search)
            place("library", library, PaletteTarget.Tab(AppScreenTab.Library), Icons.Rounded.VideoLibrary)
            place("calendar", calendar, PaletteTarget.Tab(AppScreenTab.Calendar), Icons.Rounded.CalendarMonth)
            if (historyAvailable) place("history", history, PaletteTarget.Tab(AppScreenTab.History), Icons.Rounded.History)
            if (favoritesAvailable) place("favorites", favorites, PaletteTarget.Tab(AppScreenTab.Favorites), Icons.Rounded.FavoriteBorder)
            if (AppFeaturePolicy.downloadsEnabled) place("downloads", downloads, PaletteTarget.Downloads, Icons.Rounded.Download)
            place("reels", reels, PaletteTarget.TrailerReels, Icons.Rounded.SmartDisplay)
            place("settings", settings, PaletteTarget.Tab(AppScreenTab.Settings), Icons.Rounded.Settings)
            // Collection folders and streaming service pages, under their collection's name.
            collections.forEach { collection ->
                collection.folders.forEach { folder ->
                    if (folder.title.isBlank()) return@forEach
                    val service = StreamingCollection.provider(collection.id, folder.id) != null
                    place(
                        key = "folder-${collection.id}-${folder.id}",
                        label = folder.title,
                        target = PaletteTarget.Folder(collection.id, folder.id, folder.title),
                        icon = if (service) Icons.Rounded.LiveTv else Icons.Rounded.Folder,
                        subtitle = collection.title,
                    )
                }
            }
        }
    }
}
