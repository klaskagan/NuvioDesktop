package com.nuvio.app.features.watchprogress

import com.nuvio.app.core.storage.DesktopStorage
import java.nio.file.Files

internal actual object WatchProgressStorage {
    // Each profile has its own file, so saving one profile's progress does not rewrite the others.
    // Older builds keep every profile in one shared file. Its value moves to the profile's file on
    // the first load and stays where it is (never written here), so nothing is lost. An older build
    // that runs on the same data folder afterwards writes only the shared file: when its value for
    // a profile changed since the move, it is merged in on the next load.
    private const val SHARED_STORE = "nuvio_watch_progress"
    private val sharedStore by lazy { DesktopStorage.store(SHARED_STORE) }
    private val sharedFileChecked = mutableMapOf<Int, String>()

    private fun profileStore(profileId: Int) = DesktopStorage.store("nuvio_watch_progress_$profileId")

    private fun key(profileId: Int) = "watch_progress_$profileId"

    private fun movedKey(profileId: Int) = "watch_progress_${profileId}_moved_from"

    actual fun loadPayload(profileId: Int): String? = synchronized(this) {
        val store = profileStore(profileId)
        val own = store.getString(key(profileId))
        val sharedFile = DesktopStorage.rootDir.resolve("$SHARED_STORE.properties")
        if (!Files.exists(sharedFile)) return own
        val stamp = "${Files.size(sharedFile)}:${Files.getLastModifiedTime(sharedFile).toMillis()}"
        if (sharedFileChecked[profileId] == stamp) return own
        val shared = sharedStore.getString(key(profileId))
        // Keep the shared file out of memory, and read it again if it changes on disk.
        sharedStore.clearInMemory()
        sharedFileChecked[profileId] = stamp
        if (shared.isNullOrBlank()) return own
        val sharedMark = "${shared.length}:${shared.hashCode()}"
        if (own != null && store.getString(movedKey(profileId)) == sharedMark) return own
        val result = if (own.isNullOrBlank()) shared else mergeProgressPayloads(own = own, shared = shared)
        store.putString(key(profileId), result)
        store.putString(movedKey(profileId), sharedMark)
        result
    }

    actual fun savePayload(profileId: Int, payload: String) {
        profileStore(profileId).putString(key(profileId), payload)
    }

    /** Newest entry per title wins; the next refresh pulls in full, since either side may lack changes. */
    private fun mergeProgressPayloads(own: String, shared: String): String {
        val ownPayload = WatchProgressCodec.decodePayload(own)
        val sharedPayload = WatchProgressCodec.decodePayload(shared)
        val entries = (ownPayload.entries + sharedPayload.entries).newestByProgressKey()
        return WatchProgressCodec.encodePayload(
            entries = entries.values,
            lastSuccessfulPushEpochMs = maxOf(ownPayload.lastSuccessfulPushEpochMs, sharedPayload.lastSuccessfulPushEpochMs),
            deltaCursorEventId = 0L,
            deltaInitialized = false,
            dirtyProgressKeys = (ownPayload.dirtyProgressKeys + sharedPayload.dirtyProgressKeys)
                .filterTo(mutableSetOf()) { it in entries },
        )
    }

    /**
     * Profile delete: removes [profileId]'s progress from its own file and from the shared file of older
     * builds, or the next load would move the deleted profile's progress to a new profile at this index.
     */
    fun removeProfile(profileId: Int): Unit = synchronized(this) {
        profileStore(profileId).removeAll(listOf(key(profileId), movedKey(profileId)))
        sharedStore.remove(key(profileId))
        // The removal is on disk before the shared file leaves memory again (see loadPayload).
        DesktopStorage.flush()
        sharedStore.clearInMemory()
        sharedFileChecked.remove(profileId)
    }
}
