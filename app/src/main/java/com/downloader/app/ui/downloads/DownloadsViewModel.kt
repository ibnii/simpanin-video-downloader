package com.downloader.app.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.dramaKey
import com.downloader.app.ui.collection.PictureRatios
import com.downloader.app.ui.collection.PlatformCollection
import com.downloader.app.ui.collection.buildCollection
import com.downloader.app.ui.common.deleteFailedMessage
import com.downloader.app.ui.common.message
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface DeleteConfirmation {
    data class Single(val id: Long, val title: String) : DeleteConfirmation
    data class Group(
        val groupKey: String,
        val title: String,
        val allIds: List<Long>,
        val doneCount: Int,
        val scope: DeleteScope = DeleteScope.ALL,
        /** 0 when it is not known. */
        val sizeBytes: Long = 0,
    ) : DeleteConfirmation

    /**
     * Files chosen in Koleksi. [dramas] is how many dramas go with all their episodes, and [moving] how many episodes
     * of chosen dramas stay because they are being moved.
     */
    data class Files(val ids: List<Long>, val sizeBytes: Long, val dramas: Int, val moving: Int) : DeleteConfirmation

    /** Every failed or canceled record of a section. None of them has a file. */
    data class Section(val section: DownloadSection, val ids: List<Long>) : DeleteConfirmation
}

/** Which episodes of a drama are deleted. */
enum class DeleteScope { ALL, WATCHED, CHOSEN }

data class DownloadsUiState(
    val isLoading: Boolean = true,
    val feed: DownloadsFeed = DownloadsFeed(),
    /** Null while the search field is closed. */
    val query: String? = null,
    val showAllFinished: Boolean = false,
    /** More finished entries are listed than without [showAllFinished]. */
    val canShowFewer: Boolean = false,
    val movingIds: Set<Long> = emptySet(),
    val confirmDelete: DeleteConfirmation? = null,
)

sealed interface DownloadsEvent {
    data class Message(val text: String) : DownloadsEvent
    data class Open(val media: StoredMedia) : DownloadsEvent
    data class Share(val media: StoredMedia) : DownloadsEvent
    data class ShareAll(val media: List<StoredMedia>) : DownloadsEvent

    /** One download was canceled, and can be started again. */
    data class Canceled(val id: Long) : DownloadsEvent

    /** [ids] were moved into the gallery, or out of it. [failed] others were not, the first one because of [error]. */
    data class Moved(
        val ids: List<Long>,
        val toGallery: Boolean,
        val failed: Int = 0,
        val error: DownloadError? = null,
    ) : DownloadsEvent
}

class DownloadsViewModel(
    private val repository: DownloadRepository,
    /** Like the repository, but without the downloads whose file is gone. */
    present: Flow<List<DownloadRecord>>,
    /** Like the repository, but finished downloads whose file is gone have no media. */
    history: Flow<List<DownloadRecord>>,
    private val storage: MediaStorage,
    private val appScope: CoroutineScope,
    private val onCancel: suspend (List<Long>) -> Unit,
    private val onRetry: suspend (List<Long>) -> Unit,
    private val onDelete: suspend (Long) -> Unit,
    private val onMove: suspend (Long, Boolean) -> Unit,
    private val onFileMissing: () -> Unit,
) : ViewModel() {

    private data class Filter(val platform: Platform? = null, val query: String? = null, val showAllFinished: Boolean = false)

    private val filter = MutableStateFlow(Filter())
    private val expandedGroups = MutableStateFlow<Set<String>>(emptySet())
    private val _movingIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _deleteConfirmation = MutableStateFlow<DeleteConfirmation?>(null)

    /** As in [uiState], for a screen that should not follow every percent of a download. */
    val movingIds: StateFlow<Set<Long>> = _movingIds.asStateFlow()

    /** As in [uiState]. What the user is asked to confirm. */
    val deleteConfirmation: StateFlow<DeleteConfirmation?> = _deleteConfirmation.asStateFlow()

    /** Kept here so that Koleksi has the right shapes at once when it is opened again. */
    val ratios = PictureRatios()

    private var opening: Job? = null

    private val _events = Channel<DownloadsEvent>(Channel.BUFFERED)
    val events: Flow<DownloadsEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<DownloadsUiState> = combine(
        history.conflate(),
        filter,
        expandedGroups,
        _movingIds,
        _deleteConfirmation,
    ) { records, filter, expanded, moving, confirm ->
        val feed = buildDownloadsFeed(
            records = records,
            selectedPlatform = filter.platform,
            expandedGroups = expanded,
            query = filter.query.orEmpty(),
            finishedLimit = if (filter.showAllFinished || !filter.query.isNullOrBlank()) Int.MAX_VALUE else FINISHED_LIMIT,
        )
        DownloadsUiState(
            isLoading = false,
            feed = feed,
            query = filter.query,
            showAllFinished = filter.showAllFinished,
            canShowFewer = filter.showAllFinished && filter.query.isNullOrBlank() && feed.finished > FINISHED_LIMIT,
            movingIds = moving,
            confirmDelete = confirm,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DownloadsUiState(),
        )

    /** Finished files by platform, or null until the first load. */
    val collection: StateFlow<List<PlatformCollection>?> = present
        .conflate()
        // Only these count, and the percent of a running download does not change them.
        .map { records -> records.filter { it.status == DownloadStatus.DONE } }
        .distinctUntilChanged()
        .map(::buildCollection)
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            repository.observeAll()
                .conflate()
                .map { records -> records.mapTo(mutableSetOf()) { it.spec.platform } }
                .distinctUntilChanged()
                .flowOn(Dispatchers.Default)
                .collect { present ->
                    filter.update { if (it.platform in present) it else it.copy(platform = null) }
                }
        }
    }

    fun selectPlatform(platform: Platform?) {
        filter.update { it.copy(platform = platform.takeIf { _ -> it.platform != platform }) }
    }

    fun search(query: String?) {
        filter.update { it.copy(query = query) }
    }

    fun toggleShowAllFinished() {
        filter.update { it.copy(showAllFinished = !it.showAllFinished) }
    }

    fun toggleGroup(groupKey: String) {
        expandedGroups.update { current ->
            if (groupKey in current) current - groupKey else current + groupKey
        }
    }

    fun cancel(ids: List<Long>) {
        if (ids.isEmpty()) return
        launchSafely {
            onCancel(ids)
            val id = ids.singleOrNull() ?: return@launchSafely
            // It may have finished just before.
            if (repository.get(id)?.status == DownloadStatus.CANCELED) _events.trySend(DownloadsEvent.Canceled(id))
        }
    }

    fun retry(ids: List<Long>) {
        if (ids.isEmpty()) return
        launchSafely { onRetry(ids) }
    }

    fun deleteFromHistory(id: Long) {
        appScope.launch { deleteAll(listOf(id)) }
    }

    fun requestDeleteRecord(record: DownloadRecord) {
        _deleteConfirmation.value = DeleteConfirmation.Single(record.id, record.spec.title)
    }

    fun requestDeleteGroup(group: DownloadListItem.Group) {
        _deleteConfirmation.value = DeleteConfirmation.Group(
            groupKey = group.groupKey,
            title = group.title,
            allIds = group.allIds,
            doneCount = group.doneCount,
        )
    }

    fun requestClearSection(section: DownloadSection, ids: List<Long>) {
        if (ids.isNotEmpty()) _deleteConfirmation.value = DeleteConfirmation.Section(section, ids)
    }

    /** Only what is saved on the phone; episodes still waiting or failed stay in Riwayat. */
    fun requestDeleteEpisodes(title: String, episodes: List<DownloadRecord>, scope: DeleteScope = DeleteScope.ALL) {
        _deleteConfirmation.value = DeleteConfirmation.Group(
            groupKey = episodes.firstOrNull()?.let { dramaKey(it.spec.platform, title) } ?: title,
            title = title,
            allIds = episodes.map { it.id },
            doneCount = episodes.size,
            scope = scope,
            sizeBytes = episodes.sumOf { it.media?.sizeBytes ?: 0L },
        )
    }

    fun requestDeleteFiles(records: List<DownloadRecord>, dramas: Int, moving: Int) {
        if (records.isEmpty()) return
        _deleteConfirmation.value = DeleteConfirmation.Files(
            ids = records.map { it.id },
            sizeBytes = records.sumOf { it.media?.sizeBytes ?: 0L },
            dramas = dramas,
            moving = moving,
        )
    }

    fun dismissDeleteDialog() {
        _deleteConfirmation.value = null
    }

    fun confirmDelete() {
        val target = _deleteConfirmation.value ?: return
        _deleteConfirmation.value = null
        if (target is DeleteConfirmation.Group) {
            expandedGroups.update { it - target.groupKey }
        }
        appScope.launch {
            when (target) {
                is DeleteConfirmation.Single -> deleteAll(listOf(target.id))
                is DeleteConfirmation.Group -> deleteAll(target.allIds)
                is DeleteConfirmation.Files -> deleteAll(target.ids)
                is DeleteConfirmation.Section -> deleteAll(target.ids)
            }
        }
    }

    private suspend fun deleteAll(ids: List<Long>) {
        var failedCount = 0
        for (id in ids) {
            try {
                withContext(Dispatchers.IO) { onDelete(id) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failedCount++
            }
        }
        if (failedCount > 0) _events.trySend(DownloadsEvent.Message(deleteFailedMessage(failedCount)))
    }

    fun move(id: Long, toGallery: Boolean) {
        if (!tryStartMoving(id)) return
        appScope.launch {
            try {
                withContext(Dispatchers.IO) { onMove(id, toGallery) }
                // Leaving the gallery has a consequence, and the file can no longer be seen where it was.
                if (!toGallery) _events.trySend(DownloadsEvent.Moved(listOf(id), toGallery = false))
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadException) {
                _events.trySend(DownloadsEvent.Message(e.error.message()))
            } catch (_: Exception) {
                _events.trySend(DownloadsEvent.Message(DownloadError.UNKNOWN.message()))
            } finally {
                _movingIds.update { it - id }
            }
        }
    }

    /** One at a time, because each move copies a whole file. */
    fun moveAll(ids: List<Long>, toGallery: Boolean) {
        val own = ids.filter(::tryStartMoving)
        if (own.isEmpty()) return
        val waiting = own.toMutableSet()
        appScope.launch {
            val errors = mutableListOf<DownloadError>()
            val moved = mutableListOf<Long>()
            try {
                for (id in own) {
                    try {
                        withContext(Dispatchers.IO) { onMove(id, toGallery) }
                        moved += id
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: DownloadException) {
                        errors += e.error
                    } catch (_: Exception) {
                        errors += DownloadError.UNKNOWN
                    }
                    waiting -= id
                    _movingIds.update { it - id }
                }
            } finally {
                // The others may be moving again by now, because the user changed their mind.
                _movingIds.update { it - waiting }
            }
            _events.trySend(
                if (moved.isEmpty()) {
                    DownloadsEvent.Message("${errors.size} file gagal dipindahkan. ${errors.first().message()}")
                } else {
                    DownloadsEvent.Moved(moved, toGallery, errors.size, errors.firstOrNull())
                },
            )
        }
    }

    /** A second press while the first one is still being checked would open another player on top. */
    fun openMedia(media: StoredMedia) {
        if (opening?.isActive == true) return
        opening = verifyAndEmit(media) { DownloadsEvent.Open(it) }
    }

    fun shareMedia(media: StoredMedia) {
        verifyAndEmit(media) { DownloadsEvent.Share(it) }
    }

    /** Leaves out the files that are gone. */
    fun shareAll(media: List<StoredMedia>) {
        if (media.size > MAX_SHARED) {
            _events.trySend(DownloadsEvent.Message("Paling banyak $MAX_SHARED file sekali bagikan. Kurangi pilihannya."))
            return
        }
        if (media.isEmpty()) return
        launchReporting {
            val present = withContext(Dispatchers.IO) { media.filter { storage.exists(it) } }
            val missing = media.size - present.size
            if (missing > 0) {
                onFileMissing()
                _events.send(DownloadsEvent.Message("$missing file sudah tidak ada di HP ini, jadi tidak ikut dibagikan"))
            }
            if (present.isNotEmpty()) _events.send(DownloadsEvent.ShareAll(present))
        }
    }

    private fun verifyAndEmit(media: StoredMedia, event: (StoredMedia) -> DownloadsEvent) = launchReporting {
        val exists = withContext(Dispatchers.IO) { storage.exists(media) }
        if (exists) {
            _events.send(event(media))
        } else {
            onFileMissing()
            _events.send(DownloadsEvent.Message("File sudah tidak ada di HP ini"))
        }
    }

    private fun launchReporting(block: suspend () -> Unit): Job = viewModelScope.launch { runCatchingDownloadError(block) }

    private fun tryStartMoving(id: Long): Boolean {
        var added = false
        _movingIds.update { current ->
            if (id in current) {
                added = false
                current
            } else {
                added = true
                current + id
            }
        }
        return added
    }

    private fun launchSafely(block: suspend () -> Unit) {
        appScope.launch {
            runCatchingDownloadError {
                withContext(Dispatchers.IO) { block() }
            }
        }
    }

    private suspend fun runCatchingDownloadError(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: DownloadException) {
            _events.trySend(DownloadsEvent.Message(e.error.message()))
        } catch (_: Exception) {
            _events.trySend(DownloadsEvent.Message(DownloadError.UNKNOWN.message()))
        }
    }
}

private const val FINISHED_LIMIT = 3

/** Android passes the addresses to the other app in one message of limited size, and refuses to send a larger one. */
internal const val MAX_SHARED = 100
