package com.nuvio.app.features.streams

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey
import com.nuvio.app.core.storage.desktopStoreSavedKeys

internal actual object BingeGroupCacheStorage {
    private const val storeName = "nuvio_binge_group_cache"
    private val store = DesktopStorage.store(storeName)

    actual fun load(hashedKey: String): String? =
        store.getString(ProfileScopedKey.of(hashedKey))

    actual fun save(hashedKey: String, value: String) {
        store.putString(ProfileScopedKey.of(hashedKey), value)
    }

    actual fun remove(hashedKey: String) {
        store.remove(ProfileScopedKey.of(hashedKey))
    }

    /** Profile delete: removes what is saved for [profileId] (every key ends in its index). */
    fun removeProfile(profileId: Int) {
        val suffix = ProfileScopedKey.of("", profileId)
        store.removeAll(desktopStoreSavedKeys(storeName).filter { it.endsWith(suffix) })
    }
}
