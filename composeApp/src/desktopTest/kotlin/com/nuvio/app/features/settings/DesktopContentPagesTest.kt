package com.nuvio.app.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.features.addons.AddonCatalog
import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.AddonResource
import com.nuvio.app.features.addons.AddonsUiState
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.plugins.PluginRepository
import com.nuvio.app.features.plugins.PluginRepositoryItem
import com.nuvio.app.features.plugins.PluginScraper
import com.nuvio.app.features.plugins.PluginsUiState
import com.nuvio.app.features.search.SearchHistoryRepository
import com.nuvio.app.features.servers.ServerConnection
import com.nuvio.app.features.servers.ServerFailure
import com.nuvio.app.features.servers.ServerLibrary
import com.nuvio.app.features.servers.ServerMediaKind
import com.nuvio.app.features.servers.ServerRepository
import com.nuvio.app.features.servers.ServersUiState
import com.nuvio.app.features.settings.desktop.DesktopAddonsSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopCatalogsSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopMediaServerSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopMediaServersSettingsPage
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * Settings → Content in the desktop redesign (design doc Pages → Content): Addons, Plugins,
 * Catalogs & discovery, Media servers and a server's sub-page. Repositories are seeded in memory.
 * Writes PNGs to build/reports/settings-content. Run with -I scripts/desktop-ui-tests.init.gradle.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopContentPagesTest {
    private fun requireIsolatedStorage() = assumeTrue(
        "Writes addon and search settings: use scripts/desktop-ui-tests.init.gradle",
        System.getProperty("nuvio.test.isolatedHome") == "true",
    )

    @Suppress("UNCHECKED_CAST")
    private fun <T> uiStateOf(owner: Any): MutableStateFlow<T> =
        owner.javaClass.getDeclaredField("_uiState").apply { isAccessible = true }.get(owner) as MutableStateFlow<T>

    private inline fun <T> withState(owner: Any, value: T, block: () -> Unit) {
        val state = uiStateOf<T>(owner)
        val original = state.value
        try {
            state.value = value
            block()
        } finally {
            state.value = original
        }
    }

    private fun manifest(id: String, name: String, description: String, catalogs: Int, resources: List<String>, configurable: Boolean = false, idPrefixes: List<String> = emptyList()) =
        AddonManifest(
            id = id, name = name, description = description, version = "1.2.0",
            resources = resources.map { AddonResource(it, listOf("movie", "series")) },
            types = listOf("movie", "series"), idPrefixes = idPrefixes,
            catalogs = List(catalogs) { AddonCatalog("movie", "$id-$it", "Catalog $it") },
            behaviorHints = com.nuvio.app.features.addons.AddonBehaviorHints(configurable = configurable),
            transportUrl = "https://$id.example.com/manifest.json",
        )

    private val torrentio = ManagedAddon(
        "https://torrentio.example.com/manifest.json",
        manifest(
            "torrentio", "Torrentio TB",
            "Provides torrent streams from scraped torrent providers. Currently supports YTS, EZTV, RARBG, 1337x, ThePirateBay and more. To configure providers and debrid support visit the configure page.",
            catalogs = 3, resources = listOf("stream", "meta"), configurable = true, idPrefixes = listOf("tt", "kitsu"),
        ),
    )
    private val cinemeta = ManagedAddon(
        "https://cinemeta.example.com/manifest.json",
        manifest("cinemeta", "Cinemeta", "The official addon for movie and series catalogs and metadata.", catalogs = 6, resources = listOf("catalog", "meta")),
    )
    private val subdl = ManagedAddon(
        "https://subdl.example.com/manifest.json",
        manifest("subdl", "SubDL", "Subtitles from subdl.com.", catalogs = 0, resources = listOf("subtitles")),
        enabled = false,
    )
    private val broken = ManagedAddon("https://gone.example.com/manifest.json", errorMessage = "Couldn’t load the manifest")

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
        val directory = File("build/reports/settings-content").apply { mkdirs() }
        onAllNodes(isRoot()).fetchSemanticsNodes().indices.forEach { i ->
            val suffix = if (i == 0) "" else "-dialog$i"
            ImageIO.write(onAllNodes(isRoot())[i].captureToImage().toAwtImage(), "png", File(directory, "$name$suffix.png"))
        }
    }

    private fun SkikoComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    @Test fun addonsShowBadgesExpandReorderAndConfirmRemoval() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        AddonRepository.initialize()
        withState(AddonRepository, AddonsUiState(addons = listOf(torrentio, cinemeta, subdl, broken))) {
            show { DesktopAddonsSettingsPage(eyebrow = "Content", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
            // Overview counts: 4 addons, 2 active, 9 catalogs from enabled addons.
            onNodeWithTag("addons_overview").assertExists()
            onNodeWithText("9").assertExists()
            onNodeWithText("Unavailable").assertExists()
            onNodeWithText("Disabled").assertExists()
            onNodeWithText("2 id rules").assertExists()
            // Configure only where the manifest is configurable.
            assertEquals(1, count("addon_configure_0"))
            assertEquals(0, count("addon_configure_1"))
            capture("addons-1360")

            // A click expands the row to its types and resources.
            onNodeWithTag("addon_row_0").performClick()
            settle()
            onNodeWithText("Movie / Series · stream, meta").assertExists()
            capture("addons-expanded")

            // Option+↓ moves the focused row down.
            onNodeWithTag("addon_row_0").performSemanticsAction(SemanticsActions.RequestFocus)
            onNodeWithTag("addon_row_0").performKeyInput { withKeyDown(Key.AltLeft) { pressKey(Key.DirectionDown) } }
            settle()
            assertEquals(listOf(cinemeta.manifestUrl, torrentio.manifestUrl), AddonRepository.uiState.value.addons.take(2).map { it.manifestUrl })

            // The toggle flips without expanding the row.
            onNodeWithTag("settings_page_list").performScrollToKey("section_installed")
            settle()
            onNodeWithTag("addon_toggle_2").performClick()
            settle()
            assertEquals(true, AddonRepository.uiState.value.addons.first { it.manifestUrl == subdl.manifestUrl }.enabled)

            // Remove asks first.
            onNodeWithTag("addon_remove_1").performClick()
            settle()
            onNodeWithText("Delete addon?").assertExists()
            capture("addons-remove-confirm")
        }
    }

    @Test fun addonsInstallWithoutUrlSaysSoAndEmptyListShowsTile() = runDesktopComposeUiTest(width = 1100, height = 850) {
        requireIsolatedStorage()
        AddonRepository.initialize()
        withState(AddonRepository, AddonsUiState(addons = emptyList())) {
            show { DesktopAddonsSettingsPage(eyebrow = "Content", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
            assertEquals(1, count("addons_empty"))
            onNodeWithTag("addons_install").performClick()
            settle()
            assertEquals(1, count("addons_form_message"))
            onNodeWithText("Enter an addon URL.").assertExists()
            capture("addons-empty-1100")
        }
    }

    @Test fun longAddonListScrollsWithTheWheel() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        AddonRepository.initialize()
        val many = List(14) { i -> cinemeta.copy(manifestUrl = "https://a$i.example.com/manifest.json", userSetName = "Addon $i") }
        withState(AddonRepository, AddonsUiState(addons = many)) {
            show { DesktopAddonsSettingsPage(eyebrow = "Content", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
            // Rows compose inside the wheel's scroll handling: strings must already be resolved.
            repeat(6) {
                onNodeWithTag("settings_page_list").performMouseInput { scroll(6f) }
                settle()
            }
            onNodeWithText("Addon 13").assertExists()
        }
    }

    @Test fun pluginsShowRepositoriesAndProviders() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        PluginRepository.initialize()
        val repo = PluginRepositoryItem("https://plugins.example.com/manifest.json", "Nuvio Plugins", version = "2.0", scraperCount = 2)
        val vidsrc = PluginScraper(
            id = "vidsrc", repositoryUrl = repo.manifestUrl, name = "VidSrc", description = "Streams from VidSrc.", version = "1.0.3",
            filename = "vidsrc.js", supportedTypes = listOf("movie", "tv"), enabled = true, manifestEnabled = true, code = "",
        )
        val showbox = vidsrc.copy(id = "showbox", name = "Showbox", description = "", enabled = false, manifestEnabled = false)
        withState(PluginRepository, PluginsUiState(repositories = listOf(repo), scrapers = listOf(vidsrc, showbox))) {
            show { DesktopPluginsSettingsPage(eyebrow = "Content", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
            assertEquals(1, count("plugin_repo_0"))
            // The repository row, and each provider names its repository above its own name.
            assertEquals(3, onAllNodesWithText("Nuvio Plugins").fetchSemanticsNodes().size)
            onNodeWithText("Disabled by repo").assertExists()
            onNodeWithText("No description").assertExists()
            assertEquals(1, count("plugin_provider_test_0"))
            capture("plugins-1360")
            onNodeWithTag("plugins_install").performClick()
            settle()
            onNodeWithText("Enter a plugin repository URL.").assertExists()
        }
    }

    @Test fun catalogsTogglesSearchAndOpensCollections() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        var opened = 0
        var created = 0
        show {
            DesktopCatalogsSettingsPage(
                eyebrow = "Content", topInset = 64.dp, scrollToTopRequests = emptyFlow(),
                onCollectionsClick = { opened++ }, onNewCollectionClick = { created++ },
            )
        }
        capture("catalogs-1360")
        val before = SearchHistoryRepository.enabled.value
        onNodeWithTag("catalogs_recent_searches").performClick()
        settle()
        assertNotEquals(before, SearchHistoryRepository.enabled.value)
        onNodeWithTag("catalogs_recent_searches").performClick()
        onNodeWithTag("catalogs_your_collections").performClick()
        onNodeWithTag("catalogs_new_collection").performClick()
        settle()
        assertEquals(1, opened)
        assertEquals(1, created)
    }

    @Test fun mediaServersListProvidersAndOpenAServer() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        ServerRepository.ensureLoaded()
        withState(ServerRepository, ServersUiState()) {
            var opened = 0
            show { DesktopMediaServersSettingsPage(eyebrow = "Content", topInset = 64.dp, scrollToTopRequests = emptyFlow(), onServerClick = { opened++ }) }
            assertEquals(1, count("servers_empty"))
            listOf("jellyfin", "emby", "plex", "silo").forEach { assertEquals(1, count("server_add_button_$it")) }
            capture("servers-empty-1360")
        }
    }

    @Test fun mediaServerPageShowsServerLibrariesAndDanger() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        ServerRepository.ensureLoaded()
        val plex = ServerConnection(
            id = "plex-1", providerId = "plex", name = "Living room Plex", address = "https://10.0.0.4:32400",
            remoteServerId = "s", remoteUserId = "u", userName = "viktoras", credentialRef = "none",
            libraries = listOf(
                ServerLibrary("1", "Films", ServerMediaKind.MOVIE),
                ServerLibrary("2", "TV", ServerMediaKind.SERIES),
                ServerLibrary("3", "Kids", ServerMediaKind.MOVIE, selected = false),
            ),
        )
        val jelly = plex.copy(id = "jf-1", providerId = "jellyfin", name = "NAS Jellyfin", libraries = emptyList())
        withState(ServerRepository, ServersUiState(connections = listOf(plex, jelly), failures = mapOf("jf-1" to ServerFailure.AUTH_REQUIRED))) {
            var page by androidx.compose.runtime.mutableStateOf("list")
            show {
                if (page == "list") {
                    DesktopMediaServersSettingsPage(eyebrow = "Content", topInset = 64.dp, scrollToTopRequests = emptyFlow(), onServerClick = { page = "server" })
                } else {
                    DesktopMediaServerSettingsPage(topInset = 64.dp, scrollToTopRequests = emptyFlow(), onBack = { page = "list" })
                }
            }
            // The server that needs signing in offers it on its row.
            assertEquals(1, count("server_reauth_1"))
            assertEquals(0, count("server_reauth_0"))
            capture("servers-1360")
            onNodeWithTag("server_row_0").performClick()
            settle()
            onNodeWithText("Living room Plex").assertExists()
            (0..2).forEach { assertEquals(1, count("server_library_$it")) }
            assertEquals(1, count("server_remove"))
            capture("server-page-1360")
            onNodeWithTag("settings_page_list").performScrollToKey("section_danger")
            settle()
            onNodeWithTag("server_remove").performClick()
            settle()
            onNodeWithText("Remove this server?").assertExists()
        }
    }
    /**
     * The design's Sign-in frames: adding Jellyfin (or Emby) or Silo opens a centred dialog, not a
     * bottom sheet. Connect waits for the form, and Cancel closes it with its fade.
     * Plex isn't driven here: its first step asks plex.tv for a code.
     */
    @Test fun serverSignInOpensAsACentredDialog() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        ServerRepository.ensureLoaded()
        withState(ServerRepository, ServersUiState()) {
            show { DesktopMediaServersSettingsPage(eyebrow = "Content", topInset = 64.dp, scrollToTopRequests = emptyFlow(), onServerClick = {}) }
            onNodeWithTag("server_add_button_jellyfin").performClick()
            settle()
            assertEquals(1, count("server_sign_in_dialog"))
            onNodeWithText("Sign in to Jellyfin").assertExists()
            listOf("server_sign_in_address", "server_sign_in_username", "server_sign_in_password").forEach { assertEquals(1, count(it)) }
            onNodeWithTag("server_sign_in_connect").assertIsNotEnabled()
            onNodeWithTag("server_sign_in_address").performTextInput("http://192.168.1.10:8096")
            onNodeWithTag("server_sign_in_username").performTextInput("viktoras")
            settle()
            onNodeWithTag("server_sign_in_connect").assertIsEnabled()
            // The password stays hidden until its eye is clicked.
            onNodeWithTag("server_sign_in_password").performTextInput("secret")
            settle()
            onNodeWithTag("server_sign_in_password").assert(
                androidx.compose.ui.test.SemanticsMatcher.expectValue(
                    androidx.compose.ui.semantics.SemanticsProperties.EditableText,
                    androidx.compose.ui.text.AnnotatedString("••••••"),
                ),
            )
            capture("sign-in-jellyfin-1360")
            onNodeWithTag("server_sign_in_cancel").performClick()
            settle()
            assertEquals(0, count("server_sign_in_dialog"))

            onNodeWithTag("server_add_button_silo").performClick()
            settle()
            assertEquals(1, count("server_sign_in_dialog"))
            onNodeWithText("Sign in to Silo").assertExists()
            onNodeWithTag("server_sign_in_continue").assertIsNotEnabled()
            onNodeWithTag("server_sign_in_address").performTextInput("https://silo.example.com")
            settle()
            onNodeWithTag("server_sign_in_continue").assertIsEnabled()
            capture("sign-in-silo-1360")
            onNodeWithTag("server_sign_in_cancel").performClick()
            settle()
            assertEquals(0, count("server_sign_in_dialog"))
        }
    }
}
