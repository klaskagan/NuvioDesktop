package com.nuvio.app.core.cache

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Racing writes to the unlocked map behind [BoundedCacheMap] corrupted it, and its trim loop then
 * spun forever on three threads (300% CPU in the released app). Many threads writing at once must
 * finish quickly and leave a map within its limit.
 */
class BoundedCacheMapConcurrencyTest {
    @Test
    fun concurrentWritesFinishAndStayWithinTheLimit() {
        val maxEntries = 50
        val cache = BoundedCacheMap<String, Int>(maxEntries)
        val threads = 8
        val writesPerThread = 20_000
        val pool = Executors.newFixedThreadPool(threads)
        val start = CountDownLatch(1)
        try {
            repeat(threads) { thread ->
                pool.execute {
                    start.await()
                    repeat(writesPerThread) { i ->
                        cache["$thread:$i"] = i
                        cache["shared:${i % 200}"] = i
                        cache["shared:${(i + 7) % 200}"]
                        cache.keys.firstOrNull()
                        if (i % 97 == 0) cache.remove("shared:${i % 200}")
                    }
                }
            }
            start.countDown()
            pool.shutdown()
            assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS), "writers did not finish: cache is spinning")
        } finally {
            pool.shutdownNow()
        }

        assertEquals(maxEntries, cache.size)
        assertEquals(maxEntries, cache.keys.size)
        assertEquals(maxEntries, cache.entries.size)
    }

    @Test
    fun viewsAreSnapshotsSafeToIterateWhileWriting() {
        val cache = BoundedCacheMap<Int, Int>(100)
        repeat(100) { cache[it] = it }
        val keys = cache.keys
        repeat(100) { cache[1_000 + it] = it }
        assertEquals((0 until 100).toSet(), keys)
        assertEquals((1_000 until 1_100).toSet(), cache.keys)
    }
}
