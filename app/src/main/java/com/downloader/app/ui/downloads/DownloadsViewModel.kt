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
    ) : DeleteConfirmation
}

data class DownloadsUiState(
    val isLoading: Boolean = true,
    val feed: DownloadsFeed = DownloadsFeed(),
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

    private val selectedPlatform = MutableStateFlow<Platform?>(null)
    private val expandedGroups = MutableStateFlow<Set<String>>(emptySet())
    private val movingIds = MutableStateFlow<Set<Long>>(emptySet())
    private val confirmDelete = MutableStateFlow<DeleteConfirmation?>(null)

    private val _events = Channel<DownloadsEvent>(Channel.BUFFERED)
    val events: Flow<DownloadsEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<DownloadsUiState> = combine(
        repository.observeAll(),
        selectedPlatform,
        expandedGroups,
        movingIds,
        confirmDelete,
    ) { records, platform, expanded, moving, confirm ->
        DownloadsUiState(
            isLoading = false,
            feed = buildDownloadsFeed(records, platform, expanded),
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

    init {
        viewModelScope.launch {
            repository.observeAll()
                .map { records -> records.mapTo(mutableSetOf()) { it.spec.platform } }
                .distinctUntilChanged()
                .flowOn(Dispatchers.Default)
                .collect { present ->
                    val current = selectedPlatform.value
                    if (current != null && current !in present) {
                        selectedPlatform.value = null
                    }
                }
        }
    }

    fun selectPlatform(platform: Platform?) {
        selectedPlatform.update { current ->
            if (platform != null && current == platform) null else platform
        }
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
                is DeleteConfirmation.Group -> {
                    var failedCount = 0
                    var firstError: DownloadError? = null
                    for (id in target.allIds) {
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
            }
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
