package com.nuvio.app.features.profiles

import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.plugins.PluginStorage
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-155: deleting a profile removes what it stored on this computer (tracker sign-ins,
 * provider keys, plugin code, cached stream links, its downloads list), and a new profile that
 * reuses the index starts clean. Runs the local (not signed-in) account path with fixture values
 * in the isolated test home; no request is made.
 */
class ProfileDeleteLocalDataTest {

    private val auth get() = stateFlowOf<AuthState>(AuthRepository, "_state")
    private val profiles get() = stateFlowOf<ProfileState>(ProfileRepository, "_state")
    private val profileStore get() = DesktopStorage.store("nuvio_profiles")
    private var savedProfileList: String? = null

    @BeforeTest
    fun setUp() {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        val homeRoot = System.getProperty("nuvio.test.homeRoot")
        assumeTrue(!homeRoot.isNullOrBlank() && DesktopStorage.rootDir.toString().startsWith(homeRoot))
        savedProfileList = profileStore.getString("profiles")
        auth.value = AuthState.Authenticated(userId = "fixture-local-user", email = null, isAnonymous = true)
    }

    @AfterTest
    fun tearDown() {
        if (System.getProperty("nuvio.test.isolatedHome") != "true") return
        (1..2).forEach { profileId -> seededKeys(profileId).forEach { (store, key) -> DesktopStorage.store(store).remove(key) } }
        GlobalKeys.forEach { (store, key) -> DesktopStorage.store(store).remove(key) }
        profileStore.putString("profiles", savedProfileList)
        profiles.value = ProfileState()
        auth.value = AuthState.Loading
    }

    @Test
    fun deleting_a_profile_removes_its_stored_sign_ins_keys_and_lists() {
        val owner = NuvioProfile(profileIndex = 1, name = "Owner")
        val deleted = NuvioProfile(profileIndex = 2, name = "Deleted")
        profiles.value = ProfileState(profiles = listOf(owner, deleted), activeProfile = owner, isLoaded = true)
        seed(1)
        seed(2)
        GlobalKeys.forEach { (store, key) -> DesktopStorage.store(store).putString(key, "fixture-global") }

        runBlocking { withTimeout(30_000) { ProfileRepository.deleteProfile(2) } }

        assertEquals(listOf(1), ProfileRepository.state.value.profiles.map { it.profileIndex })
        seededKeys(2).forEach { (store, key) ->
            assertNull(DesktopStorage.store(store).getString(key), "the deleted profile's $key in $store is still stored")
        }
        seededKeys(1).forEach { (store, key) ->
            assertEquals(fixtureValue(1), DesktopStorage.store(store).getString(key), "the remaining profile's $key in $store was removed")
        }
        GlobalKeys.forEach { (store, key) ->
            assertEquals("fixture-global", DesktopStorage.store(store).getString(key), "the shared $key in $store was removed")
        }
    }

    @Test
    fun a_new_profile_does_not_inherit_what_an_earlier_deleted_profile_left_in_its_slot() {
        val owner = NuvioProfile(profileIndex = 1, name = "Owner")
        profiles.value = ProfileState(profiles = listOf(owner), activeProfile = owner, isLoaded = true)
        // Left behind by a profile deleted before the fix.
        seed(2)

        runBlocking { withTimeout(30_000) { ProfileRepository.createProfile(name = "New", avatarColorHex = "#FFFFFF") } }

        assertTrue(ProfileRepository.state.value.profiles.any { it.profileIndex == 2 && it.name == "New" }, "setup: the new profile did not take index 2")
        seededKeys(2).forEach { (store, key) ->
            assertNull(DesktopStorage.store(store).getString(key), "the new profile inherits $key in $store")
        }
    }

    @Test
    fun scraper_code_saved_just_before_the_delete_is_removed_too() {
        val plugins = DesktopStorage.store("nuvio_plugins")
        val key = "scraper_code_2_0123abcd"
        DesktopStorage.flush()
        // Store saves run on one background writer: keep it busy so the new key is not on disk yet.
        val release = holdStoreWriter()
        try {
            plugins.putString(key, fixtureValue(2))
            PluginStorage.removeProfile(2)
        } finally {
            release()
        }
        assertNull(plugins.getString(key), "scraper code saved just before the delete is still stored")
    }

    /** Keeps the stores' background writer busy until the returned function is called. */
    private fun holdStoreWriter(): () -> Unit {
        val saver = DesktopStorage::class.java.getDeclaredField("saver\$delegate")
            .apply { isAccessible = true }
            .get(DesktopStorage)
            .let { (it as Lazy<*>).value as ExecutorService }
        val busy = CountDownLatch(1)
        val done = CountDownLatch(1)
        saver.execute {
            busy.countDown()
            done.await()
        }
        busy.await()
        return { done.countDown() }
    }

    private fun seed(profileId: Int) {
        seededKeys(profileId).forEach { (store, key) -> DesktopStorage.store(store).putString(key, fixtureValue(profileId)) }
    }

    private fun fixtureValue(profileId: Int) = "fixture-value-profile-$profileId"

    private fun seededKeys(profileId: Int): List<Pair<String, String>> = listOf(
        "nuvio_trakt_auth" to "trakt_auth_payload_$profileId",
        "nuvio_simkl_auth" to "simkl_access_token_$profileId",
        "nuvio_simkl_auth" to "simkl_auth_metadata_$profileId",
        "nuvio_wetrakr_auth" to "wetrakr_auth_payload_$profileId",
        "nuvio_mdblist_auth" to "mdblist_auth_payload_$profileId",
        "nuvio_debrid_settings" to "debrid_torbox_api_key_$profileId",
        "nuvio_debrid_settings" to "debrid_real_debrid_api_key_$profileId",
        "nuvio_debrid_settings" to "debrid_pending_device_authorization_torbox_$profileId",
        "nuvio_debrid_settings" to "debrid_enabled_$profileId",
        "nuvio_tmdb_settings" to "tmdb_api_key_$profileId",
        "nuvio_tmdb_settings" to "tmdb_language_$profileId",
        "nuvio_mdblist_settings" to "mdblist_api_key_$profileId",
        "nuvio_mdblist_settings" to "mdblist_enabled_$profileId",
        "nuvio_kinopoisk" to "kinopoisk_api_key_$profileId",
        "nuvio_player_settings" to "introdb_api_key_$profileId",
        "nuvio_player_settings" to "desktop_night_mode_enabled_$profileId",
        "nuvio_player_settings" to "playback_brightness_$profileId",
        "nuvio_player_settings" to "use_legacy_player_layout_$profileId",
        "nuvio_player_settings" to "intro_submit_enabled_$profileId",
        "nuvio_player_settings" to "stream_auto_play_mode_$profileId",
        "nuvio_plugins" to "plugins_state_$profileId",
        "nuvio_plugins" to "scraper_code_${profileId}_0123abcd",
        "nuvio_stream_link_cache" to "stream_link_12345_$profileId",
        "nuvio_downloads" to "downloads_$profileId",
    )

    @Suppress("UNCHECKED_CAST")
    private fun <T> stateFlowOf(owner: Any, name: String): MutableStateFlow<T> {
        val field = owner::class.java.getDeclaredField(name)
        field.isAccessible = true
        return field.get(owner) as MutableStateFlow<T>
    }

    private companion object {
        /** Keys shared by every profile: a profile delete keeps them. */
        val GlobalKeys = listOf(
            "nuvio_plugins" to "settings_fixture_scraper_2",
            "nuvio_player_settings" to "pending_external_playback",
        )
    }
}
