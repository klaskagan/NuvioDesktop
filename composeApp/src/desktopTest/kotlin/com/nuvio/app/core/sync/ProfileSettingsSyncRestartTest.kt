package com.nuvio.app.core.sync

import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.network.ServerCapabilities
import com.nuvio.app.core.network.ServerConfiguration
import com.nuvio.app.core.network.ServerConfigurationRepository
import com.nuvio.app.core.network.SupabaseProvider
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationsStorage
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assume.assumeTrue
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-190: a setting changed just before quitting came back at the next start, because the
 * start's pull applied the account's older copy over it. Runs the real settings store and sync
 * against an account server on this computer. A quit before the push is a change without the
 * observer that sends it; the next start is a reload from the store followed by a pull.
 */
class ProfileSettingsSyncRestartTest {

    private val auth get() = authState()
    private lateinit var server: HttpServer

    @Volatile
    private var account: JsonElement? = null

    @Volatile
    private var refusePushes = false

    @Volatile
    private var beforePullReply: () -> Unit = {}

    @BeforeTest
    fun setUp() {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        val homeRoot = System.getProperty("nuvio.test.homeRoot")
        assumeTrue(!homeRoot.isNullOrBlank() && DesktopStorage.rootDir.toString().startsWith(homeRoot))
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/rest/v1/rpc/sync_pull_profile_settings_blob") { exchange ->
                beforePullReply()
                exchange.reply(200, account?.let { """[{"profile_id":1,"settings_json":$it}]""" } ?: "[]")
            }
            createContext("/rest/v1/rpc/sync_push_profile_settings_blob") { exchange ->
                val body = exchange.requestBody.readBytes().decodeToString()
                if (refusePushes) {
                    exchange.reply(400, """{"message":"refused"}""")
                } else {
                    account = Json.parseToJsonElement(body).jsonObject.getValue("p_settings_json")
                    exchange.reply(200, "null")
                }
            }
            start()
        }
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
        auth.value = AuthState.Authenticated(userId = "fixture-user", email = null, isAnonymous = false)
        ProfileSettingsSyncBaseStorage.removeProfile(1)
        PlayerSettingsRepository.setShowLoadingOverlay(true)
        PlayerSettingsRepository.setSkipIntroEnabled(true)
    }

    @AfterTest
    fun tearDown() {
        if (!::server.isInitialized) return
        server.stop(0)
        ProfileSettingsSyncBaseStorage.removeProfile(1)
        auth.value = AuthState.Loading
        ServerConfigurationRepository.useOfficial()
        runBlocking { SupabaseProvider.reset() }
    }

    @Test
    fun a_setting_changed_just_before_quitting_survives_the_next_start_and_reaches_the_account() {
        push()
        PlayerSettingsRepository.setShowLoadingOverlay(false)

        startAgain()

        assertFalse(PlayerSettingsRepository.uiState.value.showLoadingOverlay)
        assertEquals(false, accountSetting("show_loading_overlay"))
    }

    @Test
    fun a_setting_changed_on_another_device_meanwhile_is_taken_over_too() {
        push()
        PlayerSettingsRepository.setShowLoadingOverlay(false)
        changeOnAnotherDevice("skip_intro_enabled", false)

        startAgain()

        assertFalse(PlayerSettingsRepository.uiState.value.showLoadingOverlay)
        assertFalse(PlayerSettingsRepository.uiState.value.skipIntroEnabled)
        assertEquals(false, accountSetting("show_loading_overlay"))
        assertEquals(false, accountSetting("skip_intro_enabled"))
    }

    @Test
    fun without_a_change_here_the_other_devices_change_is_applied() {
        push()
        changeOnAnotherDevice("show_loading_overlay", false)

        startAgain()

        assertFalse(PlayerSettingsRepository.uiState.value.showLoadingOverlay)
    }

    @Test
    fun a_change_that_could_not_be_sent_at_the_start_is_kept_for_the_following_one() {
        push()
        PlayerSettingsRepository.setShowLoadingOverlay(false)

        refusePushes = true
        startAgain()
        assertFalse(PlayerSettingsRepository.uiState.value.showLoadingOverlay)
        assertNotEquals(false, accountSetting("show_loading_overlay"), "setup: the account took the change")

        refusePushes = false
        startAgain()
        assertFalse(PlayerSettingsRepository.uiState.value.showLoadingOverlay)
        assertEquals(false, accountSetting("show_loading_overlay"))
    }

    @Test
    fun a_change_reaches_an_account_that_had_no_settings_yet() {
        startAgain()
        assertNull(account, "nothing changed, so nothing is sent")
        PlayerSettingsRepository.setShowLoadingOverlay(false)

        startAgain()

        assertFalse(PlayerSettingsRepository.uiState.value.showLoadingOverlay)
        assertEquals(false, accountSetting("show_loading_overlay"))
    }

    @Test
    fun a_setting_only_a_newer_version_knows_stays_on_the_account() {
        push()
        PlayerSettingsRepository.setShowLoadingOverlay(false)
        changeOnAnotherDevice("setting_of_a_newer_version", true)

        startAgain()

        assertEquals(false, accountSetting("show_loading_overlay"))
        assertEquals(true, accountSetting("setting_of_a_newer_version"))
    }

    @Test
    fun a_lost_notifications_store_does_not_turn_the_accounts_alerts_off() {
        EpisodeReleaseNotificationsStorage.savePayload("""{"enabled":true}""")
        push()
        assertEquals(true, accountAlerts(), "setup: the alerts switch was not sent")
        DesktopStorage.store("nuvio_episode_release_notifications").remove("episode_release_notifications_1")

        startAgain()

        assertEquals(true, accountAlerts())
    }

    @Test
    fun another_profile_picked_while_the_account_answers_is_left_alone() {
        push()
        PlayerSettingsRepository.setShowLoadingOverlay(false)
        val before = account
        val index = ProfileRepository::class.java.getDeclaredField("activeProfileIndex").apply { isAccessible = true }
        beforePullReply = { index.setInt(ProfileRepository, 2) }
        try {
            startAgain()
            assertEquals(before, account, "nothing may be sent for a profile that is no longer active")
        } finally {
            beforePullReply = {}
            index.setInt(ProfileRepository, 1)
        }

        startAgain()
        assertEquals(false, accountSetting("show_loading_overlay"))
    }

    @Test
    fun another_accounts_last_sync_is_not_used() {
        push()
        PlayerSettingsRepository.setShowLoadingOverlay(false)
        auth.value = AuthState.Authenticated(userId = "another-user", email = null, isAnonymous = false)

        startAgain()

        assertTrue(PlayerSettingsRepository.uiState.value.showLoadingOverlay)
    }

    private fun push() = runBlocking {
        withTimeout(30_000) { assertTrue(ProfileSettingsSync.pushCurrentProfileToRemote(), "setup: the push failed") }
    }

    private fun startAgain() {
        DesktopStorage.flush()
        PlayerSettingsRepository.onProfileChanged()
        runBlocking { withTimeout(30_000) { ProfileSettingsSync.pull(1) } }
    }

    private fun changeOnAnotherDevice(key: String, value: Boolean) {
        val blob = checkNotNull(account).jsonObject
        val features = blob.getValue("features").jsonObject
        val player = JsonObject(features.getValue("player_settings").jsonObject + (key to encodeSyncBoolean(value)))
        account = JsonObject(blob + ("features" to JsonObject(features + ("player_settings" to player))))
    }

    private fun accountSetting(key: String): Boolean? =
        checkNotNull(account).jsonObject.getValue("features").jsonObject.getValue("player_settings").jsonObject.decodeSyncBoolean(key)

    private fun accountAlerts(): Boolean? =
        checkNotNull(account).jsonObject.getValue("features").jsonObject.getValue("notifications_settings").jsonObject
            .getValue("episode_release_alerts_enabled").jsonPrimitive.booleanOrNull

    private fun HttpExchange.reply(status: Int, body: String) {
        val bytes = body.encodeToByteArray()
        responseHeaders.add("Content-Type", "application/json")
        sendResponseHeaders(status, bytes.size.toLong())
        responseBody.use { it.write(bytes) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun authState(): MutableStateFlow<AuthState> =
        AuthRepository::class.java.getDeclaredField("_state")
            .apply { isAccessible = true }
            .get(AuthRepository) as MutableStateFlow<AuthState>
}
