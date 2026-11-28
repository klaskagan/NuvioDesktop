package com.nuvio.app.features.settings.desktop

import com.nuvio.app.features.profiles.ProfileRepository

/**
 * Overview's layout per profile: a JSON array of ids, or null when the profile never changed it (it
 * then shows the default). Every platform keeps it, so a phone passes it on through profile sync.
 */
internal expect object DesktopOverviewLayoutStorage {
    fun loadPayload(profileId: Int = ProfileRepository.activeProfileId): String?
    fun savePayload(payload: String, profileId: Int = ProfileRepository.activeProfileId)
}
