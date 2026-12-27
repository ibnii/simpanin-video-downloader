package com.downloader.app.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import com.downloader.app.ui.collection.PlatformCollection
import com.downloader.app.ui.collection.buildCollection
import com.downloader.app.ui.common.message
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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
        val onlyWatched: Boolean = false,
    ) : DeleteConfirmation

    /** Every failed or canceled record of a section. None of them has a file. */
    data class Section(val section: DownloadSection, val ids: List<Long>) : DeleteConfirmation
}

data class DownloadsUiState(
    val isLoading: Boolean = true,
    val feed: DownloadsFeed = DownloadsFeed(),
    /** Null while the search field is closed. */
    val query: String? = null,
    val showAllFinished: Boolean = false,
    val movingIds: Set<Long> = emptySet(),
    val confirmDelete: DeleteConfirmation? = null,
)

sealed interface DownloadsEvent {
    data class Message(val text: String) : DownloadsEvent
    data class Open(val media: StoredMedia) : DownloadsEvent
    data class Share(val media: StoredMedia) : DownloadsEvent
}

class DownloadsViewModel(
    repository: DownloadRepository,
    private val storage: MediaStorage,
    private val appScope: CoroutineScope,
    private val onCancel: suspend (List<Long>) -> Unit,
    private val onRetry: suspend (List<Long>) -> Unit,
    private val onDelete: suspend (Long) -> Unit,
    private val onMove: suspend (Long, Boolean) -> Unit,
) : ViewModel() {

    private data class Filter(val platform: Platform? = null, val query: String? = null, val showAllFinished: Boolean = false)

    private val filter = MutableStateFlow(Filter())
    private val expandedGroups = MutableStateFlow<Set<String>>(emptySet())
    private val movingIds = MutableStateFlow<Set<Long>>(emptySet())
    private val confirmDelete = MutableStateFlow<DeleteConfirmation?>(null)

    private val _events = Channel<DownloadsEvent>(Channel.BUFFERED)
    val events: Flow<DownloadsEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<DownloadsUiState> = combine(
        repository.observeAll(),
        filter,
        expandedGroups,
        movingIds,
        confirmDelete,
    ) { records, filter, expanded, moving, confirm ->
        DownloadsUiState(
            isLoading = false,
            feed = buildDownloadsFeed(
                records = records,
                selectedPlatform = filter.platform,
                expandedGroups = expanded,
                query = filter.query.orEmpty(),
                finishedLimit = if (filter.showAllFinished || !filter.query.isNullOrBlank()) Int.MAX_VALUE else FINISHED_LIMIT,
            ),
            query = filter.query,
            showAllFinished = filter.showAllFinished,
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
    val collection: StateFlow<List<PlatformCollection>?> = repository.observeAll()
        .map(::buildCollection)
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            repository.observeAll()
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
        launchSafely { onCancel(ids) }
    }

    fun retry(ids: List<Long>) {
        if (ids.isEmpty()) return
        launchSafely { onRetry(ids) }
    }

    fun deleteFromHistory(id: Long) {
        launchSafely { onDelete(id) }
    }

    fun requestDeleteRecord(record: DownloadRecord) {
        confirmDelete.value = DeleteConfirmation.Single(record.id, record.spec.title)
    }

    fun requestDeleteGroup(group: DownloadListItem.Group) {
        confirmDelete.value = DeleteConfirmation.Group(
            groupKey = group.groupKey,
            title = group.title,
            allIds = group.allIds,
            doneCount = group.doneCount,
        )
    }

    fun requestClearSection(section: DownloadSection, ids: List<Long>) {
        if (ids.isNotEmpty()) confirmDelete.value = DeleteConfirmation.Section(section, ids)
    }

    /** Only what is saved on the phone; episodes still waiting or failed stay in Riwayat. */
    fun requestDeleteEpisodes(title: String, episodes: List<DownloadRecord>, onlyWatched: Boolean = false) {
        confirmDelete.value = DeleteConfirmation.Group(
            groupKey = title,
            title = title,
            allIds = episodes.map { it.id },
            doneCount = episodes.size,
            onlyWatched = onlyWatched,
        )
    }

    fun dismissDeleteDialog() {
        confirmDelete.value = null
    }

    fun confirmDelete() {
        val target = confirmDelete.value ?: return
        confirmDelete.value = null
        if (target is DeleteConfirmation.Group) {
            expandedGroups.update { it - target.groupKey }
        }
        appScope.launch {
            when (target) {
                is DeleteConfirmation.Single -> runCatchingDownloadError {
                    withContext(Dispatchers.IO) { onDelete(target.id) }
                }
                is DeleteConfirmation.Group -> deleteAll(target.allIds)
                is DeleteConfirmation.Section -> deleteAll(target.ids)
            }
        }
    }

    private suspend fun deleteAll(ids: List<Long>) {
        var failedCount = 0
        var firstError: DownloadError? = null
        for (id in ids) {
            try {
                withContext(Dispatchers.IO) { onDelete(id) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadException) {
                failedCount++
                if (firstError == null) firstError = e.error
            } catch (_: Exception) {
                failedCount++
                if (firstError == null) firstError = DownloadError.UNKNOWN
            }
        }
        if (failedCount == 1) {
            _events.trySend(DownloadsEvent.Message((firstError ?: DownloadError.UNKNOWN).message()))
        } else if (failedCount > 1) {
            val reason = (firstError ?: DownloadError.UNKNOWN).message()
            _events.trySend(DownloadsEvent.Message("$failedCount file gagal dihapus. $reason"))
        }
    }

    fun move(id: Long, toGallery: Boolean) {
        if (!tryStartMoving(id)) return
        appScope.launch {
            try {
                withContext(Dispatchers.IO) { onMove(id, toGallery) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadException) {
                _events.trySend(DownloadsEvent.Message(e.error.message()))
            } catch (_: Exception) {
                _events.trySend(DownloadsEvent.Message(DownloadError.UNKNOWN.message()))
            } finally {
                movingIds.update { it - id }
            }
        }
    }

    /** One at a time, because each move copies a whole file. */
    fun moveAll(ids: List<Long>, toGallery: Boolean) {
        val own = ids.filter(::tryStartMoving)
        appScope.launch {
            val errors = mutableListOf<DownloadError>()
            try {
                for (id in own) {
                    try {
                        withContext(Dispatchers.IO) { onMove(id, toGallery) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: DownloadException) {
                        errors += e.error
                    } catch (_: Exception) {
                        errors += DownloadError.UNKNOWN
                    }
                    movingIds.update { it - id }
                }
            } finally {
                movingIds.update { it - own.toSet() }
            }
            if (errors.isNotEmpty()) {
                _events.trySend(DownloadsEvent.Message("${errors.size} file gagal dipindahkan. ${errors.first().message()}"))
            }
        }
    }

    fun openMedia(media: StoredMedia) = verifyAndEmit(media) { DownloadsEvent.Open(it) }

    fun shareMedia(media: StoredMedia) = verifyAndEmit(media) { DownloadsEvent.Share(it) }

    private fun verifyAndEmit(media: StoredMedia, event: (StoredMedia) -> DownloadsEvent) {
        viewModelScope.launch {
            try {
                val exists = withContext(Dispatchers.IO) { storage.exists(media) }
                if (exists) {
                    _events.send(event(media))
                } else {
                    _events.send(DownloadsEvent.Message("File sudah tidak ada di HP ini"))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadException) {
                _events.send(DownloadsEvent.Message(e.error.message()))
            } catch (_: Exception) {
                _events.send(DownloadsEvent.Message(DownloadError.UNKNOWN.message()))
            }
        }
    }

    private fun tryStartMoving(id: Long): Boolean {
        var added = false
        movingIds.update { current ->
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
