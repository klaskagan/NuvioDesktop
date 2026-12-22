package com.nuvio.app.features.search

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey

internal actual object SearchPreferencesStorage {
    private val store = DesktopStorage.store("nuvio_discover_selection")
    private const val countryKey = "search_streaming_country"

    actual fun deviceRegion(): String? =
        com.nuvio.app.features.settings.ThemeSettingsStorage.deviceLocale.country.takeIf(String::isNotBlank)

    actual fun loadStreamingCountry(): String? = store.getString(countryKey)

    actual fun saveStreamingCountry(country: String?) {
        store.putString(countryKey, country)
    }

    private const val landscapeKey = "search_landscape_posters"
    private const val showUnplayableKey = "search_show_unplayable"

    actual fun loadLandscapeEnabled(): Boolean = load(landscapeKey)

    actual fun saveLandscapeEnabled(enabled: Boolean) = save(landscapeKey, enabled)

    actual fun loadShowUnplayable(): Boolean = load(showUnplayableKey)

    actual fun saveShowUnplayable(show: Boolean) = save(showUnplayableKey, show)

    private const val tagRowLayoutKey = "search_provider_row_layout"

    actual fun loadTagRowLayout(): String? = store.getString(ProfileScopedKey.of(tagRowLayoutKey))

    actual fun saveTagRowLayout(payload: String) {
        store.putString(ProfileScopedKey.of(tagRowLayoutKey), payload)
    }

    private fun load(key: String): Boolean = store.getString(ProfileScopedKey.of(key)) == "true"

    private fun save(key: String, value: Boolean) {
        store.putString(ProfileScopedKey.of(key), value.toString())
    }

    /** Profile delete: removes [profileId]'s keys. The streaming country is shared by every profile and stays. */
    fun removeProfile(profileId: Int) {
        store.removeAll(listOf(landscapeKey, showUnplayableKey, tagRowLayoutKey).map { ProfileScopedKey.of(it, profileId) })
    }
}
