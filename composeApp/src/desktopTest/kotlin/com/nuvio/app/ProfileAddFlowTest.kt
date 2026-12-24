package com.nuvio.app

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.network.ServerCapabilities
import com.nuvio.app.core.network.ServerConfiguration
import com.nuvio.app.core.network.ServerConfigurationRepository
import com.nuvio.app.core.network.SupabaseProvider
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.profiles.AvatarCatalogItem
import com.nuvio.app.features.profiles.AvatarRepository
import com.nuvio.app.features.profiles.NuvioProfile
import com.nuvio.app.features.profiles.ProfileEditScreen
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.profiles.ProfileState
import com.nuvio.app.features.settings.DesktopNavigationLayout
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * NUVIO-BUG-78: the real app gate with isolated profile storage.
 *
 * - Settings -> Profiles -> Add Profile opens the add form, not the Who's watching picker.
 * - A new profile starts on an avatar the existing profiles do not use.
 * - With an empty profile folder the picker offers Add Profile at once and opens the same form.
 * - After the profile in use is deleted, a remaining profile with a PIN opens only with its PIN (NUVIO-BUG-199),
 *   also when another device deleted it (NUVIO-BUG-202).
 *
 * Run with -I scripts/desktop-ui-tests.init.gradle.
 */
@OptIn(ExperimentalTestApi::class)
class ProfileAddFlowTest {
    private val avatars = listOf(
        AvatarCatalogItem(id = "bram", displayName = "Bram", category = "character", sortOrder = 1),
        AvatarCatalogItem(id = "mila", displayName = "Mila", category = "character", sortOrder = 2),
        AvatarCatalogItem(id = "otto", displayName = "Otto", category = "character", sortOrder = 3),
    )
    private val first = NuvioProfile(profileIndex = 1, name = "Viktoras", avatarColorHex = "#A95B6A", avatarId = "bram")
    private val second = NuvioProfile(profileIndex = 2, name = "Kids", avatarColorHex = "#2F7D64", avatarId = "mila")

    @Suppress("UNCHECKED_CAST")
    private fun <T> field(owner: Any, name: String): java.lang.reflect.Field =
        owner.javaClass.getDeclaredField(name).apply { isAccessible = true }

    @Suppress("UNCHECKED_CAST")
    private fun <T> stateOf(owner: Any): MutableStateFlow<T> = field<T>(owner, "_state").get(owner) as MutableStateFlow<T>

    /** An anonymous account (Continue without account) with the given local profiles and avatar catalog. */
    private fun seed(
        profiles: List<NuvioProfile>,
        avatars: List<AvatarCatalogItem> = this.avatars,
        active: NuvioProfile? = profiles.firstOrNull(),
        isAnonymous: Boolean = true,
    ) {
        stateOf<AuthState>(AuthRepository).value = AuthState.Authenticated("bug78-user", null, isAnonymous = isAnonymous)
        if (profiles.isNotEmpty()) {
            field<Any>(ProfileRepository, "loadedCacheForUserId").set(ProfileRepository, "bug78-user")
            field<Any>(ProfileRepository, "activeProfileIndex").set(ProfileRepository, checkNotNull(active).profileIndex)
            stateOf<ProfileState>(ProfileRepository).value = ProfileState(
                profiles = profiles,
                activeProfile = active,
                isLoaded = true,
                hasEverSelectedProfile = true,
                rememberLastProfileEnabled = true,
            )
        }
        // A catalog the test owns: marked as cached and freshly refreshed so no fetch replaces it.
        field<Any>(AvatarRepository, "standardCatalog").set(AvatarRepository, avatars)
        field<Any>(AvatarRepository, "standardLoaded").set(AvatarRepository, true)
        field<Any>(AvatarRepository, "cacheHydrated").set(AvatarRepository, true)
        field<Any>(AvatarRepository, "lastStandardRefresh").set(AvatarRepository, TimeSource.Monotonic.markNow())
        field<Any>(AvatarRepository, "_avatars").let {
            @Suppress("UNCHECKED_CAST")
            (it.get(AvatarRepository) as MutableStateFlow<List<AvatarCatalogItem>>).value = avatars
        }
    }

    private fun SkikoComposeUiTest.showApp(initialTab: AppScreenTab) {
        ThemeSettingsRepository.ensureLoaded()
        ThemeSettingsRepository.setDesktopNavigationLayout(DesktopNavigationLayout.Sidebar)
        HomeCatalogSettingsRepository.setSeasonalCollectionsEnabled(false)
        setContent {
            AppEnvironment {
                AppGate(
                    initialTab = initialTab,
                    initialRoute = com.nuvio.app.navigation.TabsRoute,
                    useNativeNavigation = false,
                    useNativeTabBar = false,
                    useTabletFloatingTabBar = false,
                    ownsAppRuntime = false,
                    bypassAppGate = false,
                    renderMainContent = true,
                    onNavigate = null,
                    onGoBack = null,
                    onReplace = null,
                    onActivate = null,
                    onAppReady = null,
                    onMainContentMountChanged = null,
                    onMainContentVisibleChanged = null,
                    onTabTitles = null,
                    nativeProfileSwitcherController = null,
                    appGateController = null,
                )
            }
        }
    }

    private fun SkikoComposeUiTest.waitForTag(tag: String) =
        waitUntil(timeoutMillis = 180_000) { onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    private fun SkikoComposeUiTest.waitForText(text: String) =
        waitUntil(timeoutMillis = 180_000) { onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun SkikoComposeUiTest.count(text: String) = onAllNodes(hasText(text)).fetchSemanticsNodes().size

    private fun SkikoComposeUiTest.openSettingsAddProfile() {
        waitForTag("settings_rail_Profiles")
        onNodeWithTag("settings_rail_Profiles").performClick()
        waitForTag("profiles_add")
        onNodeWithTag("profiles_add").performClick()
    }

    private fun requireIsolatedStorage() = assumeTrue(
        "Full app tests require isolated profile storage; use scripts/desktop-ui-tests.init.gradle",
        System.getProperty("nuvio.test.isolatedHome") == "true",
    )

    @Test fun settingsAddProfileOpensTheAddFormNotThePicker() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        seed(listOf(first, second))
        showApp(AppScreenTab.Settings)
        openSettingsAddProfile()
        // The add form shows its Create Profile button; the picker would show "Who's watching?".
        waitUntil(timeoutMillis = 180_000) {
            count("Create Profile") > 0 || count("Who's watching?") > 0
        }
        assertEquals(0, count("Who's watching?"), "Add Profile must not open the Who's watching picker")
        assertEquals(1, count("Create Profile"))
    }

    @Test fun newProfileStartsOnAnAvatarTheExistingProfilesDoNotUse() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        seed(listOf(first, second))
        showApp(AppScreenTab.Settings)
        openSettingsAddProfile()
        waitUntil(timeoutMillis = 180_000) {
            count("Create Profile") > 0 || count("Who's watching?") > 0
        }
        assertEquals(1, count("Create Profile"), "The add form must be open")
        // Bram and Mila are taken: the form starts on the next one.
        waitForText("Avatar: Otto")
    }

    /** NUVIO-BUG-108: the form is the redesign's settings page, with its save button always in view. */
    @Test fun addFormIsARedesignedPageWithItsSaveButtonInView() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        // More avatars than fit the window, as the real catalog has.
        seed(listOf(first, second), avatars + (1..200).map {
            AvatarCatalogItem(id = "extra-$it", displayName = "Extra $it", category = "character", sortOrder = 10 + it)
        })
        showApp(AppScreenTab.Settings)
        openSettingsAddProfile()
        waitForText("Create Profile")
        waitForTag("profile_edit_page")
        onNodeWithTag("settings_page_layout").assertExists()
        // The scrolling area starts under the 28 dp macOS title bar, so no text passes behind its buttons.
        val listTop = onNodeWithTag("settings_page_list").fetchSemanticsNode().boundsInRoot.top / density.density
        assertTrue(listTop >= 28f, "The page scrolls under the window buttons: its list starts at $listTop dp")
        onNodeWithTag("profile_edit_save").assertIsDisplayed().assertIsNotEnabled()
        onNodeWithTag("profile_edit_name").performTextInput("Guest")
        waitForIdle()
        onNodeWithTag("profile_edit_save").assertIsDisplayed().assertIsEnabled()
        val dir = java.io.File("build/reports/profile-edit").apply { mkdirs() }
        javax.imageio.ImageIO.write(onAllNodes(isRoot()).onFirst().captureToImage().toAwtImage(), "png", java.io.File(dir, "add.png"))
        // Back leaves the form for Settings, without the picker in between.
        onNodeWithTag("settings_page_back").performClick()
        waitForTag("settings_rail_Profiles")
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasTestTag("profile_edit_page")).fetchSemanticsNodes().isEmpty() }
        assertEquals(0, count("Who's watching?"))
    }

    /** NUVIO-BUG-108: Edit is the same page, with the PIN and Delete rows after the avatars. */
    @Test fun editFormKeepsSecurityAndDelete() = runDesktopComposeUiTest(width = 1360, height = 1000) {
        requireIsolatedStorage()
        seed(listOf(first, second))
        setContent { AppEnvironment { ProfileEditScreen(profile = second, onBack = {}, onSaved = {}) } }
        waitForTag("profile_edit_save")
        waitForText("Avatar: Mila")
        onNodeWithTag("profile_edit_save").assertIsEnabled()
        onNodeWithTag("profile_edit_pin").assertIsDisplayed()
        onNodeWithTag("profile_edit_avatar_url").performTextInput("not a link")
        waitForText("Enter a valid http:// or https:// image URL.")
        onNodeWithTag("profile_edit_save").assertIsNotEnabled()
        waitForIdle()
        val dir = java.io.File("build/reports/profile-edit").apply { mkdirs() }
        javax.imageio.ImageIO.write(onAllNodes(isRoot()).onFirst().captureToImage().toAwtImage(), "png", java.io.File(dir, "edit.png"))
        onNodeWithTag("profile_edit_delete").performClick()
        waitForText("All data for \"Kids\" will be permanently deleted.")
    }

    @Test fun emptyProfileFolderPickerOffersAddAndOpensTheForm() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        seed(emptyList())
        showApp(AppScreenTab.Home)
        waitForText("Who's watching?")
        waitForText("Add Profile")
        onNodeWithText("Add Profile").performClick()
        waitForText("Create Profile")
        assertEquals(0, count("Who's watching?"))
        // Nothing is taken yet: the first avatar of the catalog.
        waitForText("Avatar: Bram")
    }

    /** Answers PIN checks on this computer, so the test never asks the real account server. */
    private fun withPinServer(pin: String, accountProfiles: () -> List<NuvioProfile> = { emptyList() }, block: () -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/rest/v1/rpc/verify_profile_pin") { exchange ->
                val right = "\"$pin\"" in exchange.requestBody.readBytes().decodeToString()
                val body = """[{"unlocked":$right}]""".toByteArray()
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            createContext("/rest/v1/rpc/sync_pull_profiles") { exchange ->
                val body = Json.encodeToString(accountProfiles()).toByteArray()
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            executor = Executors.newCachedThreadPool { task -> Thread(task).apply { isDaemon = true } }
            start()
        }
        try {
            check(
                ServerConfigurationRepository.saveCustom(
                    ServerConfiguration(
                        backendUrl = "http://127.0.0.1:${server.address.port}",
                        publishableKey = "fixture-key",
                        capabilities = ServerCapabilities(emailPasswordAuth = true, tvLogin = false),
                        isCustom = true,
                    ),
                ),
            )
            runBlocking { SupabaseProvider.reset() }
            block()
        } finally {
            server.stop(0)
            ServerConfigurationRepository.useOfficial()
            runBlocking { SupabaseProvider.reset() }
        }
    }

    private fun SkikoComposeUiTest.enterPin(pin: String) = pin.forEach { digit ->
        onNode(hasText(digit.toString()) and hasClickAction()).performClick()
    }

    @Test fun afterDeletingTheProfileInUseALockedProfileOpensOnlyWithItsPin() {
        requireIsolatedStorage()
        withPinServer("1234") {
            runDesktopComposeUiTest(width = 1360, height = 850) {
                seed(listOf(first.copy(pinEnabled = true), second), active = second)
                showApp(AppScreenTab.Settings)
                waitForTag("settings_rail_Profiles")
                onNodeWithTag("settings_rail_Profiles").performClick()
                waitForTag("profiles_edit")
                onNodeWithTag("profiles_edit").performClick()
                waitForText("Who's watching?")
                waitUntil(timeoutMillis = 180_000) { onAllNodes(hasTestTag("profiles_edit")).fetchSemanticsNodes().isEmpty() }
                assertEquals(1, onAllNodes(hasContentDescription("Back")).fetchSemanticsNodes().size, "the picker of an open profile has a way back")

                onNodeWithText("Manage Profiles").performClick()
                onNodeWithText("Kids").performClick()
                waitForTag("profile_edit_page")
                onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasTestTag("profile_edit_delete"))
                onNodeWithTag("profile_edit_delete").performClick()
                waitForText("All data for \"Kids\" will be permanently deleted.")
                onNode(hasText("Delete") and hasClickAction()).performClick()
                waitForText("Who's watching?")
                waitUntil(timeoutMillis = 180_000) {
                    onAllNodes(hasTestTag("profile_edit_page")).fetchSemanticsNodes().isEmpty() && count("Kids") == 0
                }

                assertEquals(0, onAllNodes(hasContentDescription("Back")).fetchSemanticsNodes().size, "Back opens the locked profile")
                onAllNodes(isRoot()).onFirst().performKeyInput { pressKey(Key.Escape) }
                waitForIdle()
                assertEquals(1, count("Who's watching?"), "Esc opened the locked profile")

                onNodeWithText("Viktoras").performClick()
                waitForText("Enter PIN")
                enterPin("9999")
                waitForText("Incorrect PIN")
                enterPin("1234")
                waitForTag("settings_rail_Profiles")
                assertEquals(1, ProfileRepository.activeProfileId)
            }
        }
    }

    /** The app opens on the remembered profile, then the account answers that another device deleted it. */
    private fun openAppOnProfileDeletedElsewhere(remaining: NuvioProfile, block: SkikoComposeUiTest.() -> Unit) {
        requireIsolatedStorage()
        val appIsOpen = CountDownLatch(1)
        withPinServer("1234", accountProfiles = { appIsOpen.await(180, TimeUnit.SECONDS); listOf(remaining) }) {
            try {
                runDesktopComposeUiTest(width = 1360, height = 850) {
                    seed(listOf(remaining, second), active = second, isAnonymous = false)
                    showApp(AppScreenTab.Settings)
                    waitForTag("settings_rail_Profiles")
                    assertEquals(2, ProfileRepository.activeProfileId)
                    appIsOpen.countDown()
                    waitUntil(timeoutMillis = 180_000) { ProfileRepository.activeProfileId == 1 }
                    block()
                }
            } finally {
                appIsOpen.countDown()
                stateOf<AuthState>(AuthRepository).value = AuthState.Loading
            }
        }
    }

    @Test fun aLockedProfileStaysLockedWhenAnotherDeviceDeletesTheProfileInUse() =
        openAppOnProfileDeletedElsewhere(first.copy(pinEnabled = true)) {
            waitForText("Who's watching?")
            waitUntil(timeoutMillis = 180_000) { onAllNodes(hasTestTag("settings_rail_Profiles")).fetchSemanticsNodes().isEmpty() }
            onNodeWithText("Viktoras").performClick()
            waitForText("Enter PIN")
            enterPin("1234")
            waitForTag("settings_rail_Profiles")
        }

    @Test fun anOpenProfileTakesOverWhenAnotherDeviceDeletesTheProfileInUse() =
        openAppOnProfileDeletedElsewhere(first) {
            waitUntil(timeoutMillis = 180_000) { !ProfileRepository.state.value.activeProfileNotChosen }
            // Another profile starts on its Home, as after a switch in the picker.
            waitUntil(timeoutMillis = 180_000) { onAllNodes(hasTestTag("settings_rail_Profiles")).fetchSemanticsNodes().isEmpty() }
            assertEquals(0, count("Who's watching?"))
        }
}
