package com.nuvio.app.core.storage

import co.touchlab.kermit.Logger
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.Comparator
import java.util.Locale
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.io.path.exists

internal object DesktopStorage {
    private val json = Json { ignoreUnknownKeys = true }
    private val log = Logger.withTag("DesktopStorage")
    private val stores = mutableMapOf<String, Store>()
    private val awaitingSave = LinkedHashSet<Store>()
    private var shuttingDown = false

    /** One monitor per store file in this JVM, taken before its file lock (a file lock belongs to the whole JVM). */
    private val fileGuards = ConcurrentHashMap<Path, Any>()

    /** One background writer for every store: saves leave the caller's thread and keep their order. */
    private val saver: ExecutorService by lazy {
        Runtime.getRuntime().addShutdownHook(Thread(::flushForShutdown, "nuvio-storage-flush"))
        Executors.newSingleThreadExecutor { task ->
            Thread(task, "nuvio-storage-writer").apply { isDaemon = true }
        }
    }

    /** The data folder, limited to the current user (see [prepareDataFolder]). */
    val rootDir: Path by lazy {
        resolveAppDataDir().also(::prepareDataFolder)
    }

    val cacheDir: Path by lazy {
        resolveCacheDir().also { Files.createDirectories(it) }
    }

    fun store(name: String): Store = synchronized(stores) {
        stores.getOrPut(name) { Store(rootDir.resolve("$name$STORE_SUFFIX")) }
    }

    fun wipe() {
        synchronized(stores) {
            stores.values.forEach(Store::clearInMemory)
            stores.values.forEach(Store::awaitSaveInProgress)
            // The stores stay registered: the storage objects keep theirs for the life of the app, so one
            // forgotten here would keep the next account's values in memory through its sign-out.
        }
        if (!rootDir.exists()) return
        Files.walk(rootDir).use { stream ->
            stream
                .sorted(Comparator.reverseOrder())
                .filter { it != rootDir && !isLockFile(rootDir.relativize(it)) }
                .forEach { path ->
                    runCatching {
                        // Under the store's lock, so another copy's save in progress cannot bring the file back.
                        if (path.parent == rootDir && path.fileName.toString().endsWith(STORE_SUFFIX)) {
                            withStoreFileLock(path) { Files.deleteIfExists(path) }
                        } else {
                            Files.deleteIfExists(path)
                        }
                    }
                }
        }
        // A store read before its file was gone holds the wiped values again.
        synchronized(stores) { stores.values.forEach(Store::clearInMemory) }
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

    /**
     * Creates the data folder and, once per run, limits it and the store files already in it to
     * the current user, so account tokens in the stores are not readable by other users.
     */
    internal fun prepareDataFolder(directory: Path) {
        Files.createDirectories(directory)
        runCatching { restrictToOwner(directory) }
            .onFailure { error -> log.w(error) { "Data folder permissions could not be limited to the current user" } }
    }

    /**
     * Lock files hold no data and stay on a wipe: deleting one while another copy holds it would let
     * a third copy lock a new file of the same name.
     */
    private fun isLockFile(relative: Path): Boolean {
        val first = relative.getName(0).toString()
        return first.startsWith(".instance") || (relative.nameCount == 1 && first.endsWith("$STORE_SUFFIX$STORE_LOCK_SUFFIX"))
    }

    private fun resolveAppDataDir(): Path {
        // Development: a review launch can use its own data folder (-Pnuvio.desktop.dataDir=<path>).
        System.getProperty(DATA_DIR_PROPERTY)?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { return checkedDevDataDir(Paths.get(it).toAbsolutePath()) }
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

    /**
     * The data folder is limited to the owner and emptied on sign-out, so a development folder must be
     * new, empty or a Nuvio data folder already (one with store files, or only the lock files and
     * single-instance entries a sign-out keeps), never an unrelated folder.
     */
    private fun checkedDevDataDir(directory: Path): Path {
        if (!Files.isDirectory(directory)) return directory
        val usable = Files.list(directory).use { entries ->
            val names = entries.map { it.fileName }.toList()
            names.all(::isLockFile) || names.any { it.toString().endsWith(STORE_SUFFIX) }
        }
        check(usable) { "$DATA_DIR_PROPERTY must name a new or empty folder, or a Nuvio data folder: $directory" }
        return directory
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

        @Volatile
        private var keepFileUntouched = false

        /** Keys this copy changed since its last save: a value is set, null is removed. */
        private val changes = LinkedHashMap<String, String?>()
        private var saveQueued = false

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

        fun putString(key: String, value: String?) {
            val saveNow = synchronized(lock) {
                ensureLoaded()
                val changed = if (value == null) {
                    properties.remove(key) != null
                } else {
                    properties.setProperty(key, value) != value
                }
                if (changed) changes[key] = value
                changed && persist()
            }
            if (saveNow) savePending()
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

        fun remove(key: String) {
            putString(key, null)
        }

        fun removeAll(keys: Iterable<String>) {
            val saveNow = synchronized(lock) {
                ensureLoaded()
                var changed = false
                keys.forEach { key ->
                    if (properties.remove(key) != null) {
                        changes[key] = null
                        changed = true
                    }
                }
                changed && persist()
            }
            if (saveNow) savePending()
        }

        fun clearInMemory() = synchronized(lock) {
            properties.clear()
            loaded = false
            keepFileUntouched = false
            changes.clear()
            wipeCount++
            synchronized(awaitingSave) { awaitingSave -= this }
        }

        fun awaitSaveInProgress() {
            synchronized(diskLock) { }
        }

        /**
         * Saves the changes queued so far. Under the store's file lock it reads the file as it is on
         * disk now, applies only the keys this copy changed (sets and removals) and writes the result,
         * so another running copy's saved keys are kept. Afterwards this copy's view is what was
         * written plus the changes made meanwhile. Saves of one store run one at a time, in order.
         */
        fun savePending() {
            synchronized(diskLock) {
                val saving: Map<String, String?>
                val wipeCountAtStart: Int
                synchronized(lock) {
                    saving = LinkedHashMap(changes)
                    changes.clear()
                    saveQueued = false
                    wipeCountAtStart = wipeCount
                }
                if (saving.isNotEmpty()) {
                    val result = runCatching { mergeIntoFile(saving, wipeCountAtStart) }
                        .onFailure { error -> log.e(error) { "Store file ${file.fileName} could not be saved" } }
                    synchronized(lock) {
                        if (wipeCountAtStart == wipeCount) {
                            val written = result.getOrNull()
                            if (result.isFailure) {
                                // A failed save stays pending for the next change or the shutdown flush.
                                saving.forEach { (key, value) -> if (!changes.containsKey(key)) changes[key] = value }
                            } else if (written != null) {
                                properties.clear()
                                properties.putAll(written)
                                changes.forEach { (key, value) ->
                                    if (value == null) properties.remove(key) else properties.setProperty(key, value)
                                }
                            }
                        }
                    }
                }
            }
            synchronized(lock) {
                if (changes.isEmpty()) synchronized(awaitingSave) { awaitingSave -= this }
            }
        }

        /** Returns what was written, or null when a wipe or an unreadable file means nothing may be written. */
        private fun mergeIntoFile(saving: Map<String, String?>, wipeCountAtStart: Int): Properties? =
            withFileLock {
                val merged = readForMerge() ?: return@withFileLock null
                saving.forEach { (key, value) ->
                    if (value == null) merged.remove(key) else merged.setProperty(key, value)
                }
                // A wipe after the changes were taken drops them: wiped data must not come back.
                if (wipeCountAtStart != wipeCount || keepFileUntouched) return@withFileLock null
                writeReplacing { output -> merged.store(output, "Nuvio desktop preferences") }
                merged
            }

        /**
         * The store as it is on disk now. A file that cannot be read is kept aside as on load, and this
         * copy's own view stands in for it; null when it could not be kept aside either.
         */
        private fun readForMerge(): Properties? {
            if (!file.exists()) return Properties()
            val onDisk = Properties()
            val read = runCatching { Files.newInputStream(file).use { input -> onDisk.load(input) } }
            val error = read.exceptionOrNull() ?: return onDisk
            setAsideUnreadableFile(error)
            if (keepFileUntouched) return null
            return synchronized(lock) { properties.clone() as Properties }
        }

        /**
         * Runs [block] holding the store's lock file, so two running copies of the app never read and
         * write one store at the same time. A copy that keeps the lock too long makes this save fail;
         * it then stays pending.
         */
        private fun <T> withFileLock(block: () -> T): T = withStoreFileLock(file, block)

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

        /** Queues a save of the recorded changes; true when it must be written on the caller's thread (shutdown). */
        private fun persist(): Boolean {
            if (keepFileUntouched) return false
            val alreadyQueued = saveQueued
            saveQueued = true
            return !queueSave(this, alreadyQueued)
        }

        /**
         * The whole write path of a store: [privateWrite] saves to a temporary file in the same
         * folder (mode 0600 from the start), forces it to disk and moves it over the store file, so
         * the file is always either the previous or the new complete save, never empty or cut off,
         * and only the current user can read it.
         */
        private fun writeReplacing(write: (OutputStream) -> Unit) {
            privateWrite(file, write)
        }
    }

    /**
     * Runs [block] holding the lock file beside the store [file] (`<name>.properties.lock`). Inside
     * this JVM a monitor per file comes first, because a file lock belongs to the whole JVM.
     */
    private fun <T> withStoreFileLock(file: Path, block: () -> T): T =
        synchronized(fileGuards.computeIfAbsent(file.toAbsolutePath().normalize()) { Any() }) {
            openPrivateLockFile(file.resolveSibling("${file.fileName}$STORE_LOCK_SUFFIX")).use { channel ->
                val deadline = System.nanoTime() + FILE_LOCK_WAIT_NANOS
                var fileLock = channel.tryLock()
                while (fileLock == null) {
                    check(System.nanoTime() < deadline) { "Store file ${file.fileName} stayed locked by another copy" }
                    Thread.sleep(FILE_LOCK_RETRY_MS)
                    fileLock = channel.tryLock()
                }
                fileLock.use { block() }
            }
        }

    /** Opt-in data folder of a development run, set by `-Pnuvio.desktop.dataDir`. */
    const val DATA_DIR_PROPERTY = "nuvio.desktop.dataDir"
    private const val STORE_SUFFIX = ".properties"
    private const val STORE_LOCK_SUFFIX = ".lock"
    private const val FILE_LOCK_WAIT_NANOS = 10_000_000_000L
    private const val FILE_LOCK_RETRY_MS = 5L
}
