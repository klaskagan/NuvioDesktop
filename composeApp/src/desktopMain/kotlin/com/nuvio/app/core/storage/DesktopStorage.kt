package com.nuvio.app.core.storage

import co.touchlab.kermit.Logger
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.OutputStream
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.Comparator
import java.util.Locale
import java.util.Properties
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.io.path.exists

internal object DesktopStorage {
    private val json = Json { ignoreUnknownKeys = true }
    private val log = Logger.withTag("DesktopStorage")
    private val stores = mutableMapOf<String, Store>()
    private val awaitingSave = LinkedHashSet<Store>()
    private var shuttingDown = false

    /** One background writer for every store: saves leave the caller's thread and keep their order. */
    private val saver: ExecutorService by lazy {
        Runtime.getRuntime().addShutdownHook(Thread(::flushForShutdown, "nuvio-storage-flush"))
        Executors.newSingleThreadExecutor { task ->
            Thread(task, "nuvio-storage-writer").apply { isDaemon = true }
        }
    }

    val rootDir: Path by lazy {
        resolveAppDataDir().also { Files.createDirectories(it) }
    }

    val cacheDir: Path by lazy {
        resolveCacheDir().also { Files.createDirectories(it) }
    }

    fun store(name: String): Store = synchronized(stores) {
        stores.getOrPut(name) { Store(rootDir.resolve("$name.properties")) }
    }

    fun wipe() {
        synchronized(stores) {
            stores.values.forEach(Store::clearInMemory)
            stores.values.forEach(Store::awaitSaveInProgress)
            stores.clear()
        }
        if (!rootDir.exists()) return
        Files.walk(rootDir).use { stream ->
            stream
                .sorted(Comparator.reverseOrder())
                .filter { it != rootDir }
                .forEach { path -> runCatching { Files.deleteIfExists(path) } }
        }
    }

    /** Writes every queued store save now and waits for a save in progress. */
    internal fun flush() {
        val waiting = synchronized(awaitingSave) { awaitingSave.toList() }
        waiting.forEach(Store::savePending)
    }

    private fun flushForShutdown() {
        synchronized(awaitingSave) { shuttingDown = true }
        flush()
    }

    /** Queues a save of [store]; false when it must be written on the caller's thread (shutdown). */
    private fun queueSave(store: Store, alreadyQueued: Boolean): Boolean {
        synchronized(awaitingSave) {
            if (shuttingDown) return false
            if (alreadyQueued) return true
            awaitingSave += store
        }
        return runCatching { saver.execute(store::savePending) }.isSuccess
    }

    private fun resolveAppDataDir(): Path {
        val osName = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
        val userHome = Paths.get(System.getProperty("user.home").orEmpty())
        return when {
            osName.contains("mac") -> userHome.resolve("Library/Application Support/Nuvio")
            osName.contains("win") -> {
                val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                (appData?.let(Paths::get) ?: userHome.resolve("AppData/Roaming")).resolve("Nuvio")
            }
            else -> {
                val xdgConfig = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }
                (xdgConfig?.let(Paths::get) ?: userHome.resolve(".config")).resolve("nuvio")
            }
        }
    }

    private fun resolveCacheDir(): Path {
        val osName = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
        val userHome = Paths.get(System.getProperty("user.home").orEmpty())
        return when {
            osName.contains("mac") -> userHome.resolve("Library/Caches/Nuvio")
            osName.contains("win") -> {
                val localAppData = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
                (localAppData?.let(Paths::get) ?: userHome.resolve("AppData/Local")).resolve("Nuvio/Cache")
            }
            else -> {
                val xdgCache = System.getenv("XDG_CACHE_HOME")?.takeIf { it.isNotBlank() }
                (xdgCache?.let(Paths::get) ?: userHome.resolve(".cache")).resolve("nuvio")
            }
        }
    }

    internal class Store(
        private val file: Path,
    ) {
        private val lock = Any()
        private val diskLock = Any()
        private val properties = Properties()
        private var loaded = false
        private var keepFileUntouched = false
        private var pendingSave: Properties? = null
        private var saveQueued = false
        private var saveSequence = 0L
        private var savedSequence = 0L

        @Volatile
        private var wipeCount = 0

        fun contains(key: String): Boolean = synchronized(lock) {
            ensureLoaded()
            properties.containsKey(key)
        }

        fun getString(key: String): String? = synchronized(lock) {
            ensureLoaded()
            properties.getProperty(key)
        }

        fun putString(key: String, value: String?) = synchronized(lock) {
            ensureLoaded()
            val changed = if (value == null) {
                properties.remove(key) != null
            } else {
                properties.setProperty(key, value) != value
            }
            if (changed) persist()
        }

        fun getBoolean(key: String): Boolean? =
            getString(key)?.toBooleanStrictOrNull()

        fun putBoolean(key: String, value: Boolean) {
            putString(key, value.toString())
        }

        fun getInt(key: String): Int? =
            getString(key)?.toIntOrNull()

        fun putInt(key: String, value: Int) {
            putString(key, value.toString())
        }

        fun getFloat(key: String): Float? =
            getString(key)?.toFloatOrNull()

        fun putFloat(key: String, value: Float) {
            putString(key, value.toString())
        }

        fun getStringSet(key: String): Set<String>? =
            getString(key)?.let { payload ->
                runCatching { json.decodeFromString<List<String>>(payload).toSet() }.getOrNull()
            }

        fun putStringSet(key: String, values: Set<String>) {
            putString(key, json.encodeToString(values.toList()))
        }

        fun remove(key: String) = synchronized(lock) {
            ensureLoaded()
            if (properties.remove(key) != null) persist()
        }

        fun removeAll(keys: Iterable<String>) = synchronized(lock) {
            ensureLoaded()
            var changed = false
            keys.forEach { key ->
                if (properties.remove(key) != null) changed = true
            }
            if (changed) persist()
        }

        fun clearInMemory() = synchronized(lock) {
            properties.clear()
            loaded = false
            keepFileUntouched = false
            pendingSave = null
            wipeCount++
            synchronized(awaitingSave) { awaitingSave -= this }
        }

        fun awaitSaveInProgress() {
            synchronized(diskLock) { }
        }

        /** Writes the newest queued state of this store; an older state never replaces a newer one. */
        fun savePending() {
            val snapshot: Properties?
            val sequence: Long
            val wipeCountAtSnapshot: Int
            synchronized(lock) {
                snapshot = pendingSave
                sequence = saveSequence
                wipeCountAtSnapshot = wipeCount
                pendingSave = null
                saveQueued = false
            }
            var failed = false
            synchronized(diskLock) {
                // A wipe after the snapshot was taken drops it: wiped data must not come back.
                if (snapshot != null && sequence > savedSequence && wipeCountAtSnapshot == wipeCount) {
                    runCatching { writeReplacing { output -> snapshot.store(output, "Nuvio desktop preferences") } }
                        .onSuccess { savedSequence = sequence }
                        .onFailure { error ->
                            failed = true
                            log.e(error) { "Store file ${file.fileName} could not be saved" }
                        }
                }
            }
            synchronized(lock) {
                // A failed save stays pending for the next change or the shutdown flush.
                if (failed && pendingSave == null && wipeCountAtSnapshot == wipeCount) pendingSave = snapshot
                if (pendingSave == null) synchronized(awaitingSave) { awaitingSave -= this }
            }
        }

        private fun ensureLoaded() {
            if (loaded) return
            loaded = true
            properties.clear()
            if (!file.exists()) return
            runCatching {
                Files.newInputStream(file).use { input ->
                    properties.load(input)
                }
            }.onFailure { error ->
                properties.clear()
                setAsideUnreadableFile(error)
            }
        }

        /** Keeps an unreadable store file for recovery, so the next save cannot replace it with an empty store. */
        private fun setAsideUnreadableFile(error: Throwable) {
            val keptAs = file.resolveSibling("${file.fileName}.corrupt-${System.currentTimeMillis()}")
            val kept = runCatching { Files.move(file, keptAs) }
                .recoverCatching { Files.copy(file, keptAs) }
                .isSuccess
            if (kept) {
                log.e(error) { "Store file ${file.fileName} could not be read; kept as ${keptAs.fileName}, starting empty" }
            } else {
                keepFileUntouched = true
                log.e(error) { "Store file ${file.fileName} could not be read or kept aside; changes stay in memory" }
            }
        }

        private fun persist() {
            if (keepFileUntouched) return
            val alreadyQueued = saveQueued
            pendingSave = properties.clone() as Properties
            saveSequence++
            saveQueued = true
            if (!queueSave(this, alreadyQueued)) savePending()
        }

        /**
         * The whole write path of a store: the content goes to a temporary file in the same folder,
         * is forced to disk, then moved over the store file, so the file is always either the
         * previous or the new complete save, never empty or cut off.
         */
        private fun writeReplacing(write: (OutputStream) -> Unit) {
            Files.createDirectories(file.parent)
            val pending = Files.createTempFile(file.parent, "${file.fileName}.", ".tmp")
            try {
                FileChannel.open(pending, StandardOpenOption.WRITE).use { channel ->
                    val output = Channels.newOutputStream(channel).buffered()
                    write(output)
                    output.flush()
                    channel.force(true)
                }
                try {
                    Files.move(pending, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(pending, file, StandardCopyOption.REPLACE_EXISTING)
                }
            } finally {
                Files.deleteIfExists(pending)
            }
        }
    }
}
