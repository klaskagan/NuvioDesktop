package com.nuvio.app.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.app.AppScreenTab
import com.nuvio.app.features.home.HomeTab
import com.nuvio.app.features.settings.SettingsCategory
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.settings.desktop.desktopParentPage

internal data class DesktopNavigationLocation(
    val tab: AppScreenTab = AppScreenTab.Home,
    val settingsPage: SettingsPage = SettingsPage.Root,
    val settingsCategory: SettingsCategory = SettingsCategory.Look,
    val routes: List<AppRoute> = listOf(TabsRoute),
    val homeTab: HomeTab = HomeTab.ForYou,
) {
    val isSettingsRootRoute: Boolean get() = tab == AppScreenTab.Settings && routes.lastOrNull() == TabsRoute
}

/**
 * How many places Back can return to. Older ones are dropped, and their pages' saved state with them:
 * a history kept for the whole session made every navigation slower (NUVIO-BUG-171). 50 is about what
 * browsers keep; the user may pick another number.
 */
internal const val DESKTOP_HISTORY_MAX_PAST = 50

/** One desktop history for routes, tabs and inline Settings. Screen models stay in their owners. */
internal class DesktopNavigationHistory(
    initial: DesktopNavigationLocation,
    private val tabAvailable: (AppScreenTab) -> Boolean = { true },
    private val routeAvailable: (AppRoute) -> Boolean = { true },
) {
    var current by mutableStateOf(initial)
        private set
    private val past = mutableStateListOf<DesktopNavigationLocation>()
    private val future = mutableStateListOf<DesktopNavigationLocation>()
    private val disposed = mutableStateListOf<AppRoute>()
    var generation by mutableIntStateOf(0)
        private set
    /** Set by a fresh push (not Back/Forward) until that page's saved state is cleared. */
    var freshlyOpened: AppRoute? = null
    private var profileInitialized = false

    private var profileIdentity: Any? = null

    private fun restorable(location: DesktopNavigationLocation): Boolean =
        tabAvailable(location.tab) && location.routes.isNotEmpty() && location.routes.none {
            it is PlayerRoute || it in disposed || !routeAvailable(it)
        }

    // Settings pages are one rail, so Back walks the pages visited there like any other place.
    private fun previousIndex(): Int = past.indexOfLast { it != current && restorable(it) }

    private fun parentLocation(): DesktopNavigationLocation? {
        if (!current.isSettingsRootRoute) return null
        // Desktop Settings is one rail of pages: only sub-pages (Media server, Licenses) have a parent.
        val parent = current.settingsPage.desktopParentPage ?: return null
        return current.copy(
            settingsPage = parent,
            settingsCategory = if (parent == SettingsPage.Root) current.settingsCategory else parent.category,
        )
    }

    val canGoBack: Boolean get() = parentLocation() != null || previousIndex() >= 0 ||
        current.routes.size > 1 && restorable(current.copy(routes = current.routes.dropLast(1)))
    val canGoForward: Boolean get() = future.any { it != current && restorable(it) }

    fun removeUnavailableTabs(): DesktopNavigationLocation? {
        past.removeAll { !tabAvailable(it.tab) }
        future.removeAll { !tabAvailable(it.tab) }
        if (tabAvailable(current.tab)) return null
        current = DesktopNavigationLocation()
        return current
    }

    fun clearForward() = future.clear()

    fun visit(location: DesktopNavigationLocation) {
        if (location == current) return
        if (restorable(current)) addPast(current)
        current = location.copy(routes = location.routes.toList())
        future.clear()
    }

    fun visitRoutes(routes: List<AppRoute>) = visit(current.copy(routes = routes))

    /**
     * A Home tab switch is a Back step while Home is showing. Picked from another screen it only
     * travels with the current place, so the Home that opens next shows it.
     */
    fun selectHomeTab(tab: HomeTab) {
        if (tab == current.homeTab) return
        if (current.tab == AppScreenTab.Home && current.routes == listOf(TabsRoute)) visit(current.copy(homeTab = tab))
        else current = current.copy(homeTab = tab)
    }

    /** Routes Back or Forward can still return to; their pages keep their saved state. */
    fun returnableRoutes(): Set<AppRoute> {
        val dropped = disposed.toHashSet()
        return heldRoutes().filterTo(mutableSetOf()) { it !is PlayerRoute && it !in dropped }
    }

    /** [returnableRoutes] as navigation content keys, worked out once per saved-state cleanup. */
    fun returnableContentKeys(): Set<Any> = returnableRoutes().mapTo(HashSet()) { it.navContentKey() }

    private fun heldRoutes(): Set<AppRoute> = buildSet {
        addAll(current.routes)
        past.forEach { addAll(it.routes) }
        future.forEach { addAll(it.routes) }
    }

    private fun addPast(location: DesktopNavigationLocation) {
        past.add(location)
        if (past.size <= DESKTOP_HISTORY_MAX_PAST) return
        past.subList(0, past.size - DESKTOP_HISTORY_MAX_PAST).clear()
        forgetUnheldDisposed()
    }

    /** A disposed route matters only while some history entry holds it; launch ids never come back. */
    private fun forgetUnheldDisposed() {
        if (disposed.isEmpty()) return
        val held = heldRoutes()
        disposed.retainAll { it in held }
    }

    fun back(): DesktopNavigationLocation? {
        val departed = current
        val parent = parentLocation()
        val target = if (parent != null) {
            // Settings' parent chain wins over sibling visits and search jumps.
            val ancestors = generateSequence(parent.settingsPage) { it.desktopParentPage }.toSet()
            while (past.lastOrNull()?.let { it.isSettingsRootRoute && it.settingsPage !in ancestors } == true) {
                past.removeAt(past.lastIndex)
            }
            if (past.lastOrNull()?.let { it.isSettingsRootRoute && it.settingsPage == parent.settingsPage } == true) {
                past.removeAt(past.lastIndex)
            }
            parent
        } else {
            val index = previousIndex()
            if (index >= 0) {
                val previous = past[index]
                past.subList(index, past.size).clear()
                previous
            } else if (current.routes.size > 1) {
                current.copy(routes = current.routes.dropLast(1)).takeIf(::restorable)
            } else null
        } ?: return null
        if (restorable(departed)) future.add(departed)
        current = target
        return target
    }

    fun forward(): DesktopNavigationLocation? {
        while (future.isNotEmpty()) {
            val next = future.removeAt(future.lastIndex)
            if (next == current || !restorable(next)) continue
            if (restorable(current)) addPast(current)
            current = next
            return next
        }
        return null
    }

    /**
     * The player closed onto [routes]. Drops history entries that are this location again, or this
     * location plus the Sources route the player replaced (`popUpTo<StreamRoute>`): Back from Details
     * must not reopen Sources.
     */
    fun finishPlayback(routes: List<AppRoute>) {
        current = current.copy(routes = routes.toList())
        while (past.lastOrNull()?.let { it == current || it.isReplacedStreamOf(current) } == true) past.removeAt(past.lastIndex)
    }

    private fun DesktopNavigationLocation.isReplacedStreamOf(location: DesktopNavigationLocation): Boolean =
        routes.lastOrNull() is StreamRoute && copy(routes = routes.dropLast(1)) == location

    fun invalidateRoute(route: AppRoute) {
        if ((route is PlayerRoute || route is StreamRoute || route is CatalogRoute) && route !in disposed) disposed.add(route)
        forgetUnheldDisposed()
    }

    /** Returns a fresh root only when the owning account/profile actually changes. */
    fun changeProfile(identity: Any?): DesktopNavigationLocation? {
        if (!profileInitialized) {
            profileInitialized = true
            profileIdentity = identity
            return null
        }
        if (identity == profileIdentity) return null
        profileIdentity = identity
        past.clear()
        future.clear()
        disposed.clear()
        current = DesktopNavigationLocation()
        generation++
        return current
    }
}
