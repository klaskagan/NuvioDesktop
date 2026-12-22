package com.nuvio.app.features.reels

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey
import com.nuvio.app.core.storage.desktopStoreSavedKeys

internal actual object TrailerReelsStorage {
    private const val storeName = "nuvio_trailer_reels"
    private val store = DesktopStorage.store(storeName)

    actual fun load(profileId: Int, key: String): String? = store.getString(ProfileScopedKey.of(key, profileId))

    actual fun save(profileId: Int, key: String, payload: String) {
        store.putString(ProfileScopedKey.of(key, profileId), payload)
    }

    /** Profile delete: removes what is saved for [profileId] (every key ends in its index). */
    fun removeProfile(profileId: Int) {
        val suffix = ProfileScopedKey.of("", profileId)
        store.removeAll(desktopStoreSavedKeys(storeName).filter { it.endsWith(suffix) })
    }
}
