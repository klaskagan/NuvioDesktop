package com.nuvio.app.features.profiles

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.LocalAccountDataCleaner
import com.nuvio.app.features.debrid.DebridProviders
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.debrid.DebridSettingsStorage
import com.nuvio.app.features.gallery.KinopoiskKeyStorage
import com.nuvio.app.features.gallery.KinopoiskSettingsRepository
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
 * NUVIO-BUG-152: debrid and Kinopoisk keys are stored per profile. A profile switch shows and uses
 * the new profile's own keys, and sign-out leaves no key of the signed-out account in memory.
 * Fixture keys only, isolated test home, no request is made.
 */
class ProfileProviderKeysLifetimeTest {

    @BeforeTest
    fun setUp() {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        val homeRoot = System.getProperty("nuvio.test.homeRoot")
        assumeTrue(!homeRoot.isNullOrBlank() && DesktopStorage.rootDir.toString().startsWith(homeRoot))
    }

    @AfterTest
    fun tearDown() {
        if (System.getProperty("nuvio.test.isolatedHome") != "true") return
        switchTo(2)
        DebridSettingsRepository.setTorboxApiKey("")
        KinopoiskSettingsRepository.setApiKey(null)
        switchTo(1)
        DebridSettingsRepository.setTorboxApiKey("")
        KinopoiskSettingsRepository.setApiKey(null)
    }

    @Test
    fun a_profile_switch_uses_the_new_profiles_own_debrid_key() {
        switchTo(1)
        DebridSettingsRepository.setTorboxApiKey(ProfileOneDebridKey)
        switchTo(2)
        assertTrue(DebridSettingsStorage.loadProviderApiKey(DebridProviders.TORBOX_ID).isNullOrBlank(), "setup: profile 2 has a stored key")
        assertEquals("", DebridSettingsRepository.snapshot().apiKeyFor(DebridProviders.TORBOX_ID), "profile 2 uses profile 1's debrid key")

        DebridSettingsRepository.setTorboxApiKey(ProfileTwoDebridKey)
        switchTo(1)
        assertEquals(ProfileOneDebridKey, DebridSettingsRepository.snapshot().apiKeyFor(DebridProviders.TORBOX_ID))
        switchTo(2)
        assertEquals(ProfileTwoDebridKey, DebridSettingsRepository.snapshot().apiKeyFor(DebridProviders.TORBOX_ID))
    }

    @Test
    fun a_profile_switch_uses_the_new_profiles_own_kinopoisk_key() {
        switchTo(1)
        KinopoiskSettingsRepository.setApiKey(ProfileOneKinopoiskKey)
        switchTo(2)
        assertNull(KinopoiskKeyStorage.load(), "setup: profile 2 has a stored key")
        assertNull(KinopoiskSettingsRepository.apiKey.value, "profile 2 uses profile 1's Kinopoisk key")

        KinopoiskSettingsRepository.setApiKey(ProfileTwoKinopoiskKey)
        switchTo(1)
        assertEquals(ProfileOneKinopoiskKey, KinopoiskSettingsRepository.apiKey.value)
        switchTo(2)
        assertEquals(ProfileTwoKinopoiskKey, KinopoiskSettingsRepository.apiKey.value)
    }

    @Test
    fun sign_out_leaves_no_debrid_or_kinopoisk_key_in_memory() {
        switchTo(1)
        DebridSettingsRepository.setTorboxApiKey(ProfileOneDebridKey)
        KinopoiskSettingsRepository.setApiKey(ProfileOneKinopoiskKey)

        LocalAccountDataCleaner.wipe()

        assertTrue(DebridSettingsStorage.loadProviderApiKey(DebridProviders.TORBOX_ID).isNullOrBlank(), "setup: wipe kept the stored debrid key")
        assertNull(KinopoiskKeyStorage.load(), "setup: wipe kept the stored Kinopoisk key")
        assertEquals("", DebridSettingsRepository.snapshot().apiKeyFor(DebridProviders.TORBOX_ID), "the signed-out account's debrid key is still in use")
        assertTrue(DebridSettingsRepository.uiState.value.providerApiKeys.isEmpty(), "the signed-out account's debrid keys are still shown")
        assertNull(KinopoiskSettingsRepository.apiKey.value, "the signed-out account's Kinopoisk key is still in use")
    }

    private fun switchTo(profileIndex: Int) {
        runBlocking { withTimeout(30_000) { ProfileRepository.switchToProfile(profileIndex) } }
        assertEquals(profileIndex, ProfileRepository.activeProfileId)
    }

    private companion object {
        const val ProfileOneDebridKey = "fixture-torbox-profile-one"
        const val ProfileTwoDebridKey = "fixture-torbox-profile-two"
        const val ProfileOneKinopoiskKey = "fixture-kinopoisk-profile-one"
        const val ProfileTwoKinopoiskKey = "fixture-kinopoisk-profile-two"
    }
}
