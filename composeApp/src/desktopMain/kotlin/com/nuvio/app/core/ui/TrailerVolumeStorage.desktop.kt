package com.nuvio.app.core.ui

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey

internal actual object TrailerVolumeStorage {
    private const val levelKey = "trailer_volume_level"
    private val store = DesktopStorage.store("nuvio_trailer_volume")

    actual fun load(): String? = store.getString(ProfileScopedKey.of(levelKey))

    actual fun save(payload: String) {
        store.putString(ProfileScopedKey.of(levelKey), payload)
    }
}
