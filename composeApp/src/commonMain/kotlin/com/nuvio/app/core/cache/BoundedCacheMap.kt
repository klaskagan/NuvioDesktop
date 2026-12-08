package com.nuvio.app.core.cache

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

/**
 * A map for in-memory caches keyed by title, person or page: past [maxEntries] it drops the
 * oldest entries (insertion order), so a long browsing session does not keep every title it
 * ever opened.
 *
 * Thread-safe on its own: caches are written from several coroutines on `Dispatchers.Default`
 * at once, often with no lock in the caller. An unlocked `LinkedHashMap` corrupted by racing
 * writes made the trim loop spin forever on three threads (300% CPU), so every operation takes
 * this map's lock and the trim runs a bounded number of steps.
 *
 * [keys], [values] and [entries] are snapshots taken under the lock: iterate them freely, but
 * changing them does not change the cache. Compound calls such as `getOrPut` are not atomic,
 * which for a cache only means a value may be computed twice.
 */
internal class BoundedCacheMap<K, V>(private val maxEntries: Int) : MutableMap<K, V> {
    private val lock = SynchronizedObject()
    private val backing = LinkedHashMap<K, V>()

    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    override val size: Int get() = synchronized(lock) { backing.size }

    override fun isEmpty(): Boolean = synchronized(lock) { backing.isEmpty() }

    override fun containsKey(key: K): Boolean = synchronized(lock) { backing.containsKey(key) }

    override fun containsValue(value: V): Boolean = synchronized(lock) { backing.containsValue(value) }

    override fun get(key: K): V? = synchronized(lock) { backing[key] }

    override fun put(key: K, value: V): V? = synchronized(lock) {
        val previous = backing.put(key, value)
        trim()
        previous
    }

    override fun putAll(from: Map<out K, V>) = synchronized(lock) {
        backing.putAll(from)
        trim()
    }

    override fun remove(key: K): V? = synchronized(lock) { backing.remove(key) }

    override fun clear() = synchronized(lock) { backing.clear() }

    override val keys: MutableSet<K> get() = synchronized(lock) { LinkedHashSet(backing.keys) }

    override val values: MutableCollection<V> get() = synchronized(lock) { ArrayList(backing.values) }

    override val entries: MutableSet<MutableMap.MutableEntry<K, V>>
        get() = synchronized(lock) { LinkedHashMap(backing).entries }

    override fun equals(other: Any?): Boolean =
        other is Map<*, *> && synchronized(lock) { backing == other }

    override fun hashCode(): Int = synchronized(lock) { backing.hashCode() }

    override fun toString(): String = synchronized(lock) { backing.toString() }

    /** Called with [lock] held. Bounded, so even a broken map can never spin. */
    private fun trim() {
        val excess = backing.size - maxEntries
        if (excess <= 0) return
        val oldest = backing.keys.iterator()
        repeat(excess) {
            if (!oldest.hasNext()) return
            oldest.next()
            oldest.remove()
        }
    }
}
