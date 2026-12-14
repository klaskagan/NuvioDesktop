package com.nuvio.app.features.watched

expect object WatchedStorage {
    fun loadPayload(profileId: Int): String?
    fun savePayload(profileId: Int, payload: String)

    /** Keeps a stored value that did not fully decode, so the next save cannot lose it. */
    fun keepUnreadablePayload(profileId: Int, payload: String)
}

