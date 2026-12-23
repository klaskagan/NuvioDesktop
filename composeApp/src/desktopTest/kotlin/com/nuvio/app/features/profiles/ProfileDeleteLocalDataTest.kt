package com.nuvio.app.features.profiles

import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.holdStoreWriter
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.plugins.PluginStorage
import com.nuvio.app.features.reels.TrailerReelsRepository
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.features.trakt.TraktAuthRepository
import com.nuvio.app.features.trakt.TraktAuthStorage
import com.nuvio.app.features.watchprogress.WatchProgressStorage
import com.nuvio.app.testing.BlockedNetwork
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-155 and NUVIO-BUG-177: deleting a profile removes what it stored on this computer
 * (tracker sign-ins, provider keys, library, watched history, progress, addons, settings, caches,
 * its downloads list), and a new profile that reuses the index starts clean. Runs the local (not signed-in) account path with fixture values
 * in the isolated test home; no request leaves this computer.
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
        BlockedNetwork.install()
        savedProfileList = profileStore.getString("profiles")
        auth.value = AuthState.Authenticated(userId = "fixture-local-user", email = null, isAnonymous = true)
    }

    @AfterTest
    fun tearDown() {
        if (System.getProperty("nuvio.test.isolatedHome") != "true") return
        // A test can end on profile 2: the next one starts on profile 1 again.
        if (ProfileRepository.activeProfileId != 1) runBlocking { ProfileRepository.switchToProfile(1) }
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

    /** Older builds keep every profile's progress in one shared file, which the first load moves. */
    @Test
    fun progress_in_the_shared_file_of_older_builds_does_not_move_to_a_new_profile() {
        val shared = DesktopStorage.store("nuvio_watch_progress")
        shared.putString("watch_progress_1", fixtureValue(1))
        shared.putString("watch_progress_2", fixtureValue(2))
        DesktopStorage.flush()

        WatchProgressStorage.removeProfile(2)

        assertNull(WatchProgressStorage.loadPayload(2), "the deleted profile's progress moved to the new profile")
        assertEquals(fixtureValue(1), WatchProgressStorage.loadPayload(1), "the remaining profile lost its progress")
    }

    /** The repositories hold the active profile's data in memory: it must not outlive the profile. */
    @Test
    fun a_new_profile_does_not_inherit_what_the_deleted_active_profile_had_in_memory() {
        val owner = NuvioProfile(profileIndex = 1, name = "Owner")
        val deleted = NuvioProfile(profileIndex = 2, name = "Deleted")
        profiles.value = ProfileState(profiles = listOf(owner, deleted), activeProfile = owner, isLoaded = true)
        DesktopStorage.store("nuvio_library").putString(
            "library_2",
            """{"items":[{"id":"tt0177","type":"movie","name":"Fixture film","savedAtEpochMs":1}]}""",
        )

        runBlocking {
            withTimeout(60_000) {
                ProfileRepository.switchToProfile(2)
                assertTrue(LibraryRepository.isSaved("tt0177", "movie"), "setup: the library was not loaded")
                TrailerReelsRepository.setMuted(true)
                ProfileRepository.deleteProfile(2)
                assertEquals(1, ProfileRepository.activeProfileId)
                ProfileRepository.createProfile(name = "New", avatarColorHex = "#FFFFFF")
                ProfileRepository.switchToProfile(2)
            }
        }

        assertFalse(LibraryRepository.isSaved("tt0177", "movie"), "the new profile shows the deleted profile's library")
        assertFalse(TrailerReelsRepository.muted(), "the new profile has the deleted profile's trailer settings")
    }

    /** NUVIO-BUG-180: deleting the profile in use loads the next one like a manual switch does. */
    @Test
    fun deleting_the_active_profile_shows_the_next_profiles_own_data() {
        val owner = NuvioProfile(profileIndex = 1, name = "Owner")
        val deleted = NuvioProfile(profileIndex = 2, name = "Deleted")
        profiles.value = ProfileState(profiles = listOf(owner, deleted), activeProfile = owner, isLoaded = true)
        val token = { profileId: Int -> """{"accessToken":"fixture-token-$profileId","refreshToken":"fixture-refresh-$profileId"}""" }

        runBlocking {
            withTimeout(60_000) {
                ProfileRepository.switchToProfile(1)
                TmdbSettingsRepository.setApiKey("fixture-tmdb-1")
                TraktAuthStorage.savePayload(1, token(1))
                TraktAuthStorage.savePayload(2, token(2))
                ProfileRepository.switchToProfile(2)
                TmdbSettingsRepository.setApiKey("fixture-tmdb-2")
                assertTrue(TraktAuthRepository.isAuthenticated.value, "setup: profile 2 is not signed in")
                ProfileRepository.deleteProfile(2)
            }
        }

        assertEquals(1, ProfileRepository.activeProfileId)
        assertEquals("fixture-tmdb-1", TmdbSettingsRepository.snapshot().apiKey, "the deleted profile's key is still in use")
        // What a Trakt request of the deleted profile does when it ends only now.
        TraktAuthRepository::class.java.getDeclaredMethod("persist", Int::class.javaPrimitiveType)
            .apply { isAccessible = true }
            .invoke(TraktAuthRepository, 2)
        assertNull(TraktAuthStorage.loadPayload(2), "a sign-in was saved for the deleted profile")
        assertEquals(token(1), TraktAuthStorage.loadPayload(1), "the remaining profile's sign-in changed")
    }

    /** NUVIO-BUG-199: a locked profile stays locked when any profile is renamed or added. */
    @Test
    fun changing_or_adding_a_profile_keeps_the_pins() {
        val locked = NuvioProfile(profileIndex = 1, name = "Locked", pinEnabled = true, updatedAt = "2026-12-23")
        val open = NuvioProfile(profileIndex = 2, name = "Open")
        profiles.value = ProfileState(profiles = listOf(locked, open), activeProfile = open, isLoaded = true)

        runBlocking {
            withTimeout(30_000) {
                ProfileRepository.updateProfile(profileIndex = 2, name = "Renamed", avatarColorHex = open.avatarColorHex)
                ProfileRepository.createProfile(name = "Added", avatarColorHex = open.avatarColorHex)
            }
        }

        val saved = ProfileRepository.state.value.profiles
        assertEquals(listOf("Locked", "Renamed", "Added"), saved.map { it.name })
        assertEquals(listOf(true, false, false), saved.map { it.pinEnabled }, "a PIN was lost or copied")
        assertEquals("2026-12-23", saved.first().updatedAt, "the saved PIN no longer matches its profile")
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
        "nuvio_profile_pin_cache" to "profile_pin_$profileId",
        "nuvio_addons" to "installed_addon_urls_$profileId",
        "nuvio_addons" to "addon_enabled_states_$profileId",
        "nuvio_library" to "library_$profileId",
        "nuvio_watched" to "watched_$profileId",
        "nuvio_watched" to "watched_${profileId}_unreadable",
        "nuvio_watch_progress_$profileId" to "watch_progress_$profileId",
        "nuvio_watch_progress_$profileId" to "watch_progress_${profileId}_moved_from",
        "nuvio_watch_progress" to "watch_progress_$profileId",
        "nuvio_autosync_settings" to "preferred_subtitle_auto_sync_on_start_$profileId",
        "nuvio_autosync_settings" to "auto_sync_aggressive_mode_$profileId",
        "nuvio_autosync_settings" to "auto_sync_tolerance_ms_$profileId",
        "nuvio_binge_group_cache" to "binge_group_12345_$profileId",
        "nuvio_card_depth_style" to "card_depth_style_payload_$profileId",
        "nuvio_collection_mobile_settings" to "collection_mobile_settings_$profileId",
        "nuvio_collections" to "collections_$profileId",
        "nuvio_collections" to "seasonal_seed_version_$profileId",
        "nuvio_collections" to "streaming_seed_version_$profileId",
        "nuvio_collections" to "streaming_addon_urls_$profileId",
        "nuvio_continue_watching_enrichment" to "continue_watching_enrichment_cw_enrichment_cache_nuvio_sync_${profileId}_$profileId",
        "nuvio_continue_watching_preferences" to "continue_watching_preferences_$profileId",
        "nuvio_custom_poster_url" to "custom_poster_url_pattern_$profileId",
        "nuvio_custom_poster_url" to "custom_poster_enabled_screens_$profileId",
        "nuvio_settings_overview" to "settings_overview_layout_$profileId",
        "nuvio_discover_selection" to "discover_catalog_key_$profileId",
        "nuvio_discover_selection" to "search_landscape_posters_$profileId",
        "nuvio_discover_selection" to "search_show_unplayable_$profileId",
        "nuvio_discover_selection" to "search_provider_row_layout_$profileId",
        "nuvio_episode_release_notifications" to "episode_release_notifications_$profileId",
        "episode_shuffle" to "episode_shuffle_$profileId",
        "nuvio_home_catalog_settings" to "home_catalog_settings_$profileId",
        "nuvio_library_display_settings" to "library_display_settings_payload_$profileId",
        "nuvio_meta_screen_settings" to "meta_screen_settings_$profileId",
        "torrent_settings" to "p2p_enabled_$profileId",
        "torrent_settings" to "torrent_profile_$profileId",
        "nuvio_command_palette" to "recent_picks_$profileId",
        "nuvio_player_track_preferences" to "audio_language|tt0177:1:2_$profileId",
        "nuvio_poster_card_style" to "poster_card_style_$profileId",
        "nuvio_search_history" to "search_history_$profileId",
        "nuvio_search_history" to "recent_searches_enabled_$profileId",
        "nuvio_season_view_mode" to "season_view_mode_$profileId",
        "nuvio_stream_badge_settings" to "stream_badge_rules_$profileId",
        "nuvio_stream_badge_settings" to "show_addon_logo_$profileId",
        "nuvio_stream_badge_settings" to "stream_sheet_learned_pick_$profileId",
        "nuvio_theme_settings" to "selected_theme_$profileId",
        "nuvio_theme_settings" to "settings_background_$profileId",
        "nuvio_trailer_reels" to "memory_$profileId",
        "nuvio_trailer_volume" to "trailer_volume_level_$profileId",
        "nuvio_trakt_comments" to "trakt_comments_enabled_$profileId",
        "nuvio_trakt_library" to "trakt_library_$profileId",
        "nuvio_trakt_settings" to "trakt_settings_$profileId",
        "nuvio_trakt_settings" to "pending_watch_progress_source_$profileId",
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
            "nuvio_discover_selection" to "search_streaming_country",
            "nuvio_theme_settings" to "selected_app_language",
        )
    }
}
