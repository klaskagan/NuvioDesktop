package com.nuvio.app.features.profiles

import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.network.ServerCapabilities
import com.nuvio.app.core.network.ServerConfiguration
import com.nuvio.app.core.network.ServerConfigurationRepository
import com.nuvio.app.core.network.SupabaseProvider
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.junit.Assume.assumeTrue
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-202: another device deletes the profile in use here. The account's next answer moved this
 * device to the first remaining profile, but kept the deleted profile's library and settings in memory,
 * where the next change saved them as the remaining profile's. Account server on this computer.
 */
class ProfileDeletedElsewhereTest {
    private val auth get() = stateFlowOf<AuthState>(AuthRepository)
    private val profiles get() = stateFlowOf<ProfileState>(ProfileRepository)
    private val owner = NuvioProfile(profileIndex = 1, name = "Owner")
    private val deleted = NuvioProfile(profileIndex = 2, name = "Deleted")
    private lateinit var server: HttpServer

    @Volatile
    private var accountProfiles = listOf(owner)

    @BeforeTest
    fun setUp() {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/rest/v1/rpc/sync_pull_profiles") { exchange ->
                val body = Json.encodeToString(accountProfiles).encodeToByteArray()
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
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
        profiles.value = ProfileState(profiles = listOf(owner, deleted), activeProfile = owner, isLoaded = true)
    }

    @AfterTest
    fun tearDown() {
        if (!::server.isInitialized) return
        DesktopStorage.store("nuvio_library").remove("library_2")
        (1..2).forEach { DesktopStorage.store("nuvio_tmdb_settings").remove("tmdb_api_key_$it") }
        runBlocking { ProfileRepository.switchToProfile(1) }
        server.stop(0)
        profiles.value = ProfileState()
        auth.value = AuthState.Loading
        ServerConfigurationRepository.useOfficial()
        runBlocking { SupabaseProvider.reset() }
    }

    @Test
    fun the_remaining_profile_opens_with_its_own_data() {
        DesktopStorage.store("nuvio_library").putString(
            "library_2",
            """{"items":[{"id":"tt0202","type":"movie","name":"Fixture film","savedAtEpochMs":1}]}""",
        )
        runBlocking {
            withTimeout(60_000) {
                ProfileRepository.switchToProfile(1)
                TmdbSettingsRepository.setApiKey("fixture-tmdb-1")
                ProfileRepository.switchToProfile(2)
                TmdbSettingsRepository.setApiKey("fixture-tmdb-2")
                assertTrue(LibraryRepository.isSaved("tt0202", "movie"), "setup: the library was not loaded")

                ProfileRepository.pullProfiles()
            }
        }

        assertEquals(1, ProfileRepository.activeProfileId)
        assertTrue(ProfileRepository.state.value.activeProfileNotChosen, "nobody chose the remaining profile")
        assertEquals("fixture-tmdb-1", TmdbSettingsRepository.snapshot().apiKey, "the deleted profile's key is still in use")
        assertFalse(LibraryRepository.isSaved("tt0202", "movie"), "the remaining profile shows the deleted profile's library")
    }

    /** The first answer after a sign-in finds no profile in use: the picker still has to ask. */
    @Test
    fun a_first_answer_does_not_open_a_profile() {
        profiles.value = ProfileState()

        runBlocking { withTimeout(30_000) { ProfileRepository.pullProfiles() } }

        assertEquals(listOf("Owner"), ProfileRepository.state.value.profiles.map { it.name })
        assertFalse(ProfileRepository.state.value.hasEverSelectedProfile, "a profile was opened without a choice")
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> stateFlowOf(owner: Any): MutableStateFlow<T> =
        owner.javaClass.getDeclaredField("_state").apply { isAccessible = true }.get(owner) as MutableStateFlow<T>
}
