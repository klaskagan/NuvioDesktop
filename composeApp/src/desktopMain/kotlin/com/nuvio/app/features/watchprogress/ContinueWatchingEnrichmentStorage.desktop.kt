package com.nuvio.app.features.watchprogress

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey
import com.nuvio.app.core.storage.desktopStoreSavedKeys

internal actual object ContinueWatchingEnrichmentStorage {
    private const val storeName = "nuvio_continue_watching_enrichment"
    private val store = DesktopStorage.store(storeName)

    actual fun loadPayload(key: String): String? =
        store.getString(ProfileScopedKey.of(key.scopedKey()))

    actual fun savePayload(key: String, payload: String) {
        store.putString(ProfileScopedKey.of(key.scopedKey()), payload)
    }

    actual fun removePayload(key: String) {
        store.remove(ProfileScopedKey.of(key.scopedKey()))
    }

    private fun String.scopedKey(): String = "continue_watching_enrichment_$this"

    /**
     * Profile delete: removes the rows cached for [profileId]. A key names the profile the rows belong
     * to and then the profile that was active when they were saved, so either one can be [profileId].
     */
    fun removeProfile(profileId: Int) {
        val suffix = ProfileScopedKey.of("", profileId)
        store.removeAll(
            desktopStoreSavedKeys(storeName).filter { key ->
                key.endsWith(suffix) || key.substringBeforeLast('_').endsWith(suffix)
            },
        )
    }
}
