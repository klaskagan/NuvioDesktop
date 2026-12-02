package com.nuvio.app.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.nuvio.app.AppScreenTab
import com.nuvio.app.features.settings.desktop.DesktopSettingsDestination
import com.nuvio.app.features.settings.desktop.desktopDestination
import com.nuvio.app.features.settings.desktop.desktopParentPage
import com.nuvio.app.features.settings.SettingsPage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopNavigationHistoryTest {
    @Test
    fun unavailableHistoryIsSkippedAndFallsBackToHome() {
        var connected = true
        val navigation = DesktopNavigationHistory(
            DesktopNavigationLocation(),
            tabAvailable = { it != AppScreenTab.History || connected },
        )
        val historyTab = DesktopNavigationLocation(tab = AppScreenTab.History)
        val searchTab = DesktopNavigationLocation(tab = AppScreenTab.Search)
        navigation.visit(historyTab)
        navigation.visit(searchTab)
        connected = false
        assertEquals(AppScreenTab.Home, navigation.back()?.tab)
        assertEquals(searchTab, navigation.forward())
        connected = true
        navigation.visit(historyTab)
        navigation.back()
        connected = false
        assertFalse(navigation.canGoForward)
        connected = true
        navigation.forward()
        connected = false
        assertEquals(AppScreenTab.Home, navigation.removeUnavailableTabs()?.tab)
        assertFalse(navigation.canGoForward)
    }

    private val history = DesktopNavigationHistory(DesktopNavigationLocation())
    private val navigator = NuvioNavigator(NavBackStack<NavKey>(TabsRoute), desktopHistory = history)
    private val movie = DetailRoute("movie", "one")
    private val actor = PersonDetailRoute(42, "Actor")

    /** A Quick pick hands Sources over to the player; closing it lands on Details, and Back leaves Details. */
    @Test fun closingThePlayerAfterSourcesReturnsToDetailsAndBackSkipsSources() {
        val stream = StreamRoute(7)
        navigator.navigate(movie)
        navigator.navigate(stream)
        navigator.navigate(PlayerRoute(8)) { popUpTo<StreamRoute> { inclusive = true } }
        assertTrue(navigator.popBackStack())
        assertEquals(movie, navigator.currentRoute)
        assertTrue(navigator.popBackStack())
        assertEquals(TabsRoute, navigator.currentRoute)
    }

    @Test fun tabsHaveChronologicalBackAndForward() {
        navigator.selectDesktopTab(AppScreenTab.Search)
        navigator.selectDesktopTab(AppScreenTab.Library)
        navigator.selectDesktopTab(AppScreenTab.Settings)
        for (tab in listOf(AppScreenTab.Library, AppScreenTab.Search, AppScreenTab.Home)) {
            assertTrue(navigator.popBackStack())
            assertEquals(tab, history.current.tab)
        }
        assertFalse(navigator.popBackStack())
        for (tab in listOf(AppScreenTab.Search, AppScreenTab.Library, AppScreenTab.Settings)) {
            assertTrue(navigator.goForward())
            assertEquals(tab, history.current.tab)
        }
    }

    @Test fun freshNavigationClearsForwardButReselectDoesNot() {
        navigator.selectDesktopTab(AppScreenTab.Search)
        navigator.popBackStack()
        navigator.selectDesktopTab(AppScreenTab.Home)
        assertTrue(navigator.canGoForward)
        navigator.selectDesktopTab(AppScreenTab.Library)
        assertFalse(navigator.canGoForward)
    }

    @Test fun detailMenuEscapeRestoresEntireRoutePathAndTabContext() {
        navigator.selectDesktopTab(AppScreenTab.Search)
        navigator.navigate(movie)
        navigator.navigate(actor)
        navigator.selectDesktopTab(AppScreenTab.Settings, resetToRoot = true)
        assertEquals(listOf(TabsRoute), navigator.routes)
        navigator.popBackStack()
        assertEquals(listOf(TabsRoute, movie, actor), navigator.routes)
        assertEquals(AppScreenTab.Search, history.current.tab)
        navigator.goForward()
        assertEquals(listOf(TabsRoute), navigator.routes)
        assertEquals(SettingsPage.Root, history.current.settingsPage)
    }

    /** Manage TVs from Details: Settings → Paired TVs replaces Details under the top bar; Back returns to Details. */
    @Test fun manageTvsFromDetailsLeavesDetailsAndBackReturns() {
        navigator.navigate(movie)
        navigator.openDesktopSettings("PairedTvs", leavePage = true)
        assertEquals(listOf(TabsRoute), navigator.routes)
        assertEquals(AppScreenTab.Settings, history.current.tab)
        assertEquals(SettingsPage.PairedTvs, history.current.settingsPage)
        // Paired TVs is a rail page now (no Advanced parent): one Back lands on Details.
        navigator.popBackStack()
        assertEquals(listOf(TabsRoute, movie), navigator.routes)
    }

    /** The rail is flat: Back walks the pages visited, then leaves Settings. */
    @Test fun settingsBackWalksVisitedRailPages() {
        navigator.selectDesktopTab(AppScreenTab.Settings)
        navigator.openDesktopSettings("Appearance")
        navigator.openDesktopSettings("Playback")
        assertEquals(SettingsPage.PlaybackPlayer, history.current.settingsPage)
        navigator.popBackStack()
        assertEquals(SettingsPage.Appearance, history.current.settingsPage)
        navigator.goForward()
        assertEquals(SettingsPage.PlaybackPlayer, history.current.settingsPage)
        navigator.popBackStack()
        navigator.popBackStack()
        assertEquals(SettingsPage.Root, history.current.settingsPage)
        navigator.popBackStack()
        assertEquals(AppScreenTab.Home, history.current.tab)
        assertFalse(navigator.canPopBackStack())
    }

    /** Sub-pages (Media server, Licenses, Supporters) keep Back to their rail page. */
    @Test fun settingsSubPageBackReturnsToItsRailPage() {
        navigator.openDesktopSettings("MediaServer")
        assertEquals(SettingsPage.MediaServer, history.current.settingsPage)
        navigator.popBackStack()
        assertEquals(SettingsPage.MediaServers, history.current.settingsPage)
        navigator.goForward()
        assertEquals(SettingsPage.MediaServer, history.current.settingsPage)
        navigator.openDesktopSettings("LicensesAttributions")
        navigator.popBackStack()
        assertEquals(SettingsPage.About, history.current.settingsPage)
    }

    /** Design doc "Decisions and motion": every old SettingsPage name opens its new rail page. */
    @Test fun oldSettingsPageNamesOpenTheirRailPage() {
        val expected = mapOf(
            "Root" to SettingsPage.Root,
            "Account" to SettingsPage.Account,
            "Layout" to SettingsPage.Homescreen,
            "Homescreen" to SettingsPage.Homescreen,
            "ContinueWatching" to SettingsPage.Homescreen,
            "PosterCustomization" to SettingsPage.PosterCustomization,
            "HoverPreview" to SettingsPage.PosterCustomization,
            "MetaScreen" to SettingsPage.MetaScreen,
            "Appearance" to SettingsPage.Appearance,
            "Playback" to SettingsPage.PlaybackPlayer,
            "PlaybackPlayer" to SettingsPage.PlaybackPlayer,
            "PlaybackInterface" to SettingsPage.PlaybackPlayer,
            "PlaybackStreamSelection" to SettingsPage.PlaybackStreamSelection,
            "Streams" to SettingsPage.PlaybackStreamSelection,
            "PlaybackUpNext" to SettingsPage.PlaybackUpNext,
            "PlaybackSkipSegments" to SettingsPage.PlaybackUpNext,
            "PlaybackAudio" to SettingsPage.PlaybackAudio,
            "PlaybackSubtitles" to SettingsPage.PlaybackSubtitles,
            "PlaybackVideo" to SettingsPage.PlaybackVideo,
            "PlaybackBuffer" to SettingsPage.PlaybackVideo,
            "PlaybackP2p" to SettingsPage.PlaybackP2p,
            "ContentDiscovery" to SettingsPage.ContentDiscovery,
            "Go3" to SettingsPage.Integrations,
            "Addons" to SettingsPage.Addons,
            "Plugins" to SettingsPage.Plugins,
            "MediaServers" to SettingsPage.MediaServers,
            "MediaServer" to SettingsPage.MediaServer,
            "TraktAuthentication" to SettingsPage.TraktAuthentication,
            "MdbListRatings" to SettingsPage.MdbListRatings,
            "TmdbEnrichment" to SettingsPage.TmdbEnrichment,
            "Debrid" to SettingsPage.Debrid,
            "DebridFilters" to SettingsPage.DebridFilters,
            "Integrations" to SettingsPage.Integrations,
            "Notifications" to SettingsPage.Notifications,
            "PairedTvs" to SettingsPage.PairedTvs,
            "Advanced" to SettingsPage.Advanced,
            "About" to SettingsPage.About,
            "SupportersContributors" to SettingsPage.SupportersContributors,
            "LicensesAttributions" to SettingsPage.LicensesAttributions,
        )
        for ((old, page) in expected) {
            navigator.openDesktopSettings(old)
            assertEquals(page, history.current.settingsPage, "old name $old")
        }
        // The rail lights the parent of a sub-page.
        assertEquals(DesktopSettingsDestination.About, SettingsPage.LicensesAttributions.desktopParentPage?.desktopDestination)
    }

    /** Nothing is dropped: every old page is shown by its rail page, is a sub-page, or is a hub whose rows moved. */
    @Test fun everyOldSettingsPageKeepsAPlaceInTheRail() {
        val hubs = setOf(SettingsPage.Layout, SettingsPage.Playback, SettingsPage.PlaybackBuffer)
        for (page in SettingsPage.entries) {
            if (page in hubs || page == SettingsPage.Root || page.desktopParentPage != null) continue
            assertTrue(page in page.desktopDestination.hosts, "$page is not shown by ${page.desktopDestination}")
        }
        for (destination in DesktopSettingsDestination.entries) {
            assertEquals(destination, destination.page.desktopDestination)
        }
    }

    @Test fun switchingTabsRetainsSettingsPage() {
        navigator.openDesktopSettings("HoverPreview")
        navigator.selectDesktopTab(AppScreenTab.Library)
        navigator.selectDesktopTab(AppScreenTab.Settings)
        assertEquals(SettingsPage.PosterCustomization, history.current.settingsPage)
    }

    @Test fun playbackCannotBeRestoredByForward() {
        navigator.navigate(movie)
        navigator.navigate(PlayerRoute(1))
        navigator.popBackStack()
        assertEquals(movie, navigator.currentRoute)
        assertFalse(navigator.canGoForward)
        navigator.popBackStack()
        assertEquals(TabsRoute, navigator.currentRoute)
        navigator.goForward()
        assertEquals(movie, navigator.currentRoute)
        assertFalse(navigator.canGoForward)
    }

    @Test fun disposedLaunchRoutesAreSkipped() {
        val stream = StreamRoute(1)
        navigator.navigate(movie)
        navigator.navigate(stream)
        navigator.selectDesktopTab(AppScreenTab.Settings, resetToRoot = true)
        history.invalidateRoute(stream)
        navigator.popBackStack()
        assertEquals(movie, navigator.currentRoute)
    }

    @Test fun profileChangeClearsBothDirectionsAndRoutes() {
        navigator.changeDesktopProfile("first")
        navigator.navigate(movie)
        navigator.navigate(actor)
        navigator.popBackStack()
        navigator.changeDesktopProfile("second")
        assertEquals(DesktopNavigationLocation(), history.current)
        assertEquals(listOf(TabsRoute), navigator.routes)
        assertFalse(navigator.canGoForward)
        assertFalse(navigator.canPopBackStack())
        assertEquals(1, history.generation)
    }

    @Test
    fun homeTabSwitchesAreBackStepsOnlyWhileHomeShows() {
        val history = DesktopNavigationHistory(DesktopNavigationLocation())
        history.selectHomeTab(com.nuvio.app.features.home.HomeTab.Movies)
        history.selectHomeTab(com.nuvio.app.features.home.HomeTab.Shows)
        assertEquals(com.nuvio.app.features.home.HomeTab.Movies, history.back()?.homeTab)
        assertEquals(com.nuvio.app.features.home.HomeTab.ForYou, history.back()?.homeTab)
        assertEquals(com.nuvio.app.features.home.HomeTab.Movies, history.forward()?.homeTab)
        // Picked on a pushed page, the tab rides along: Back still returns to Home on Movies.
        history.visitRoutes(listOf(TabsRoute, DetailRoute("movie", "a")))
        history.selectHomeTab(com.nuvio.app.features.home.HomeTab.Shows)
        val back = history.back()
        assertEquals(listOf<AppRoute>(TabsRoute), back?.routes)
        assertEquals(com.nuvio.app.features.home.HomeTab.Movies, back?.homeTab)
    }

    @Test
    fun navigatorBackRestoresTheHomeTabOnScreen() {
        val history = DesktopNavigationHistory(DesktopNavigationLocation())
        val navigator = NuvioNavigator(NavBackStack<NavKey>(TabsRoute), desktopHistory = history)
        com.nuvio.app.features.home.HomeTabSelection.tab = com.nuvio.app.features.home.HomeTab.ForYou
        navigator.selectHomeTab(com.nuvio.app.features.home.HomeTab.Movies)
        assertEquals(com.nuvio.app.features.home.HomeTab.Movies, com.nuvio.app.features.home.HomeTabSelection.tab)
        assertTrue(navigator.popBackStack())
        assertEquals(com.nuvio.app.features.home.HomeTab.ForYou, com.nuvio.app.features.home.HomeTabSelection.tab)
    }

    @Test
    fun returnableRoutesCoverBothDirectionsButNeverThePlayer() {
        val history = DesktopNavigationHistory(DesktopNavigationLocation())
        val details = DetailRoute("movie", "a")
        history.visitRoutes(listOf(TabsRoute, details))
        history.visit(DesktopNavigationLocation(tab = AppScreenTab.Search))
        assertTrue(details in history.returnableRoutes())
        history.back()
        history.back()
        assertTrue(details in history.returnableRoutes(), "Forward can still return to Details")
        history.visit(DesktopNavigationLocation(tab = AppScreenTab.Library))
        assertFalse(details in history.returnableRoutes(), "A new visit drops the forward history")
    }
}
