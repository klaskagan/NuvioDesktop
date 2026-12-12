package com.nuvio.app.features.reels

/** Trailer reels are desktop only: nothing to keep here. */
internal actual object TrailerReelsStorage {
    actual fun load(profileId: Int, key: String): String? = null

    actual fun save(profileId: Int, key: String, payload: String) = Unit
}
