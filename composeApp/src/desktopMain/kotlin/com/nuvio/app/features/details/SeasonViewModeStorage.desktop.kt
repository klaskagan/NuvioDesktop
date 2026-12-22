package com.nuvio.app.features.details

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey

internal actual object SeasonViewModeStorage {
    private val store = DesktopStorage.store("nuvio_season_view_mode")

    actual fun load(): SeasonViewMode? =
        SeasonViewMode.parse(store.getString(ProfileScopedKey.of("season_view_mode")))

    actual fun save(mode: SeasonViewMode) {
        store.putString(ProfileScopedKey.of("season_view_mode"), SeasonViewMode.persist(mode))
    }

    /** Profile delete: removes every key this store keeps for [profileId]. */
    fun removeProfile(profileId: Int) {
        store.remove(ProfileScopedKey.of("season_view_mode", profileId))
    }
}
