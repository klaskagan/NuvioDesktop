package com.nuvio.app.core.storage

import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

/**
 * Test helper: keeps a desktop store busy, as a slow disk would, until the returned function is
 * called. Any read or write of that store waits meanwhile. It holds the store's own monitor, so a
 * caller that writes the store on its own thread is held too, and one that hands the write to a
 * background thread is not.
 */
internal fun holdStoreWrites(storeName: String): () -> Unit {
    val store = DesktopStorage.store(storeName)
    val monitor = DesktopStorage.Store::class.java.getDeclaredField("lock")
        .apply { isAccessible = true }
        .get(store)
    val held = CountDownLatch(1)
    val release = CountDownLatch(1)
    val holder = thread(name = "hold-$storeName") {
        synchronized(monitor) {
            held.countDown()
            release.await()
        }
    }
    held.await()
    return {
        release.countDown()
        holder.join()
    }
}
