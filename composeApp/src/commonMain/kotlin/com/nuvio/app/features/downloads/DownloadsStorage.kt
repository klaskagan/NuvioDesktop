package com.nuvio.app.features.downloads

internal expect object DownloadsStorage {
    fun loadPayload(profileId: Int): String?
    fun savePayload(profileId: Int, payload: String)
    fun removePayload(profileId: Int)
}
