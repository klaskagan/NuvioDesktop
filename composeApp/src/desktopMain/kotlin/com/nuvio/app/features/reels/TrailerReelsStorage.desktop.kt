package com.nuvio.app.features.reels

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey

internal actual object TrailerReelsStorage {
    private val store = DesktopStorage.store("nuvio_trailer_reels")

    actual fun load(profileId: Int, key: String): String? = store.getString(ProfileScopedKey.of(key, profileId))

    actual fun save(profileId: Int, key: String, payload: String) {
        store.putString(ProfileScopedKey.of(key, profileId), payload)
    }
}
