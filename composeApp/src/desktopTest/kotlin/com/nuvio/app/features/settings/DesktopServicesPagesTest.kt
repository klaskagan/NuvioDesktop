package com.nuvio.app.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.features.mdblist.MdbListAuthState
import com.nuvio.app.features.mdblist.MdbListSettingsRepository
import com.nuvio.app.features.mdblist.MdbListTracker
import com.nuvio.app.features.settings.desktop.DesktopIntegrationsSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopRatingsSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopTmdbSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopDebridSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopTrackingSettingsPage
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.features.details.MetaDetailsRepository
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assert

/**
 * Settings → Services in the desktop redesign (design doc Pages → Services): TMDB, Ratings and
 * Integrations. Writes PNGs to build/reports/settings-services.
 * Run with -I scripts/desktop-ui-tests.init.gradle.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopServicesPagesTest {
    private fun requireIsolatedStorage() = assumeTrue(
        "Writes TMDB and MDBList settings: use scripts/desktop-ui-tests.init.gradle",
        System.getProperty("nuvio.test.isolatedHome") == "true",
    )

    private fun SkikoComposeUiTest.show(page: @Composable () -> Unit) {
        setContent { AppEnvironment { page() } }
        settle()
    }

    private fun SkikoComposeUiTest.settle() {
        mainClock.advanceTimeBy(600)
        waitForIdle()
    }

    private fun SkikoComposeUiTest.capture(name: String) {
        settle()
        val directory = File("build/reports/settings-services").apply { mkdirs() }
        onAllNodes(isRoot()).fetchSemanticsNodes().indices.forEach { i ->
            val suffix = if (i == 0) "" else "-dialog$i"
            ImageIO.write(onAllNodes(isRoot())[i].captureToImage().toAwtImage(), "png", File(directory, "$name$suffix.png"))
        }
    }

    private fun SkikoComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    @Test fun tmdbModulesCollapseWhileEnrichmentIsOffAndKeysSave() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        TmdbSettingsRepository.ensureLoaded()
        TmdbSettingsRepository.setEnabled(true)
        show { DesktopTmdbSettingsPage(eyebrow = "Services", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
        assertEquals(1, count("tmdb_module_artwork"))
        assertEquals(0, count("tmdb_modules_off"))
        capture("tmdb-1360")

        onNodeWithTag("tmdb_enabled").performClick()
        settle()
        assertEquals(false, TmdbSettingsRepository.uiState.value.enabled)
        assertEquals(0, count("tmdb_module_artwork"))
        assertEquals(1, count("tmdb_modules_off"))

        // Save shows only while the field differs from what's stored.
        assertEquals(0, count("tmdb_language_save"))
        onNodeWithTag("tmdb_language").performTextInput("x")
        settle()
        assertEquals(1, count("tmdb_language_save"))
        // Rows compose inside the wheel's scroll handling.
        onNodeWithTag("settings_page_list").performMouseInput { scroll(6f) }
        settle()
        TmdbSettingsRepository.setEnabled(true)
    }

    /**
     * Regression (1 Dec): the redesign showed API keys in plain text. Today's fields hid them behind
     * an eye. Compose desktop keeps the field's Password flag after a reveal, so the reveal is
     * checked on the eye's action label. The captures show dots, then the text.
     */
    @Test fun apiKeyFieldsAreHiddenUntilRevealed() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        show { com.nuvio.app.features.settings.desktop.DesktopTmdbSettingsPage(eyebrow = "Services", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
        val password = androidx.compose.ui.semantics.SemanticsProperties.Password
        onNodeWithTag("tmdb_api_key").assert(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(password))
        onNodeWithTag("tmdb_language").assert(androidx.compose.ui.test.SemanticsMatcher.keyNotDefined(password))
        fun revealLabel() = onNodeWithTag("tmdb_api_key_reveal", useUnmergedTree = true).fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsActions.OnClick].label
        assertEquals("Show value", revealLabel())
        onNodeWithTag("tmdb_api_key").performTextInput("secret-test-key")
        capture("tmdb-key-hidden")
        onNodeWithTag("tmdb_api_key_reveal").performClick()
        settle()
        assertEquals("Hide value", revealLabel())
        capture("tmdb-key-revealed")
    }

    @Test fun ratingsShowProvidersAndAskForCredentials() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        MdbListSettingsRepository.ensureLoaded()
        var openedTracking = 0
        show { DesktopRatingsSettingsPage(eyebrow = "Services", topInset = 64.dp, scrollToTopRequests = emptyFlow(), onOpenTracking = { openedTracking++ }) }
        // Isolated storage has no MDBList account or key.
        assertEquals(1, count("ratings_needs_credentials"))
        assertEquals(0, count("ratings_account"))
        assertEquals(1, count("ratings_api_key"))
        capture("ratings-1360")
        onNodeWithTag("ratings_enabled").performClick()
        settle()
        assertEquals(true, MdbListSettingsRepository.uiState.value.enabled)
        assertEquals(1, count("ratings_hero"))
        onNodeWithTag("ratings_enabled").performClick()
        settle()
        assertEquals(0, openedTracking)
    }

    /**
     * Design doc "Ratings": the API key belongs to people without a connected MDBList account. A key
     * saved earlier overrides the account, so it stays reachable until it is cleared.
     */
    @Test fun ratingsApiKeyShowsOnlyWithoutAnAccountOrWhileOneIsSaved() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        MdbListSettingsRepository.ensureLoaded()
        val auth = mdbListAuthState()
        val signedOut = auth.value
        var searchKeys = emptyList<String>()
        try {
            show {
                searchKeys = settingsSearchEntries(
                    isTablet = true, pluginsEnabled = false, notificationsEnabled = false, externalPlayerSupported = false,
                    supportersContributorsPageEnabled = false, accountDeletionEnabled = false, personalMediaAddonCopyEnabled = false,
                    liquidGlassNativeTabBarSupported = false, switchProfileAvailable = false, checkForUpdatesAvailable = false,
                ).map { it.key }
                DesktopRatingsSettingsPage(eyebrow = "Services", topInset = 64.dp, scrollToTopRequests = emptyFlow(), onOpenTracking = {})
            }
            assertEquals(1, count("ratings_api_key"))
            assertTrue("mdb-api-key" in searchKeys)

            auth.value = signedOut.copy(isAuthenticated = true)
            waitUntil(timeoutMillis = 5_000) { count("ratings_account") == 1 }
            settle()
            assertEquals(0, count("ratings_api_key"))
            assertEquals(0, count("settings_section_key"))
            assertFalse("mdb-api-key" in searchKeys, "Settings search and the palette must not offer a row the page hides")
            capture("ratings-account")

            MdbListSettingsRepository.setApiKey("saved-key")
            waitUntil(timeoutMillis = 5_000) { count("ratings_api_key") == 1 }
            assertTrue("mdb-api-key" in searchKeys)
        } finally {
            auth.value = signedOut
            MdbListSettingsRepository.setApiKey("")
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun mdbListAuthState(): MutableStateFlow<MdbListAuthState> {
        fun field(owner: Any, name: String): Any = owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner)
        return field(field(MdbListTracker, "store"), "mutableState") as MutableStateFlow<MdbListAuthState>
    }

    @Test fun integrationsHoldDiscordKinopoiskAndFootballLineups() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        show { DesktopIntegrationsSettingsPage(eyebrow = "Services", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
        assertEquals(1, count("integrations_kinopoisk"))
        assertEquals(1, count("integrations_lineups"))
        assertEquals(if (DiscordRichPresenceRepository.isSupported) 1 else 0, count("integrations_discord"))
        // No key stored in isolated storage, so there's nothing to remove.
        assertEquals(0, count("integrations_lineups_remove"))
        capture("integrations-1360")
    }

    @Test fun trackingShowsAccountsAndUsedForAndScrolls() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        show { DesktopTrackingSettingsPage(eyebrow = "Services", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
        assertEquals(1, count("settings_section_accounts"))
        // Nothing is connected in isolated storage, so no Trakt, Simkl or MDBList sections.
        assertEquals(0, count("settings_section_trakt"))
        // Every tracker shows the unified brand card, not connected, with Connect as the main action.
        for (brand in listOf("trakt", "wetrakr", "simkl", "mdblist")) {
            assertEquals(1, count("tracking_card_$brand"), brand)
            assertEquals(1, count("tracking_card_${brand}_connect"), brand)
        }
        onNodeWithTag("tracking_card_trakt_title").assertTextEquals("Not connected")
        capture("tracking-1360")
        // Today's rows compose inside the wheel's scroll handling.
        repeat(4) {
            onNodeWithTag("settings_page_list").performMouseInput { scroll(6f) }
            settle()
        }
        onNodeWithTag("settings_page_list").performScrollToKey("section_used_for")
        settle()
        assertEquals(1, count("settings_section_used_for"))
        capture("tracking-scrolled")
    }

    @Test fun trackingBrandCardsShowEachStateWithItsActions() = runDesktopComposeUiTest(width = 900, height = 760) {
        var disconnected = false
        var synced = false
        var cancelled = false
        show {
            androidx.compose.runtime.CompositionLocalProvider(LocalSettingsRedesignRows provides true) {
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(24.dp).width(640.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                ) {
                    fakeCard(TrackingBrand.TRAKT, TrackingConnectionCardMode.CONNECTED, onDisconnect = { disconnected = true })
                    fakeCard(TrackingBrand.MDBLIST, TrackingConnectionCardMode.CONNECTED, status = "Last synced today 17:40", onSync = { synced = true })
                    fakeCard(TrackingBrand.SIMKL, TrackingConnectionCardMode.AWAITING_APPROVAL, code = "A7KQ-29", onCancel = { cancelled = true })
                }
            }
        }
        onNodeWithTag("tracking_card_trakt_title").assertTextEquals("Connected as klaskagan")
        onNodeWithTag("tracking_card_mdblist_status").assertTextEquals("Last synced today 17:40")
        onNodeWithTag("tracking_card_simkl_code").assertTextEquals("A7KQ-29")
        assertEquals(1, count("tracking_card_simkl_copy"))
        assertEquals(1, count("tracking_card_simkl_open"))
        capture("tracking-cards-states")
        onNodeWithTag("tracking_card_mdblist_sync").performClick()
        onNodeWithTag("tracking_card_simkl_cancel").performClick()
        settle()
        assertTrue(synced)
        assertTrue(cancelled)
        // Disconnect asks first.
        onNodeWithTag("tracking_card_trakt_disconnect").performClick()
        settle()
        assertFalse(disconnected)
        capture("tracking-cards-disconnect-confirm")
    }

    @androidx.compose.runtime.Composable
    private fun fakeCard(
        brand: TrackingBrand,
        mode: TrackingConnectionCardMode,
        status: String? = null,
        code: String? = null,
        onDisconnect: () -> Unit = {},
        onSync: (() -> Unit)? = null,
        onCancel: () -> Unit = {},
    ) = TrackingProviderCard(
        brand = brand, mode = mode, credentialsConfigured = true, isLoading = false,
        connectedLabel = "Connected as klaskagan", connectedDescription = "Watchlist, progress, Continue Watching, scrobbles and lists.",
        signInDescription = "Sign in to sync.", finishSignInLabel = "Finish signing in",
        approvalDescription = "Open simkl.com/pin and enter this code.", connectLabel = "Connect", openLoginLabel = "Open simkl.com",
        disconnectLabel = "Disconnect", missingCredentialsMessage = "Missing client ID", approvalCode = code,
        syncLabel = onSync?.let { "Sync now" }, statusMessage = status, websiteLabel = "Visit", websiteUrl = "https://example.com",
        onConnectRequested = { null }, onResumeAuthorization = { null }, onCancelAuthorization = onCancel,
        onSyncRequested = onSync, onDisconnect = onDisconnect,
    )

    /** Gives every visible Debrid account a test key with link resolving on, and restores the original state after [block]. */
    private fun withDebridAccounts(block: () -> Unit) {
        val repo = com.nuvio.app.features.debrid.DebridSettingsRepository
        repo.ensureLoaded()
        val original = repo.uiState.value
        val providers = com.nuvio.app.features.debrid.DebridProviders.visible()
        try {
            providers.forEach { repo.setProviderApiKey(it.id, "test-key-${it.id}") }
            repo.setLinkResolvingEnabled(true)
            block()
        } finally {
            providers.forEach { repo.setProviderApiKey(it.id, original.apiKeyFor(it.id)) }
            repo.setLinkResolvingEnabled(original.enabled)
            repo.setStreamPreferences(original.streamPreferences)
        }
    }

    @Test fun debridShowsTheDesignSectionsAndScrollsToTheEnd() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        withDebridAccounts {
            var openedFilters = false
            show { DesktopDebridSettingsPage(eyebrow = "Services", topInset = 64.dp, scrollToTopRequests = emptyFlow(), onOpenFilters = { openedFilters = true }) }
            assertEquals(1, count("settings_section_accounts"))
            capture("debrid-1360")
            repeat(12) {
                onNodeWithTag("settings_page_list").performMouseInput { scroll(8f) }
                settle()
            }
            onNodeWithTag("settings_page_list").performScrollToKey("section_results")
            settle()
            assertEquals(1, count("settings_section_results"))
            capture("debrid-results")
            onNodeWithTag("settings_page_list").performScrollToKey("section_filters")
            settle()
            capture("debrid-filters-section")
            // A preferred chip applies at once. Turning the last one off falls back to every option, as today.
            val repo = com.nuvio.app.features.debrid.DebridSettingsRepository
            val before = repo.uiState.value.streamPreferences.preferredResolutions
            onNodeWithTag("debrid_chip_resolutions_preferred_P2160").performClick()
            settle()
            assertEquals(before - com.nuvio.app.features.debrid.DebridStreamResolution.P2160, repo.uiState.value.streamPreferences.preferredResolutions)
            onNodeWithTag("settings_page_list").performScrollToNode(hasTestTag("debrid_more_filters"))
            settle()
            onNodeWithTag("debrid_more_filters").performClick()
            assertTrue(openedFilters)
        }
    }

    @Test fun debridWithoutAnAccountHidesResultsAndFilters() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        show { DesktopDebridSettingsPage(eyebrow = "Services", topInset = 64.dp, scrollToTopRequests = emptyFlow(), onOpenFilters = {}) }
        assertEquals(1, count("settings_section_accounts"))
        assertEquals(0, count("settings_section_results"))
        assertEquals(0, count("settings_section_filters"))
        capture("debrid-no-account")
    }

    @Test fun debridFiltersSubPageSwitchesKindsAndClears() = runDesktopComposeUiTest(width = 1360, height = 950) {
        requireIsolatedStorage()
        withDebridAccounts {
            var back = false
            show { com.nuvio.app.features.settings.desktop.DesktopDebridFiltersSettingsPage(topInset = 64.dp, scrollToTopRequests = emptyFlow(), onBack = { back = true }) }
            capture("debrid-filters-preferred")
            val repo = com.nuvio.app.features.debrid.DebridSettingsRepository
            onNodeWithTag("debrid_filter_mode_Excluded").performClick()
            settle()
            onNodeWithTag("debrid_chip_resolutions_excluded_P480").performClick()
            onNodeWithTag("debrid_chip_encodes_excluded_AV1").performClick()
            settle()
            assertEquals(listOf(com.nuvio.app.features.debrid.DebridStreamResolution.P480), repo.uiState.value.streamPreferences.excludedResolutions)
            assertEquals(1, count("debrid_filter_release_groups"))
            capture("debrid-filters-excluded")
            // Languages collapse to the common ones until Show all.
            assertEquals(0, count("debrid_chip_languages_excluded_AF"))
            onNodeWithTag("settings_page_list").performScrollToNode(hasTestTag("debrid_filter_languages_more"))
            onNodeWithTag("debrid_filter_languages_more").performClick()
            settle()
            assertEquals(1, count("debrid_chip_languages_excluded_AF"))
            onNodeWithTag("settings_page_list").performScrollToNode(hasTestTag("debrid_filters_clear_all"))
            settle()
            onNodeWithTag("debrid_filters_clear_all").performClick()
            settle()
            assertTrue(repo.uiState.value.streamPreferences.excludedResolutions.isEmpty())
            assertTrue(repo.uiState.value.streamPreferences.excludedEncodes.isEmpty())
            assertFalse(back)
        }
    }

    /** Changing TMDB language or a "Use TMDB for" group rebuilds Details instead of reusing an English copy. */
    @Test fun tmdbLanguageAndGroupChangesDropCachedDetails() {
        requireIsolatedStorage()
        val before = TmdbSettingsRepository.snapshot()
        val meta = com.nuvio.app.features.details.MetaDetails("tt0055928", "movie", "Dr. No")
        try {
            MetaDetailsRepository.showCachedForTest(meta)
            TmdbSettingsRepository.setLanguage(if (before.language == "ru") "lt" else "ru")
            assertFalse(MetaDetailsRepository.isCachedForTest("movie", "tt0055928"))
            assertEquals(meta, MetaDetailsRepository.uiState.value.meta, "The open page keeps its title while it reloads")

            MetaDetailsRepository.showCachedForTest(meta)
            TmdbSettingsRepository.setUseBasicInfo(!before.useBasicInfo)
            assertFalse(MetaDetailsRepository.isCachedForTest("movie", "tt0055928"))
        } finally {
            TmdbSettingsRepository.setLanguage(before.language)
            TmdbSettingsRepository.setUseBasicInfo(before.useBasicInfo)
            MetaDetailsRepository.clear()
        }
    }
}
