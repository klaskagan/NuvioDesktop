package com.nuvio.app.core.cache

/**
 * A map for in-memory caches keyed by title, person or page: past [maxEntries] it drops the
 * oldest entries, so a long browsing session does not keep every title it ever opened.
 *
 * Insertion order, not access order: a read never changes the map, so it is exactly as safe as
 * the `mutableMapOf` it replaces under the caller's existing lock (or lack of one).
 */
internal class BoundedCacheMap<K, V> private constructor(
    private val maxEntries: Int,
    private val backing: LinkedHashMap<K, V>,
) : MutableMap<K, V> by backing {
    constructor(maxEntries: Int) : this(maxEntries, LinkedHashMap())

    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    override fun put(key: K, value: V): V? {
        val previous = backing.put(key, value)
        trim()
        return previous
    }

    override fun putAll(from: Map<out K, V>) {
        backing.putAll(from)
        trim()
    }

    private fun trim() {
        while (backing.size > maxEntries) {
            val oldest = backing.keys.iterator()
            oldest.next()
            oldest.remove()
        }
    }
}
