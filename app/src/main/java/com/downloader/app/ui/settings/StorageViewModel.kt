package com.downloader.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.WatchHistory
import com.downloader.app.ui.collection.buildCollection
import com.downloader.app.ui.common.deleteFailedMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class DeleteProgress(val done: Int, val total: Int)

internal data class StorageUiState(
    /** Null until the first load. */
    val overview: StorageOverview? = null,
    /** Null while it is unknown. */
    val freeBytes: Long? = null,
    val confirmation: StorageDeletion? = null,
    /** Null while nothing is being deleted. */
    val deleting: DeleteProgress? = null,
)

internal class StorageViewModel(
    /** Without the downloads whose file is gone. */
    records: Flow<List<DownloadRecord>>,
    history: Flow<WatchHistory>,
    private val appScope: CoroutineScope,
    private val onDelete: suspend (Long) -> Unit,
    private val freeBytes: suspend () -> Long,
) : ViewModel() {
    private val free = MutableStateFlow<Long?>(null)
    private val confirmation = MutableStateFlow<StorageDeletion?>(null)
    private val deleting = MutableStateFlow<DeleteProgress?>(null)

    /** Keeps an older answer from replacing a newer one. */
    private val readingFree = Mutex()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    private val overview: Flow<StorageOverview> = combine(
        records
            .conflate()
            // Only these count, and the percent of a running download does not change them.
            .map { all -> all.filter { it.status == DownloadStatus.DONE } }
            .distinctUntilChanged()
            .map(::buildCollection),
        history.distinctUntilChanged(),
        ::storageOverview,
    ).flowOn(Dispatchers.Default)

    val uiState: StateFlow<StorageUiState> = combine(overview, free, confirmation, deleting, ::StorageUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StorageUiState())

    fun refreshFreeSpace() {
        viewModelScope.launch { readFreeSpace() }
    }

    fun ask(deletion: StorageDeletion) {
        if (deleting.value == null && deletion.batch.ids.isNotEmpty()) confirmation.value = deletion
    }

    fun dismiss() {
        confirmation.value = null
    }

    fun confirm() {
        val ids = confirmation.value?.batch?.ids ?: return
        confirmation.value = null
        deleting.value = DeleteProgress(0, ids.size)
        appScope.launch {
            val failedCount = try {
                deleteAll(ids)
            } finally {
                deleting.value = null
            }
            if (failedCount > 0) _messages.trySend(deleteFailedMessage(failedCount))
            readFreeSpace()
        }
    }

    /** Returns how many could not be deleted. */
    private suspend fun deleteAll(ids: List<Long>): Int {
        var failedCount = 0
        ids.forEachIndexed { index, id ->
            try {
                withContext(Dispatchers.IO) { onDelete(id) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failedCount++
            }
            deleting.value = DeleteProgress(index + 1, ids.size)
        }
        return failedCount
    }

    private suspend fun readFreeSpace() = readingFree.withLock {
        free.value = try {
            withContext(Dispatchers.IO) { freeBytes() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}
