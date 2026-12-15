package com.nuvio.app.features.streams

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey
import com.nuvio.app.core.storage.desktopStoreSavedKeys

internal actual object StreamLinkCacheStorage {
    private const val storeName = "nuvio_stream_link_cache"
    private val store = DesktopStorage.store(storeName)

    actual fun loadEntry(hashedKey: String): String? =
        store.getString(ProfileScopedKey.of(hashedKey))

    actual fun saveEntry(hashedKey: String, payload: String) {
        store.putString(ProfileScopedKey.of(hashedKey), payload)
    }

    actual fun removeEntry(hashedKey: String) {
        store.remove(ProfileScopedKey.of(hashedKey))
    }

    /** Profile delete: removes the links cached for [profileId] (every key ends in its index). */
    fun removeProfile(profileId: Int) {
        val suffix = ProfileScopedKey.of("", profileId)
        store.removeAll(desktopStoreSavedKeys(storeName).filter { it.endsWith(suffix) })
    }
}
