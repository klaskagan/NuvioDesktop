package com.nuvio.app.features.profiles

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** NUVIO-BUG-78: a new profile starts on an avatar the existing profiles do not use. */
class DefaultNewProfileAvatarTest {
    private val avatars = listOf("bram", "mila", "otto").map { AvatarCatalogItem(id = it) }
    private fun profile(index: Int, avatarId: String?) =
        NuvioProfile(profileIndex = index, name = "P$index", avatarColorHex = "#000000", avatarId = avatarId)

    @Test fun firstAvatarWhenNoProfilesExist() = assertEquals("bram", defaultNewProfileAvatarId(avatars, emptyList()))

    @Test fun firstAvatarNoProfileUses() =
        assertEquals("otto", defaultNewProfileAvatarId(avatars, listOf(profile(1, "bram"), profile(2, "mila"))))

    @Test fun skipsATakenAvatarInTheMiddle() =
        assertEquals("bram", defaultNewProfileAvatarId(avatars, listOf(profile(1, "mila"), profile(2, null))))

    @Test fun fallsBackToTheFirstWhenAllAreTaken() =
        assertEquals("bram", defaultNewProfileAvatarId(avatars, avatars.mapIndexed { i, a -> profile(i + 1, a.id) }))

    @Test fun noAvatarsMeansNoDefault() = assertNull(defaultNewProfileAvatarId(emptyList(), listOf(profile(1, "bram"))))
}
