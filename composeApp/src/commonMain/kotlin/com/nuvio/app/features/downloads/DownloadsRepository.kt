package com.nuvio.app.features.downloads

import com.nuvio.app.features.player.SubtitleRequestExtras
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.player.addonSubtitleRequests
import com.nuvio.app.features.streams.StreamItem
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString
import kotlin.concurrent.Volatile
import kotlin.time.TimeMark
import kotlin.time.TimeSource

object DownloadsRepository {
    private const val MaxDownloadAttempts = 3

    private val _uiState = MutableStateFlow(DownloadsUiState())
    val uiState: StateFlow<DownloadsUiState> = _uiState.asStateFlow()

    private val _hasUnseenCompleted = MutableStateFlow(false)
    val hasUnseenCompleted: StateFlow<Boolean> = _hasUnseenCompleted.asStateFlow()

    // Read and written from the downloaders' IO threads and from Main: only under handlesLock.
    private val handlesLock = SynchronizedObject()
    private val activeHandles = mutableMapOf<String, DownloadsTaskHandle>()
    private val persistLock = SynchronizedObject()

    // Held while the shown list changes profile (load, sign-out) and while a running download
    // writes to the list of the profile it was started in. Taken before persistLock, never after.
    private val profileLock = SynchronizedObject()

    // The profile whose list is shown; null before the first load and after a sign-out, when
    // nothing is saved until the next load.
    @Volatile
    private var loadedProfileId: Int? = null

    // Raised on sign-out: downloads started before it change no list any more.
    @Volatile
    private var generation = 0L

    /** Saves the encoded downloads list of a profile. Tests swap it to count saves. */
    @Volatile
    internal var payloadSaver: (profileId: Int, payload: String) -> Unit = DownloadsStorage::savePayload
    @Volatile
    private var hasLoaded = false
    private var nextDownloadOrdinal = 0L

    fun ensureLoaded() {
        if (hasLoaded) return
        loadFromDisk()
    }

    fun onProfileChanged() {
        loadFromDisk()
    }

    fun markCompletedSeen() {
        _hasUnseenCompleted.value = false
    }

    /**
     * Sign-out: stops the downloads of every profile and empties the list. Their late callbacks
     * and saves write nothing, so a storage wipe that follows stays empty.
     */
    fun clearLocalState() = clearLocalStateAnd { }

    /**
     * Sign-out: empties the list again and runs [wipeStorage] with the profile lock held. A list loaded
     * between [clearLocalState] and the wipe (a Details page asks for a playable download) would
     * otherwise keep the signed-out account's downloads on screen and save them again afterwards. A
     * load that comes during the wipe waits and finds the emptied storage.
     */
    internal fun runAccountStorageWipe(wipeStorage: () -> Unit) = clearLocalStateAnd(wipeStorage)

    /** Empties the list, runs [block] before any load or save can start, then stops the downloads. */
    private fun clearLocalStateAnd(block: () -> Unit) {
        var handles = emptyList<DownloadsTaskHandle>()
        try {
            synchronized(profileLock) {
                generation += 1
                handles = synchronized(handlesLock) {
                    activeHandles.values.toList().also { activeHandles.clear() }
                }
                synchronized(persistLock) {
                    loadedProfileId = null
                    hasLoaded = false
                    _hasUnseenCompleted.value = false
                    if (!updateItems(announceCompleted = false) { emptyList() }) notifyLiveStatusPlatform()
                }
                block()
            }
        } finally {
            handles.forEach(DownloadsTaskHandle::cancel)
        }
    }

    /**
     * Profile delete: stops that profile's downloads and removes its list. Files already on disk
     * stay. A late callback of a stopped download finds no item and saves nothing.
     */
    fun removeProfile(profileId: Int) {
        val handles = synchronized(profileLock) {
            val ids = if (profileId == loadedProfileId) {
                _uiState.value.items.map { it.id }
            } else {
                DownloadsCodec.decodeItems(DownloadsStorage.loadPayload(profileId).orEmpty().trim()).map { it.id }
            }
            val taken = synchronized(handlesLock) { ids.mapNotNull { activeHandles.remove(it) } }
            synchronized(persistLock) {
                DownloadsStorage.removePayload(profileId)
                if (profileId == loadedProfileId) {
                    loadedProfileId = null
                    hasLoaded = false
                    _hasUnseenCompleted.value = false
                    if (!updateItems(announceCompleted = false) { emptyList() }) notifyLiveStatusPlatform()
                }
            }
            taken
        }
        handles.forEach(DownloadsTaskHandle::cancel)
    }

    fun findPlayableDownloadByVideoId(videoId: String?): DownloadItem? {
        ensureLoaded()
        val normalizedVideoId = videoId?.trim().orEmpty()
        if (normalizedVideoId.isBlank()) return null
        return _uiState.value.items.firstOrNull { item ->
            item.videoId == normalizedVideoId && item.hasPlayableLocalFile()
        }
    }

    fun findPlayableDownload(
        parentMetaId: String,
        seasonNumber: Int? = null,
        episodeNumber: Int? = null,
        videoId: String? = null,
    ): DownloadItem? {
        ensureLoaded()
        val items = _uiState.value.items
        val normalizedParentMetaId = parentMetaId.trim()

        findPlayableDownloadByVideoId(videoId)?.let { return it }

        return if (seasonNumber != null && episodeNumber != null) {
            items.firstOrNull { item ->
                item.parentMetaId == normalizedParentMetaId &&
                    item.seasonNumber == seasonNumber &&
                    item.episodeNumber == episodeNumber &&
                    item.hasPlayableLocalFile()
            }
        } else {
            items.firstOrNull { item ->
                item.parentMetaId == normalizedParentMetaId &&
                    item.seasonNumber == null &&
                    item.episodeNumber == null &&
                    item.hasPlayableLocalFile()
            }
        }
    }

    fun playableLocalFileUri(item: DownloadItem): String? {
        ensureLoaded()
        if (item.status != DownloadStatus.Completed) return null
        val resolvedUri = DownloadsPlatformDownloader.resolveLocalFileUri(
            localFileUri = item.localFileUri,
            destinationFileName = item.fileName,
            directory = item.downloadDirectory,
        ) ?: return null

        if (resolvedUri != item.localFileUri) {
            mutateItem(item.id) { current ->
                if (current.fileName == item.fileName) {
                    current.copy(
                        localFileUri = resolvedUri,
                        updatedAtEpochMs = DownloadsClock.nowEpochMs(),
                    )
                } else {
                    current
                }
            }
        }

        return resolvedUri
    }

    fun enqueueFromStream(
        contentType: String,
        videoId: String,
        parentMetaId: String,
        parentMetaType: String,
        title: String,
        logo: String?,
        poster: String?,
        background: String?,
        seasonNumber: Int?,
        episodeNumber: Int?,
        episodeTitle: String?,
        episodeThumbnail: String?,
        stream: StreamItem,
    ): DownloadEnqueueResult {
        ensureLoaded()

        val sourceUrl = stream.playableDirectUrl
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: return DownloadEnqueueResult.MissingUrl

        if (!sourceUrl.isSupportedDownloadUrl()) {
            return DownloadEnqueueResult.UnsupportedFormat
        }

        val now = DownloadsClock.nowEpochMs()
        val logicalKey = buildLogicalKey(
            parentMetaId = parentMetaId,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
        )

        val existing = _uiState.value.items.firstOrNull { it.logicalContentKey == logicalKey }
        val replacedExisting = existing != null
        if (existing != null) {
            takeActiveHandle(existing.id)?.cancel()
            DownloadsPlatformDownloader.removeFile(playableLocalFileUri(existing) ?: existing.localFileUri)
            DownloadsPlatformDownloader.removePartialFile(existing.fileName, existing.downloadDirectory)
        }

        val downloadId = nextDownloadId(now)
        val fileName = buildFileName(
            title = title,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            episodeTitle = episodeTitle,
            fallbackTitle = stream.streamLabel,
            sourceUrl = sourceUrl,
            downloadId = downloadId,
        )

        val item = DownloadItem(
            id = downloadId,
            contentType = contentType,
            parentMetaId = parentMetaId,
            parentMetaType = parentMetaType,
            videoId = videoId,
            title = title,
            logo = logo,
            poster = poster,
            background = background,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            episodeTitle = episodeTitle,
            episodeThumbnail = episodeThumbnail,
            streamTitle = stream.streamLabel,
            streamSubtitle = stream.streamSubtitle,
            providerName = stream.addonName,
            providerAddonId = stream.addonId,
            sourceUrl = sourceUrl,
            sourceHeaders = sanitizeRequestHeaders(stream.behaviorHints.proxyHeaders?.request),
            sourceResponseHeaders = sanitizeResponseHeaders(stream.behaviorHints.proxyHeaders?.response),
            subtitleRequests = addonSubtitleRequests(
                type = contentType,
                videoId = videoId,
                extras = SubtitleRequestExtras.from(stream.behaviorHints, sourceUrl),
            ),
            sourceSubtitles = stream.externalSubtitles,
            localFileUri = null,
            fileName = fileName,
            status = DownloadStatus.Downloading,
            downloadedBytes = 0L,
            totalBytes = null,
            errorMessage = null,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
            downloadDirectory = DownloadsFolder.customPath.value,
        )

        // Listed and given its owner under the profile lock: a profile switch on another thread
        // can't list it in one profile and save its progress to the other.
        val owner = synchronized(profileLock) {
            updateItems { items -> listOf(item) + items.filterNot { it.id == existing?.id } }
            persist()
            currentOwner()
        }
        if (owner != null) startDownload(item, owner)

        return if (replacedExisting) {
            DownloadEnqueueResult.Replaced
        } else {
            DownloadEnqueueResult.Started
        }
    }

    fun pauseDownload(downloadId: String) {
        ensureLoaded()
        val item = _uiState.value.items.firstOrNull { it.id == downloadId } ?: return
        if (item.status != DownloadStatus.Downloading) return

        takeActiveHandle(downloadId)?.cancel()
        mutateItem(downloadId) { current ->
            // It can have finished or failed since it was read above.
            if (current.status != DownloadStatus.Downloading) return@mutateItem current
            current.copy(
                status = DownloadStatus.Paused,
                updatedAtEpochMs = DownloadsClock.nowEpochMs(),
                errorMessage = null,
            )
        }
    }

    fun pauseActiveDownloads() {
        ensureLoaded()
        _uiState.value.items
            .filter { it.status == DownloadStatus.Downloading }
            .map { it.id }
            .forEach(::pauseDownload)
    }

    fun resumePausedDownloads() {
        ensureLoaded()
        _uiState.value.items
            .filter { it.status == DownloadStatus.Paused }
            .map { it.id }
            .forEach(::resumeDownload)
    }

    fun resumeDownload(downloadId: String) {
        ensureLoaded()
        // Read, changed and given its owner under the profile lock, so a profile switch on another
        // thread can't hand this profile's download to the next one.
        val (reset, owner) = synchronized(profileLock) {
            val item = _uiState.value.items.firstOrNull { it.id == downloadId } ?: return
            if (item.status != DownloadStatus.Paused && item.status != DownloadStatus.Failed) return

            val reset = item.copy(
                status = DownloadStatus.Downloading,
                errorMessage = null,
                localFileUri = null,
                updatedAtEpochMs = DownloadsClock.nowEpochMs(),
            )

            replaceItem(reset)
            persist()
            reset to (currentOwner() ?: return)
        }
        // A job of this download that is still running goes on reporting to it: no second one starts.
        startDownload(reset, owner)
    }

    fun retryDownload(downloadId: String) {
        resumeDownload(downloadId)
    }

    internal fun reattachBackgroundDownload(downloadId: String) {
        if (!hasLoaded) return
        if (_uiState.value.items.none { it.id == downloadId }) return
        takeActiveHandle(downloadId)?.cancel()
        val (restored, owner) = synchronized(profileLock) {
            val item = _uiState.value.items.firstOrNull { it.id == downloadId } ?: return
            val restored = DownloadsPlatformDownloader.restoreItem(item)
            replaceItem(restored)
            persist()
            restored to (currentOwner() ?: return)
        }
        if (restored.status == DownloadStatus.Downloading) startDownload(restored, owner)
    }

    fun cancelDownload(downloadId: String) {
        ensureLoaded()
        val item = _uiState.value.items.firstOrNull { it.id == downloadId } ?: return

        takeActiveHandle(downloadId)?.cancel()
        DownloadsPlatformDownloader.removeFile(playableLocalFileUri(item) ?: item.localFileUri)
        DownloadsPlatformDownloader.removePartialFile(item.fileName, item.downloadDirectory)

        updateItems { items -> items.filterNot { it.id == downloadId } }
        persist()
    }

    /**
     * Shows the active profile's list. A download of that profile that is still running (it went
     * on while another profile was active) stays Downloading and keeps reporting to the list.
     */
    private fun loadFromDisk() {
        val (owner, toRestart) = synchronized(profileLock) {
            val profileId = ProfileRepository.activeProfileId
            val owner = DownloadOwner(profileId, generation)
            _hasUnseenCompleted.value = false
            // Read once: a job releases its handle under profileLock, so the set holds while loading.
            val liveIds = synchronized(handlesLock) { activeHandles.keys.toSet() }
            val payload = DownloadsStorage.loadPayload(profileId).orEmpty().trim()
            if (payload.isEmpty()) {
                synchronized(persistLock) {
                    hasLoaded = true
                    loadedProfileId = profileId
                    if (!updateItems(announceCompleted = false) { emptyList() }) notifyLiveStatusPlatform()
                }
                return
            }

            var shouldPersistNormalized = false
            val normalized = DownloadsCodec.decodeItems(payload)
                .map { item ->
                    val statusNormalized = if (item.id in liveIds) {
                        item
                    } else {
                        DownloadsPlatformDownloader.restoreItem(item)
                    }

                    val localUriNormalized = normalizeCompletedLocalFileUri(statusNormalized)
                    if (localUriNormalized != item) {
                        shouldPersistNormalized = true
                    }
                    localUriNormalized
                }

            synchronized(persistLock) {
                hasLoaded = true
                loadedProfileId = profileId
                updateItems(announceCompleted = false) { normalized }
            }
            if (shouldPersistNormalized) {
                persist()
            }
            owner to normalized.filter { it.status == DownloadStatus.Downloading && it.id !in liveIds }
        }
        toRestart.forEach { startDownload(it, owner) }
    }

    /** The owner of a download started now: the shown profile; null after a sign-out, before the next load. */
    private fun currentOwner(): DownloadOwner? =
        loadedProfileId?.let { DownloadOwner(it, generation) }

    /**
     * Applies a running download's change to the list of the profile it was started in: the shown
     * list while that profile is active, else that profile's stored list (only changes meant to be
     * saved). Changes nothing once a sign-out came after the download started, or once [handle] is no
     * longer the download's registered one: a job stops some time after Pause took its handle, and
     * its late callbacks must not change the download that Resume started since. A job's [last]
     * callback releases its handle under the same lock, so a profile load sees the job either running
     * or with its final status saved, never in between.
     */
    private fun mutateOwnedItem(
        owner: DownloadOwner,
        downloadId: String,
        handle: DownloadsTaskHandle,
        persist: Boolean = true,
        last: Boolean = false,
        transform: (DownloadItem) -> DownloadItem,
    ) {
        synchronized(profileLock) {
            if (!isActiveHandle(downloadId, handle, release = last)) return
            if (owner.generation != generation) return
            if (owner.profileId == loadedProfileId) {
                mutateItem(downloadId, persist, transform)
            } else if (persist) {
                synchronized(persistLock) {
                    val items = DownloadsCodec.decodeItems(DownloadsStorage.loadPayload(owner.profileId).orEmpty().trim())
                    var changed = false
                    val updated = items.map { item ->
                        if (item.id == downloadId) transform(item).also { if (it != item) changed = true } else item
                    }
                    if (changed) payloadSaver(owner.profileId, DownloadsCodec.encodeItems(updated))
                }
            }
        }
    }

    /** The download as its own profile's list has it now; null once a sign-out came after it started. */
    private fun ownedItem(owner: DownloadOwner, downloadId: String): DownloadItem? =
        synchronized(profileLock) {
            when {
                owner.generation != generation -> null
                owner.profileId == loadedProfileId -> _uiState.value.items.firstOrNull { it.id == downloadId }
                else -> DownloadsCodec.decodeItems(DownloadsStorage.loadPayload(owner.profileId).orEmpty().trim())
                    .firstOrNull { it.id == downloadId }
            }
        }

    /**
     * Starts [item]'s download for the profile and sign-in generation in [owner]; its progress,
     * completion and failure go to that profile's list. A retry passes the failed job's handle as
     * [replacing] and starts only while that handle is still registered: a pause, cancel or
     * sign-out that took it first wins, and no job is left running that nothing can stop. Any other
     * start is refused while the download has a registered job, so one file never gets two writers.
     * Returns whether it started.
     */
    private fun startDownload(
        item: DownloadItem,
        owner: DownloadOwner,
        attempt: Int = 1,
        replacing: DownloadsTaskHandle? = null,
    ): Boolean {
        val request = DownloadPlatformRequest(item)
        val progress = DownloadProgressThrottle()
        // Registered before the downloader starts, so no callback of this job can run before
        // its handle is known; a callback only removes its own handle, never a newer one.
        val handle = PendingDownloadHandle()
        val registered = synchronized(handlesLock) {
            if (owner.generation != generation) {
                false
            } else if (replacing != null && activeHandles[item.id] !== replacing) {
                false
            } else if (replacing == null && item.id in activeHandles) {
                false
            } else {
                activeHandles[item.id] = handle
                true
            }
        }
        if (!registered) return false

        handle.attach(DownloadsPlatformDownloader.start(
            request = request,
            onProgress = onProgress@ { downloadedBytes, totalBytes ->
                val step = progress.next(downloadedBytes, totalBytes)
                if (step == DownloadProgressThrottle.Step.Skip) return@onProgress
                mutateOwnedItem(owner, item.id, handle, persist = step == DownloadProgressThrottle.Step.PublishAndSave) { current ->
                    if (current.status != DownloadStatus.Downloading) {
                        current
                    } else {
                        current.copy(
                            downloadedBytes = downloadedBytes.coerceAtLeast(0L),
                            totalBytes = totalBytes?.takeIf { it > 0L },
                            updatedAtEpochMs = DownloadsClock.nowEpochMs(),
                            errorMessage = null,
                        )
                    }
                }
            },
            onSuccess = { localFileUri, totalBytes ->
                mutateOwnedItem(owner, item.id, handle, last = true) { current ->
                    if (current.status != DownloadStatus.Downloading) return@mutateOwnedItem current
                    current.copy(
                        status = DownloadStatus.Completed,
                        localFileUri = localFileUri,
                        downloadedBytes = if (totalBytes != null && totalBytes > 0L) {
                            totalBytes
                        } else {
                            current.downloadedBytes
                        },
                        totalBytes = totalBytes?.takeIf { it > 0L } ?: current.totalBytes,
                        errorMessage = null,
                        updatedAtEpochMs = DownloadsClock.nowEpochMs(),
                    )
                }
            },
            onFailure = onFailure@ { message ->
                val current = ownedItem(owner, item.id)
                if (current?.status == DownloadStatus.Downloading &&
                    attempt < MaxDownloadAttempts &&
                    startDownload(current, owner, attempt + 1, replacing = handle)
                ) {
                    return@onFailure
                }
                mutateOwnedItem(owner, item.id, handle, last = true) { current ->
                    if (current.status != DownloadStatus.Downloading) {
                        current
                    } else {
                        current.copy(
                            status = DownloadStatus.Failed,
                            errorMessage = message.ifBlank { runBlocking { getString(Res.string.download_failed) } },
                            updatedAtEpochMs = DownloadsClock.nowEpochMs(),
                        )
                    }
                }
            },
            onPaused = {
                mutateOwnedItem(owner, item.id, handle, last = true) { current ->
                    if (current.status != DownloadStatus.Downloading) return@mutateOwnedItem current
                    current.copy(status = DownloadStatus.Paused, errorMessage = null)
                }
            },
        ))
        return true
    }

    private fun takeActiveHandle(downloadId: String): DownloadsTaskHandle? =
        synchronized(handlesLock) { activeHandles.remove(downloadId) }

    /** Whether [handle] is still the download's registered one; [release] removes it when it is. */
    private fun isActiveHandle(downloadId: String, handle: DownloadsTaskHandle, release: Boolean): Boolean =
        synchronized(handlesLock) {
            val active = activeHandles[downloadId] === handle
            if (active && release) activeHandles.remove(downloadId)
            active
        }

    /** Changes one download; saves the list when [persist] and the item changed. */
    internal fun mutateItem(
        downloadId: String,
        persist: Boolean = true,
        transform: (DownloadItem) -> DownloadItem,
    ) {
        val changed = updateItems { items ->
            var itemChanged = false
            val updated = items.map { item ->
                if (item.id == downloadId) {
                    transform(item).also { if (it != item) itemChanged = true }
                } else {
                    item
                }
            }
            if (itemChanged) updated else items
        }
        if (changed && persist) {
            persist()
        }
    }

    private fun replaceItem(item: DownloadItem) {
        updateItems { items ->
            items.map { existing -> if (existing.id == item.id) item else existing }
        }
    }

    /**
     * The one place the downloads list changes. Atomic against the other threads that change it
     * (each running download reports on its own IO thread): [transform] can run more than once and
     * must have no side effects. Returning the same list leaves the state untouched.
     * Returns whether the list changed.
     */
    private fun updateItems(
        announceCompleted: Boolean = true,
        transform: (List<DownloadItem>) -> List<DownloadItem>,
    ): Boolean {
        var previous: List<DownloadItem> = emptyList()
        var next: List<DownloadItem> = emptyList()
        _uiState.update { state ->
            previous = state.items
            next = transform(state.items)
            if (next === state.items) state else DownloadsUiState(items = next)
        }
        if (next === previous) return false
        if (announceCompleted) {
            val previousStatuses = previous.associate { it.id to it.status }
            if (next.any { it.status == DownloadStatus.Completed && previousStatuses[it.id].let { status -> status != null && status != DownloadStatus.Completed } }) {
                _hasUnseenCompleted.value = true
            }
        }
        notifyLiveStatusPlatform()
        return true
    }

    private fun notifyLiveStatusPlatform() {
        runCatching {
            DownloadsLiveStatusPlatform.onItemsChanged(_uiState.value.items)
        }
    }

    /**
     * Saves the shown list under its own profile's key. Serialized, and each save reads the newest
     * list, so an older list never lands last. Saves nothing after a sign-out until the next load.
     */
    private fun persist() {
        synchronized(persistLock) {
            val profileId = loadedProfileId ?: return
            payloadSaver(
                profileId,
                DownloadsCodec.encodeItems(_uiState.value.items),
            )
        }
    }

    private fun nextDownloadId(nowEpochMs: Long): String {
        nextDownloadOrdinal += 1L
        return buildString {
            append(nowEpochMs.toString(36))
            append('_')
            append(nextDownloadOrdinal.toString(36))
        }
    }

    private fun normalizeCompletedLocalFileUri(item: DownloadItem): DownloadItem {
        if (item.status != DownloadStatus.Completed) return item
        val resolvedUri = DownloadsPlatformDownloader.resolveLocalFileUri(
            localFileUri = item.localFileUri,
            destinationFileName = item.fileName,
            directory = item.downloadDirectory,
        ) ?: return item
        return if (resolvedUri != item.localFileUri) {
            item.copy(localFileUri = resolvedUri)
        } else {
            item
        }
    }

    private fun DownloadItem.hasPlayableLocalFile(): Boolean =
        status == DownloadStatus.Completed &&
            DownloadsPlatformDownloader.resolveLocalFileUri(
                localFileUri = localFileUri,
                destinationFileName = fileName,
                directory = downloadDirectory,
            ) != null
}

/**
 * Thins out a download's progress reports (one per buffer read on desktop, about 128 per MB).
 * A report reaches the screen at most every [PublishIntervalMs] and only when the whole
 * percentage moves (or, with no known size, the byte count); the list is saved with it at most
 * every [SaveIntervalMs]. A new or changed total size is shown and saved at once. Status changes
 * do not pass through here: they are always shown and saved.
 */
internal class DownloadProgressThrottle(
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {
    enum class Step { Skip, Publish, PublishAndSave }

    private var lastPublishedAt: TimeMark? = null
    private var lastSavedAt: TimeMark? = null
    private var lastBytes = -1L
    private var lastPercent = -1L
    private var lastTotal: Long? = null
    private val lock = SynchronizedObject()

    fun next(downloadedBytes: Long, totalBytes: Long?): Step = synchronized(lock) { nextLocked(downloadedBytes, totalBytes) }

    private fun nextLocked(downloadedBytes: Long, totalBytes: Long?): Step {
        val total = totalBytes?.takeIf { it > 0L }
        val percent = total?.let { (downloadedBytes.coerceAtLeast(0L) * 100L) / it } ?: -1L
        val publishedAt = lastPublishedAt
        val totalChanged = publishedAt == null || total != lastTotal
        if (publishedAt != null && !totalChanged) {
            if (publishedAt.elapsedNow().inWholeMilliseconds < PublishIntervalMs) return Step.Skip
            val moved = if (total != null) percent != lastPercent else downloadedBytes != lastBytes
            if (!moved) return Step.Skip
        }
        lastPublishedAt = timeSource.markNow()
        lastBytes = downloadedBytes
        lastPercent = percent
        lastTotal = total
        val savedAt = lastSavedAt
        if (totalChanged || savedAt == null || savedAt.elapsedNow().inWholeMilliseconds >= SaveIntervalMs) {
            lastSavedAt = lastPublishedAt
            return Step.PublishAndSave
        }
        return Step.Publish
    }

    companion object {
        const val PublishIntervalMs = 250L
        const val SaveIntervalMs = 5_000L
    }
}

/**
 * The handle a download is registered under before its downloader starts. A cancel that comes
 * before the downloader's own handle is attached cancels that handle as soon as it arrives.
 */
private class PendingDownloadHandle : DownloadsTaskHandle {
    private val lock = SynchronizedObject()
    private var delegate: DownloadsTaskHandle? = null
    private var cancelled = false

    fun attach(handle: DownloadsTaskHandle) {
        val cancelNow = synchronized(lock) {
            delegate = handle
            cancelled
        }
        if (cancelNow) handle.cancel()
    }

    override fun cancel() {
        val current = synchronized(lock) {
            cancelled = true
            delegate
        }
        current?.cancel()
    }
}

/** The profile a download was started in, and the sign-in generation it belongs to. */
private class DownloadOwner(val profileId: Int, val generation: Long)

@Serializable
private data class StoredDownloadsPayload(
    val items: List<DownloadItem> = emptyList(),
)

private object DownloadsCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun decodeItems(payload: String): List<DownloadItem> =
        runCatching {
            json.decodeFromString<StoredDownloadsPayload>(payload).items
        }.getOrDefault(emptyList())

    fun encodeItems(items: Collection<DownloadItem>): String =
        json.encodeToString(
            StoredDownloadsPayload(
                items = items.toList(),
            ),
        )
}

private fun sanitizeRequestHeaders(headers: Map<String, String>?): Map<String, String> =
    headers
        .orEmpty()
        .mapNotNull { (key, value) ->
            val normalizedKey = key.trim()
            val normalizedValue = value.trim()
            if (
                normalizedKey.isBlank() ||
                normalizedValue.isBlank() ||
                normalizedKey.equals("Accept-Encoding", ignoreCase = true) ||
                normalizedKey.equals("Range", ignoreCase = true)
            ) {
                null
            } else {
                normalizedKey to normalizedValue
            }
        }
        .toMap()

private fun sanitizeResponseHeaders(headers: Map<String, String>?): Map<String, String> =
    headers
        .orEmpty()
        .mapNotNull { (key, value) ->
            val normalizedKey = key.trim()
            val normalizedValue = value.trim()
            if (normalizedKey.isBlank() || normalizedValue.isBlank()) {
                null
            } else {
                normalizedKey to normalizedValue
            }
        }
        .toMap()

private fun buildLogicalKey(
    parentMetaId: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
): String = if (seasonNumber != null && episodeNumber != null) {
    "${parentMetaId.trim()}|$seasonNumber|$episodeNumber"
} else {
    "${parentMetaId.trim()}|movie"
}

private fun buildFileName(
    title: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    fallbackTitle: String,
    sourceUrl: String,
    downloadId: String,
): String {
    val baseTitle = if (seasonNumber != null && episodeNumber != null) {
        buildString {
            append(title)
            append(" S")
            append(seasonNumber.toString().padStart(2, '0'))
            append('E')
            append(episodeNumber.toString().padStart(2, '0'))
            if (!episodeTitle.isNullOrBlank()) {
                append(' ')
                append(episodeTitle)
            }
        }
    } else {
        title.ifBlank { fallbackTitle }
    }

    val extension = sourceUrl.fileExtensionFromUrl()
    return buildString {
        append(baseTitle.sanitizeFileName().ifBlank { "download" }.take(92))
        append('_')
        append(downloadId)
        append('.')
        append(extension)
    }
}

private fun String.sanitizeFileName(): String =
    trim().replace(Regex("[^A-Za-z0-9._ -]"), "_")

private fun String.fileExtensionFromUrl(): String {
    val withoutQuery = substringBefore('?').substringBefore('#')
    val suffix = withoutQuery.substringAfterLast('.', missingDelimiterValue = "")
        .lowercase()
        .trim()

    return if (suffix.length in 2..5 && suffix.all { it.isLetterOrDigit() }) {
        suffix
    } else {
        "mp4"
    }
}

private fun String.isSupportedDownloadUrl(): Boolean {
    val normalized = trim().lowercase()
    if (normalized.startsWith("magnet:")) return false
    if (normalized.endsWith(".m3u8") || normalized.contains(".m3u8?")) return false
    if (normalized.endsWith(".mpd") || normalized.contains(".mpd?")) return false
    if (normalized.endsWith(".torrent") || normalized.contains(".torrent?")) return false
    return normalized.startsWith("http://") || normalized.startsWith("https://")
}
