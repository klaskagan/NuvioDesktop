package com.nuvio.app.features.collection

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey

internal actual object CollectionStorage {
    private val store = DesktopStorage.store("nuvio_collections")

    actual fun seasonalSeedVersion(): Int = store.getInt(ProfileScopedKey.of("seasonal_seed_version")) ?: 0
    actual fun saveSeasonalSeedVersion(version: Int) { store.putInt(ProfileScopedKey.of("seasonal_seed_version"), version) }

    actual fun streamingSeedVersion(): Int = store.getInt(ProfileScopedKey.of("streaming_seed_version")) ?: 0
    actual fun saveStreamingSeedVersion(version: Int) { store.putInt(ProfileScopedKey.of("streaming_seed_version"), version) }

    actual fun streamingAddonUrls(): String? = store.getString(ProfileScopedKey.of("streaming_addon_urls"))
    actual fun saveStreamingAddonUrls(urls: String) { store.putString(ProfileScopedKey.of("streaming_addon_urls"), urls) }

    actual fun loadPayload(): String? =
        store.getString(ProfileScopedKey.of("collections"))

    actual fun savePayload(payload: String) {
        store.putString(ProfileScopedKey.of("collections"), payload)
    }

    /** Profile delete: removes every key this store keeps for [profileId]. */
    fun removeProfile(profileId: Int) {
        store.removeAll(
            listOf("collections", "seasonal_seed_version", "streaming_seed_version", "streaming_addon_urls")
                .map { ProfileScopedKey.of(it, profileId) },
        )
    }
}
