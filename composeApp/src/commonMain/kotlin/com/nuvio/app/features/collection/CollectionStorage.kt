package com.nuvio.app.features.collection

internal expect object CollectionStorage {
    fun seasonalSeedVersion(): Int
    fun saveSeasonalSeedVersion(version: Int)
    fun streamingSeedVersion(): Int
    fun saveStreamingSeedVersion(version: Int)
    /** Manifest URLs seen serving the Home Streaming addon, one per line (StreamingAddonFolders). */
    fun streamingAddonUrls(): String?
    fun saveStreamingAddonUrls(urls: String)
    fun loadPayload(): String?
    fun savePayload(payload: String)
}
