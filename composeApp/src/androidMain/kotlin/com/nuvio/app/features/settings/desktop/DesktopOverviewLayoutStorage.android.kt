package com.nuvio.app.features.settings.desktop

import android.content.Context
import android.content.SharedPreferences
import com.nuvio.app.core.storage.ProfileScopedKey

internal actual object DesktopOverviewLayoutStorage {
    private const val preferencesName = "nuvio_settings_overview"
    private const val payloadKey = "settings_overview_layout"

    private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
    }

    actual fun loadPayload(profileId: Int): String? =
        preferences?.getString(ProfileScopedKey.of(payloadKey, profileId), null)

    actual fun savePayload(payload: String, profileId: Int) {
        preferences?.edit()?.putString(ProfileScopedKey.of(payloadKey, profileId), payload)?.apply()
    }
}
