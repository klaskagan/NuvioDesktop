package com.nuvio.app.core.cache

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BoundedCacheMapTest {
    @Test
    fun dropsOldestEntriesPastTheLimit() {
        val cache = BoundedCacheMap<String, Int>(3)
        listOf("a", "b", "c", "d", "e").forEachIndexed { index, key -> cache[key] = index }

        assertEquals(listOf("c", "d", "e"), cache.keys.toList())
        assertFalse("a" in cache)
    }

    @Test
    fun getOrPutAndPutAllRespectTheLimit() {
        val cache = BoundedCacheMap<Int, String>(2)
        cache.getOrPut(1) { "one" }
        cache.getOrPut(2) { "two" }
        cache.getOrPut(3) { "three" }
        assertEquals(setOf(2, 3), cache.keys)

        cache.putAll(mapOf(4 to "four", 5 to "five", 6 to "six"))
        assertEquals(setOf(5, 6), cache.keys)
    }

    @Test
    fun readsAndUpdatesKeepEntries() {
        val cache = BoundedCacheMap<String, Int>(2)
        cache["a"] = 1
        cache["b"] = 2
        assertEquals(1, cache["a"])
        cache["a"] = 10
        assertTrue("a" in cache && "b" in cache)
        assertEquals(10, cache["a"])
    }
}
