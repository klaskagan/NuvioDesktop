package com.nuvio.app.features.profiles

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DevStartProfileTest {
    private val niko = NuvioProfile(profileIndex = 1, name = "Niko")
    private val test = NuvioProfile(profileIndex = 3, name = "Test")
    private val locked = NuvioProfile(profileIndex = 4, name = "Kids", pinEnabled = true)
    private val profiles = listOf(niko, test, locked)

    @AfterTest
    fun reset() = DevStartProfile.request(null)

    @Test
    fun `matches a profile by name ignoring case and spaces`() {
        assertEquals(test, matchDevStartProfile(" test ", profiles))
    }

    @Test
    fun `matches a profile by its number`() {
        assertEquals(test, matchDevStartProfile("3", profiles))
    }

    @Test
    fun `unknown profile falls back to the normal startup choice`() {
        DevStartProfile.request("Guest")
        assertNull(DevStartProfile.pick(profiles))
    }

    @Test
    fun `a profile with a PIN is left to the picker`() {
        DevStartProfile.request("Kids")
        assertNull(DevStartProfile.pick(profiles))
    }

    @Test
    fun `no request picks nothing and stays inactive`() {
        DevStartProfile.request("  ")
        assertFalse(DevStartProfile.isActive)
        assertNull(DevStartProfile.pick(profiles))
    }

    @Test
    fun `requested profile is picked`() {
        DevStartProfile.request("Test")
        assertTrue(DevStartProfile.isActive)
        assertEquals(test, DevStartProfile.pick(profiles))
    }
}
