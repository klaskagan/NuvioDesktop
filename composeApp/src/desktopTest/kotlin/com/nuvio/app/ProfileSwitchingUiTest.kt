package com.nuvio.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.favorites.LocalFavoritesAvailable
import com.nuvio.app.features.history.LocalHistorySource
import com.nuvio.app.features.profiles.AvatarRepository
import com.nuvio.app.features.profiles.CachedProfilePinPayload
import com.nuvio.app.features.profiles.NuvioProfile
import com.nuvio.app.features.profiles.ProfilePinCacheStorage
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.profiles.ProfileState
import com.nuvio.app.features.profiles.hashProfilePin
import com.nuvio.app.features.settings.DesktopNavigationLayout
import com.nuvio.app.features.settings.NavBarStyle
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.features.tracking.TrackingHistoryAccount
import com.nuvio.app.features.tracking.TrackingHistoryPage
import com.nuvio.app.features.tracking.TrackingHistoryProvider
import com.nuvio.app.features.tracking.TrackingHistorySource
import com.nuvio.app.features.tracking.TrackingProviderId
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import org.junit.Assume.assumeTrue
import org.junit.Test

/** What choosing a profile and entering its PIN must do in both desktop layouts. */
@OptIn(ExperimentalTestApi::class)
abstract class ProfileSwitchingContract(private val layout: DesktopNavigationLayout) {
    protected val selected = mutableListOf<Int>()
    protected var addRequests = 0

    protected abstract fun SkikoComposeUiTest.openProfiles()

    @Test fun profileWithoutPinSwitchesAtOnce() = screen {
        openProfiles()
        click("Kids")
        assertEquals(listOf(3), selected)
    }

    @Test fun correctPinByClicking() = screen {
        openPin()
        "1234".forEach { click(it.toString()) }
        settle { selected.isNotEmpty() }
        assertEquals(listOf(2), selected)
    }

    @Test fun backspaceRemovesTheLastDigit() = screen {
        openPin()
        listOf("1", "2", "9").forEach { click(it) }
        type(listOf(Key.Backspace to null))
        listOf("3", "4").forEach { click(it) }
        settle { selected.isNotEmpty() }
        assertEquals(listOf(2), selected)
    }

    @Test fun wrongPinSaysSoAndTheNextTryWorks() = screen {
        openPin()
        "1111".forEach { click(it.toString()) }
        settle { shows("Incorrect PIN") }
        assertTrue(shows("Incorrect PIN"))
        assertEquals(emptyList(), selected)
        "1234".forEach { click(it.toString()) }
        settle { selected.isNotEmpty() }
        assertEquals(listOf(2), selected)
    }

    @Test fun correctPinByTyping() = screen {
        openPin()
        type(listOf(Key.One to '1', Key.Two to '2', Key.Three to '3', Key.Four to '4'))
        settle { selected.isNotEmpty() }
        assertEquals(listOf(2), selected)
    }

    @Test fun cancelAndBackspaceKeysWork() = screen {
        openPin()
        listOf("1", "2", "9").forEach { click(it) }
        onNodeWithContentDescription("Backspace").performClick()
        mainClock.advanceTimeBy(300)
        listOf("3", "4").forEach { click(it) }
        settle { selected.isNotEmpty() }
        assertEquals(listOf(2), selected)
        openPin()
        click("Cancel")
        mainClock.advanceTimeBy(300)
        assertTrue(!shows("0") && shows("Kids"), "Cancel must bring the list back")
    }

    /** The window sends Esc to the innermost claim, else it navigates Back under the open menu. */
    @Test fun escClosesThePinThenTheList() = screen {
        openPin()
        esc()
        assertTrue(!shows("0"), "The PIN pad must close on Esc")
        assertTrue(shows("Kids"), "The list must stay open")
        esc()
        assertTrue(!shows("Kids"), "The list must close on Esc")
        assertEquals(emptyList(), selected)
        assertEquals(null, runOnIdle { AppKeyboardShortcuts.overlayEscape }, "A closed menu must give Esc back")
    }

    /** A PIN never checked on this computer can't be verified offline; "Incorrect PIN" would be untrue. */
    @Test fun pinThatCantBeCheckedOfflineSaysWhy() = screen {
        ProfilePinCacheStorage.removePayload(2)
        openPin()
        "1234".forEach { click(it.toString()) }
        settle { shows("Incorrect PIN") || shows(OFFLINE) }
        assertTrue(shows(OFFLINE), "It says Incorrect PIN: ${shows("Incorrect PIN")}")
        assertEquals(emptyList(), selected)
        mainClock.advanceTimeBy(600)
        val before = bounds("0")
        click("1")
        mainClock.advanceTimeBy(600)
        assertEquals(before, bounds("0"), "The keys must not move back while the PIN is typed again")
    }

    private fun SkikoComposeUiTest.esc() {
        assertEquals(true, runOnIdle { AppKeyboardShortcuts.overlayEscape?.invoke() }, "The open menu must claim Esc")
        mainClock.advanceTimeBy(600)
    }

    @Test fun addProfileAsksForTheForm() = screen {
        openProfiles()
        click("Add Profile")
        assertEquals(1, addRequests)
    }

    @Test fun keysStayPutWhenThePinIsWrong() = screen {
        openPin()
        mainClock.advanceTimeBy(600)
        val before = bounds("0")
        "1111".forEach { click(it.toString()) }
        settle { shows("Incorrect PIN") }
        mainClock.advanceTimeBy(600)
        assertEquals(before, bounds("0"))
    }

    @Test fun sixProfilesLeaveNoRoomForAnother() = screen(profiles = SIX) {
        openProfiles()
        assertTrue(shows("Profile 6") && !shows("Add Profile"))
    }

    protected fun SkikoComposeUiTest.bounds(text: String): Rect = onNodeWithText(text).fetchSemanticsNode().let {
        Rect(it.positionInWindow, androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat()))
    }

    private fun SkikoComposeUiTest.show() {
        ThemeSettingsRepository.ensureLoaded()
        ThemeSettingsRepository.setDesktopNavigationLayout(layout)
        ThemeSettingsRepository.setNavBarStyle(if (layout == DesktopNavigationLayout.TopBar) NavBarStyle.COMPACT else NavBarStyle.ADAPTIVE)
        setContent {
            NuvioTheme {
                // History and Favorites too: the sidebar at its longest.
                CompositionLocalProvider(LocalHistorySource provides HISTORY, LocalFavoritesAvailable provides true) {
                    DetailNavigationFrame(
                        route = "movie",
                        selectedTab = AppScreenTab.Home,
                        onTabSelected = {},
                        onProfileSelected = { selected += it.profileIndex },
                        onAddProfileRequested = { addRequests++ },
                    ) { Box(Modifier.fillMaxSize()) }
                }
            }
        }
    }

    protected fun screen(
        width: Int = 1280,
        height: Int = 720,
        profiles: List<NuvioProfile> = ALL,
        block: SkikoComposeUiTest.() -> Unit,
    ) = runDesktopComposeUiTest(width, height) {
        assumeTrue("Needs isolated storage: scripts/desktop-ui-tests.init.gradle", System.getProperty("nuvio.test.isolatedHome") == "true")
        seedProfiles(profiles)
        mainClock.autoAdvance = false
        show()
        mainClock.advanceTimeBy(1_000)
        block()
    }

    protected fun SkikoComposeUiTest.openPin() {
        openProfiles()
        click("Living room")
        assertTrue(shows("0"), "The PIN pad must open")
    }

    protected fun SkikoComposeUiTest.click(text: String) {
        onNodeWithText(text).performClick()
        mainClock.advanceTimeBy(300)
    }

    /** Sends keys to the window that shows the PIN pad, with the character a real keyboard sends. */
    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    protected fun SkikoComposeUiTest.type(keys: List<Pair<Key, Char?>>) = keys.forEach { (key, char) ->
        val pad = onNodeWithText("0")
        listOf(KeyEventType.KeyDown, KeyEventType.KeyUp).forEach { type ->
            if (shows("0")) pad.performKeyPress(KeyEvent(key = key, type = type, codePoint = char?.code ?: 0))
        }
        mainClock.advanceTimeBy(300)
    }

    protected fun SkikoComposeUiTest.shows(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    /** The PIN check runs off the test clock. */
    protected fun SkikoComposeUiTest.settle(done: () -> Boolean) {
        repeat(40) {
            if (done()) return
            Thread.sleep(25)
            mainClock.advanceTimeBy(100)
        }
    }

    companion object {
        private const val OFFLINE = "This PIN can't be verified offline on this device yet. Connect once and unlock it online first."

        val ALL = listOf(
            NuvioProfile(profileIndex = 1, name = "Main", avatarColorHex = "#1E88E5"),
            NuvioProfile(profileIndex = 2, name = "Living room", avatarColorHex = "#8E24AA", pinEnabled = true),
            NuvioProfile(profileIndex = 3, name = "Kids", avatarColorHex = "#43A047"),
        )

        val SIX = (1..6).map { NuvioProfile(profileIndex = it, name = "Profile $it", avatarColorHex = "#1E88E5") }

        private val HISTORY = TrackingHistorySource(
            object : TrackingHistoryProvider {
                override val providerId = TrackingProviderId.SIMKL
                override val account = MutableStateFlow<TrackingHistoryAccount?>(TrackingHistoryAccount(1, 1))
                override suspend fun loadPage(profileId: Int, cursor: String?) = TrackingHistoryPage(emptyList(), null)
            },
            TrackingHistoryAccount(1, 1),
        )

        private fun field(owner: Any, name: String) = owner.javaClass.getDeclaredField(name).apply { isAccessible = true }

        @Suppress("UNCHECKED_CAST")
        fun seedProfiles(profiles: List<NuvioProfile>) {
            // Signed out, so a PIN is checked against the cached digest and never against the server.
            (field(AuthRepository, "_state").get(AuthRepository) as MutableStateFlow<AuthState>).value = AuthState.Unauthenticated
            (field(ProfileRepository, "_state").get(ProfileRepository) as MutableStateFlow<ProfileState>).value =
                ProfileState(profiles, profiles.first(), true, true, true)
            val payload = CachedProfilePinPayload(salt = "salt", digest = hashProfilePin(2, "salt", "1234"))
            ProfilePinCacheStorage.savePayload(2, Json.encodeToString(CachedProfilePinPayload.serializer(), payload))
            field(AvatarRepository, "standardLoaded").set(AvatarRepository, true)
            field(AvatarRepository, "cacheHydrated").set(AvatarRepository, true)
            field(AvatarRepository, "lastStandardRefresh").set(AvatarRepository, TimeSource.Monotonic.markNow())
        }
    }
}

class SidebarProfileSwitchingTest : ProfileSwitchingContract(DesktopNavigationLayout.Sidebar) {
    @OptIn(ExperimentalTestApi::class)
    override fun SkikoComposeUiTest.openProfiles() {
        onAllNodes(isRoot())[0].performMouseInput { moveTo(Offset(34f, 46f)); press(); release() }
        mainClock.advanceTimeBy(800)
    }

    /** The pad opens above the sidebar's own items, which move down to make room for it. */
    @OptIn(ExperimentalTestApi::class)
    @Test fun pinPadStaysClearOfTheSidebarItems() = screen(profiles = ALL.take(2)) {
        openPin()
        mainClock.advanceTimeBy(1_000)
        val pad = bounds("0").bottom
        val home = onNodeWithContentDescription("Home").fetchSemanticsNode().boundsInWindow.top
        assertTrue(pad <= home, "The PIN pad ends at $pad, over the Home item that starts at $home")
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun itemsStepAsideWhenALowWindowHasNoRoom() = screen(height = 480) {
        assertTrue(homeShown())
        openPin()
        mainClock.advanceTimeBy(600)
        assertTrue(!homeShown(), "Home must not lie under the PIN pad")
        assertTrue(bounds("0").bottom <= 480f, "The whole pad must fit: ${bounds("0")}")
        "1234".forEach { click(it.toString()) }
        settle { selected.isNotEmpty() }
        mainClock.advanceTimeBy(600)
        assertTrue(homeShown(), "The items must come back")
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun sixProfilesStayClearOfTheSidebarItems() = screen(height = 792, profiles = SIX) {
        openProfiles()
        mainClock.advanceTimeBy(600)
        val last = bounds("Profile 6").bottom
        val home = onNodeWithContentDescription("Home").fetchSemanticsNode().boundsInWindow.top
        assertTrue(last <= home, "The list ends at $last, over the Home item that starts at $home")
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun aVeryLowWindowKeepsItsItems() = screen(height = 360) { assertTrue(homeShown()) }

    @OptIn(ExperimentalTestApi::class)
    private fun SkikoComposeUiTest.homeShown() = onAllNodesWithContentDescription("Home").fetchSemanticsNodes().isNotEmpty()

    @Test fun lithuanianCancelIsNotCut() = cancelFits("lt", "Atšaukti")

    @Test fun russianCancelIsNotCut() = cancelFits("ru", "Отмена")

    @OptIn(ExperimentalTestApi::class)
    private fun cancelFits(language: String, cancel: String) {
        val original = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(language))
        try {
            screen {
                openPin()
                val label = onNodeWithText(cancel, useUnmergedTree = true).fetchSemanticsNode()
                val layouts = mutableListOf<TextLayoutResult>()
                runOnIdle { label.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) }
                val text = layouts.single().multiParagraph.maxIntrinsicWidth
                val key = onNodeWithText(cancel).fetchSemanticsNode().size.width
                assertTrue(text + 2 <= key, "$cancel is $text wide in a $key wide key")
            }
        } finally {
            Locale.setDefault(original)
        }
    }
}

class TopBarProfileSwitchingTest : ProfileSwitchingContract(DesktopNavigationLayout.TopBar) {
    @OptIn(ExperimentalTestApi::class)
    override fun SkikoComposeUiTest.openProfiles() {
        val avatar = onNodeWithContentDescription("Settings")
        avatar.performMouseInput { moveTo(center); press() }
        mainClock.advanceTimeBy(900)
        avatar.performMouseInput { release() }
        mainClock.advanceTimeBy(800)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun pinPadStaysInsideTheWindow() = screen(width = 1024, height = 640) {
        openPin()
        val pad = bounds("0")
        assertTrue(pad.bottom <= 640f && pad.right <= 1024f, "The PIN pad leaves the window: $pad")
    }
}
