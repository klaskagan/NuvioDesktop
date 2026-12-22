package com.nuvio.app.core.sync

/**
 * The settings this device and the account last agreed on, per profile (NUVIO-BUG-190). A pull
 * compares the local settings with it to find changes that were never sent.
 */
internal expect object ProfileSettingsSyncBaseStorage {
    fun loadPayload(profileId: Int): String?
    fun savePayload(profileId: Int, payload: String)
    fun removeProfile(profileId: Int)
}
