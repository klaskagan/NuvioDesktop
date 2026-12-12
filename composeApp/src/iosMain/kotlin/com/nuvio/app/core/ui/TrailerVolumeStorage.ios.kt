package com.nuvio.app.core.ui

/** The trailer volume slider is desktop only: trailers here keep the full level. */
internal actual object TrailerVolumeStorage {
    actual fun load(): String? = null

    actual fun save(payload: String) = Unit
}
