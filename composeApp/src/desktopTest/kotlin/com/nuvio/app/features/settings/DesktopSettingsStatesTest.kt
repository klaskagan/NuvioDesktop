package com.nuvio.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.core.network.NetworkCondition
import com.nuvio.app.core.network.NetworkStatusRepository
import com.nuvio.app.core.network.NetworkStatusUiState
import com.nuvio.app.features.addons.AddonCatalog
import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.AddonsUiState
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.HomeRepository
import com.nuvio.app.features.home.HomeUiState
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.player.skip.KeyCheckResult
import com.nuvio.app.features.player.skip.keyCheckResult
import com.nuvio.app.features.settings.desktop.DesktopDebridSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopHomeSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopIntegrationsSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopRatingsSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopTmdbSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopTrackingSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopUpNextSettingsPage
import com.nuvio.app.features.settings.desktop.LocalTrackingPageStatus
import com.nuvio.app.features.settings.desktop.PreviewRow
import com.nuvio.app.features.settings.desktop.TrackingPageStatus
import com.nuvio.app.features.settings.desktop.previewRowsShown
import com.nuvio.app.features.tracking.TrackingProviderId
import com.nuvio.app.features.trakt.TraktAuthRepository
import com.nuvio.app.features.trakt.TraktAuthUiState
import com.nuvio.app.features.trakt.TraktConnectionMode
import com.nuvio.app.features.wetrakr.WeTrakrAuthState
import com.nuvio.app.features.wetrakr.WeTrakrTracker
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import com.nuvio.app.testing.BlockedNetwork
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The Settings design's States: "Loading: Tracking", "Error: Home catalogs", "Saving: API key" and
 * "Offline: Services". Writes PNGs to build/reports/settings-states.
 * Run with -I scripts/desktop-ui-tests.init.gradle.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopSettingsStatesTest {
    /** The fixture sign-ins must never reach Trakt, nor the offline page's probe the real network. */
    @Before fun blockNetwork() = BlockedNetwork.install()

    private fun requireIsolatedStorage() = assumeTrue(
        "Changes accounts and settings: use scripts/desktop-ui-tests.init.gradle",
        System.getProperty("nuvio.test.isolatedHome") == "true",
    )

    private fun SkikoComposeUiTest.show(page: @Composable () -> Unit) {
        setContent { AppEnvironment { Box(Modifier.fillMaxSize().background(Color(0xFF08090B))) { page() } } }
        settle()
    }

    private fun SkikoComposeUiTest.settle() {
        mainClock.advanceTimeBy(600)
        waitForIdle()
    }

    private fun SkikoComposeUiTest.capture(name: String) {
        val directory = File("build/reports/settings-states").apply { mkdirs() }
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(directory, "$name.png"))
    }

    private fun SkikoComposeUiTest.count(tag: String) = onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size

    @Suppress("UNCHECKED_CAST")
    private fun <T> flowOf(owner: Any, name: String = "_uiState"): MutableStateFlow<T> =
        owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner) as MutableStateFlow<T>

    private fun weTrakrState(): MutableStateFlow<WeTrakrAuthState> {
        val store = WeTrakrTracker.javaClass.getDeclaredField("store").apply { isAccessible = true }.get(WeTrakrTracker)
        return flowOf(store, "mutableState")
    }

    private fun withTraktConnected(name: String?, block: () -> Unit) {
        TraktAuthRepository.ensureLoaded()
        val trakt = flowOf<TraktAuthUiState>(TraktAuthRepository)
        val original = trakt.value
        trakt.value = original.copy(mode = TraktConnectionMode.CONNECTED, username = name)
        try {
            block()
        } finally {
            trakt.value = original
        }
    }

    private fun withNetwork(condition: NetworkCondition, block: (MutableStateFlow<NetworkStatusUiState>) -> Unit) {
        val network = flowOf<NetworkStatusUiState>(NetworkStatusRepository)
        val original = network.value
        network.value = NetworkStatusUiState(condition)
        try {
            block(network)
        } finally {
            network.value = original
        }
    }

    @Test fun trackingDrawsOnlyTheUnknownAccountAsASkeletonAndNothingMoves() = runDesktopComposeUiTest(width = 1360, height = 1000) {
        requireIsolatedStorage()
        WeTrakrTracker.ensureLoaded()
        val wetrakr = weTrakrState()
        val signedOut = wetrakr.value
        withTraktConnected("klaskagan") {
            try {
                wetrakr.value = signedOut.copy(isAuthenticated = true, user = null, isBusy = true)
                show { DesktopTrackingSettingsPage(eyebrow = "Services", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
                assertEquals(1, count("tracking_card_wetrakr_title_skeleton"))
                assertEquals(1, count("tracking_card_wetrakr_status_skeleton"))
                assertEquals(1, count("tracking_card_wetrakr_action_skeleton"))
                assertEquals(0, count("tracking_card_wetrakr_disconnect"))
                // Trakt is known, so it stays as it is.
                assertEquals(0, count("tracking_card_trakt_title_skeleton"))
                onNodeWithTag("tracking_card_trakt_title").assertTextEquals("Connected as klaskagan")
                val card = onNodeWithTag("tracking_card_wetrakr").fetchSemanticsNode().boundsInRoot
                capture("loading-tracking")

                wetrakr.value = wetrakr.value.copy(user = com.nuvio.app.features.wetrakr.WeTrakrUser(username = "viktoras"), isBusy = false)
                settle()
                assertEquals(0, count("tracking_card_wetrakr_title_skeleton"))
                assertEquals(1, count("tracking_card_wetrakr_disconnect"))
                assertEquals(card, onNodeWithTag("tracking_card_wetrakr").fetchSemanticsNode().boundsInRoot)
            } finally {
                wetrakr.value = signedOut
            }
        }
    }

    @Test fun trackingPickersWaitForTheAccountTheyUse() = runDesktopComposeUiTest(width = 900, height = 1400) {
        requireIsolatedStorage()
        var status by mutableStateOf(TrackingPageStatus(loading = setOf(TrackingProviderId.TRAKT)))
        val settings = com.nuvio.app.features.tracking.TrackingSettingsUiState()
        show {
            CompositionLocalProvider(LocalSettingsRedesignRows provides true, LocalTrackingPageStatus provides status) {
                Column(Modifier.padding(24.dp).width(640.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(TrackingBrand.TRAKT, TrackingBrand.SIMKL).forEach { card(it) }
                    TrackingDataSources(isTablet = true, settingsUiState = settings, traktConnected = true, simklConnected = false)
                }
            }
        }
        assertEquals(1, count("tracking_card_trakt_title_skeleton"))
        assertEquals(0, count("tracking_card_simkl_title_skeleton"))
        val waiting = count("tracking_value_skeleton")
        assertTrue(waiting >= 3, "library, progress and more like this come from Trakt: $waiting")
        onNodeWithText("Library Source").assertExists()
        capture("loading-cards-and-pickers")
        status = TrackingPageStatus()
        settle()
        assertEquals(0, count("tracking_value_skeleton"))
    }

    @Composable
    private fun card(brand: TrackingBrand) = TrackingProviderCard(
        brand = brand, mode = TrackingConnectionCardMode.CONNECTED, credentialsConfigured = true, isLoading = false,
        connectedLabel = "Connected as klaskagan", connectedDescription = "Watchlist, progress, Continue Watching, scrobbles and lists.",
        signInDescription = "", finishSignInLabel = "", approvalDescription = "", connectLabel = "Connect", openLoginLabel = "",
        disconnectLabel = "Disconnect", missingCredentialsMessage = "", syncLabel = "Sync now", statusMessage = "Last synced 17:46",
        onConnectRequested = { null }, onResumeAuthorization = { null }, onCancelAuthorization = {}, onSyncRequested = {}, onDisconnect = {},
    )

    @Test fun offlineKeepsWhatIsKnownAndHidesNetworkActions() = runDesktopComposeUiTest(width = 1360, height = 1000) {
        requireIsolatedStorage()
        withTraktConnected("klaskagan") {
            withNetwork(NetworkCondition.NoInternet) { network ->
                show { DesktopTrackingSettingsPage(eyebrow = "Services", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
                assertEquals(1, count("settings_offline_banner"))
                onNodeWithTag("tracking_card_trakt_title").assertTextEquals("Connected as klaskagan")
                assertEquals(0, count("tracking_card_trakt_disconnect"))
                assertEquals(0, count("tracking_card_simkl_connect"))
                capture("offline-tracking")

                // A Nuvio server that doesn't answer is not offline: Trakt and Simkl still work.
                network.value = NetworkStatusUiState(NetworkCondition.ServersUnreachable)
                settle()
                assertEquals(0, count("settings_offline_banner"))
                assertEquals(1, count("tracking_card_simkl_connect"))
                assertEquals(1, count("tracking_card_trakt_disconnect"))
            }
        }
    }

    @Test fun offlineCardNamesTheLastSync() = runDesktopComposeUiTest(width = 900, height = 500) {
        show {
            CompositionLocalProvider(LocalSettingsRedesignRows provides true, LocalTrackingPageStatus provides TrackingPageStatus(offline = true)) {
                Column(Modifier.padding(24.dp).width(640.dp)) { card(TrackingBrand.TRAKT) }
            }
        }
        onNodeWithTag("tracking_card_trakt_status").assertTextEquals("Last synced 17:46 · offline")
        assertEquals(0, count("tracking_card_trakt_sync"))
    }

    @Test fun everyServicesPageShowsTheBannerOnce() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        withNetwork(NetworkCondition.NoInternet) {
            var page by mutableStateOf("tmdb")
            show {
                when (page) {
                    "tmdb" -> DesktopTmdbSettingsPage(eyebrow = "Services", topInset = 64.dp, scrollToTopRequests = emptyFlow())
                    "ratings" -> DesktopRatingsSettingsPage(eyebrow = "Services", topInset = 64.dp, scrollToTopRequests = emptyFlow(), onOpenTracking = {})
                    "integrations" -> DesktopIntegrationsSettingsPage(eyebrow = "Services", topInset = 64.dp, scrollToTopRequests = emptyFlow())
                    "debrid" -> DesktopDebridSettingsPage(eyebrow = "Services", topInset = 64.dp, scrollToTopRequests = emptyFlow(), onOpenFilters = {})
                }
            }
            listOf("tmdb", "ratings", "integrations", "debrid").forEach {
                page = it
                settle()
                assertEquals(1, count("settings_offline_banner"), it)
                capture("offline-$it")
            }
        }
    }

    @Test fun aKeyIsCheckedBeforeItIsSaved() = runDesktopComposeUiTest(width = 1360, height = 900) {
        requireIsolatedStorage()
        PlayerSettingsRepository.ensureLoaded()
        val original = PlayerSettingsRepository.uiState.value
        var answer = CompletableDeferred<KeyCheckResult>()
        val asked = mutableListOf<String>()
        try {
            PlayerSettingsRepository.setIntroSubmitEnabled(true)
            PlayerSettingsRepository.setIntroDbApiKey("")
            show {
                DesktopUpNextSettingsPage(
                    eyebrow = "Watch", topInset = 64.dp, scrollToTopRequests = emptyFlow(),
                    checkIntroDbKey = { asked += it; answer.await() },
                    checkAnimeSkipClientId = { KeyCheckResult.Valid },
                )
            }
            onNodeWithTag("settings_page_list").performScrollToKey("section_skipping")
            settle()
            onNodeWithTag("upnext_introdb_key").performTextInput("wrong-key")
            settle()
            onNodeWithTag("upnext_introdb_key_save").performClick()
            settle()
            onNodeWithText("Checking…").assertExists()
            assertEquals("", PlayerSettingsRepository.uiState.value.introDbApiKey)
            capture("saving-api-key-checking")

            answer.complete(KeyCheckResult.Rejected)
            settle()
            onNodeWithText("That key didn’t work. Check it on introdb.app and paste it again.").assertExists()
            onNodeWithText("Save").assertExists()
            assertEquals("", PlayerSettingsRepository.uiState.value.introDbApiKey)
            capture("saving-api-key-rejected")

            // Typing clears the message. An answer for the key before the last edit is dropped.
            answer = CompletableDeferred()
            onNodeWithTag("upnext_introdb_key").performTextReplacement("second-key")
            settle()
            assertEquals(0, onAllNodesWithText("That key didn’t work. Check it on introdb.app and paste it again.").fetchSemanticsNodes().size)
            onNodeWithTag("upnext_introdb_key_save").performClick()
            settle()
            onNodeWithTag("upnext_introdb_key").performTextReplacement("third-key")
            answer.complete(KeyCheckResult.Valid)
            settle()
            assertEquals("", PlayerSettingsRepository.uiState.value.introDbApiKey)

            onNodeWithTag("upnext_introdb_key_save").performClick()
            settle()
            assertEquals("third-key", PlayerSettingsRepository.uiState.value.introDbApiKey)
            assertEquals(listOf("wrong-key", "second-key", "third-key"), asked)
            assertEquals(0, count("upnext_introdb_key_save"))
        } finally {
            PlayerSettingsRepository.setIntroDbApiKey(original.introDbApiKey)
            PlayerSettingsRepository.setIntroSubmitEnabled(original.introSubmitEnabled)
        }
    }

    @Test fun onlyAnAuthorizationAnswerRefusesAKey() {
        assertEquals(KeyCheckResult.Valid, keyCheckResult(400))
        assertEquals(KeyCheckResult.Valid, keyCheckResult(200))
        assertEquals(KeyCheckResult.Rejected, keyCheckResult(401))
        assertEquals(KeyCheckResult.Rejected, keyCheckResult(403))
        assertEquals(KeyCheckResult.Unreachable, keyCheckResult(429))
        assertEquals(KeyCheckResult.Unreachable, keyCheckResult(503))
    }

    @Test fun homeNamesTheCatalogsThatDidntLoadAndKeepsTheRestWorking() = runDesktopComposeUiTest(width = 1360, height = 1000) {
        requireIsolatedStorage()
        val addons = flowOf<AddonsUiState>(AddonRepository)
        val original = addons.value
        val home = flowOf<HomeUiState>(HomeRepository)
        val originalHome = home.value
        fun addon(id: String, name: String, vararg catalogs: String) = ManagedAddon(
            "http://127.0.0.1:9/$id/manifest.json",
            AddonManifest(
                id, name, "", "1.0.0", resources = emptyList(), types = listOf("movie"),
                catalogs = catalogs.map { AddonCatalog("movie", it.lowercase(), it) }, transportUrl = "",
            ),
        )
        val broken = addon("states-cinemeta", "Cinemeta", "Popular", "New", "Hidden")
        val healthy = addon("states-healthy", "AIOMetadata", "Trending")
        try {
            addons.value = AddonsUiState(listOf(healthy, broken))
            runBlocking { HomeCatalogSettingsRepository.syncCatalogs(addons.value.addons) }
            val brokenKeys = HomeCatalogSettingsRepository.uiState.value.items.filter { it.addonName == "Cinemeta" }.map { it.key }
            assertEquals(3, brokenKeys.size)
            // A catalog Home doesn't show isn't missing from it.
            HomeCatalogSettingsRepository.setEnabled(brokenKeys.last(), false)
            home.value = HomeUiState(failedCatalogKeys = brokenKeys.toSet())
            show {
                DesktopHomeSettingsPage(
                    eyebrow = "Look", topInset = 64.dp, scrollToTopRequests = emptyFlow(),
                    catalogsLoading = false, catalogsError = null, onCollectionsClick = {},
                )
            }
            onNodeWithTag("settings_page_list").performScrollToKey("section_rows")
            settle()
            onNodeWithText("Couldn’t load 2 catalogs").assertExists()
            onNodeWithText("No answer from Cinemeta. The rest of this page still works.").assertExists()
            onNodeWithTag("home_catalogs_failed_action").assertExists()
            val preview = onNodeWithTag("appearance_live_preview").fetchSemanticsNode().config[SemanticsProperties.StateDescription]
            assertTrue("next=Popular" in preview && preview.endsWith("failed=false,true"), preview)
            capture("error-home-catalogs")

            // Asked again, the row stays and its button waits. One answer later it is gone.
            home.value = home.value.copy(isLoading = true)
            settle()
            assertEquals(1, count("home_catalogs_failed"))
            home.value = HomeUiState()
            settle()
            assertEquals(0, count("home_catalogs_failed"))

            // An addon that never answered is named by its host, and nobody knows how many catalogs it has.
            addons.value = AddonsUiState(listOf(healthy, ManagedAddon("https://addon.example/x/manifest.json", errorMessage = "timeout")))
            settle()
            onNodeWithText("Couldn’t load some catalogs").assertExists()
            onNodeWithText("No answer from addon.example. The rest of this page still works.").assertExists()

            // The dimmed row still opens the list of the catalogs that did load.
            onNodeWithTag("home_catalogs").performClick()
            settle()
            assertFalse(count("settings_page_back") == 0)
        } finally {
            addons.value = original
            home.value = originalHome
            HomeCatalogSettingsRepository.onProfileChanged()
        }
    }

    @Test fun thePreviewAlwaysShowsARowThatFailed() {
        val rows = listOf(PreviewRow("A", false), PreviewRow("B", false), PreviewRow("C", true))
        assertEquals(listOf("C"), previewRowsShown(rows, 1).map { it.title })
        assertEquals(listOf("A", "C"), previewRowsShown(rows, 2).map { it.title })
        assertEquals(listOf("A", "B"), previewRowsShown(rows.dropLast(1), 2).map { it.title })
        assertEquals(emptyList(), previewRowsShown(emptyList(), 2))
    }
}
