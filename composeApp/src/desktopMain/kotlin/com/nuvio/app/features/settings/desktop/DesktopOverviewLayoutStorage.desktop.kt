package com.nuvio.app.features.settings.desktop

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey

internal actual object DesktopOverviewLayoutStorage {
    private val store = DesktopStorage.store("nuvio_settings_overview")

    actual fun loadPayload(profileId: Int): String? =
        store.getString(ProfileScopedKey.of("settings_overview_layout", profileId))

    actual fun savePayload(payload: String, profileId: Int) {
        store.putString(ProfileScopedKey.of("settings_overview_layout", profileId), payload)
    }

    /** Profile delete: removes every key this store keeps for [profileId]. */
    fun removeProfile(profileId: Int) {
        store.remove(ProfileScopedKey.of("settings_overview_layout", profileId))
    }
}
