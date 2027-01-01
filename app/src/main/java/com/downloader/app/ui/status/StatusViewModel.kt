package com.downloader.app.ui.status

import android.net.Uri
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadSpecs
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import com.downloader.app.core.SettingsRepository
import com.downloader.app.core.StatusItem
import com.downloader.app.core.WhatsAppAccount
import com.downloader.app.core.WhatsAppStatusSource
import com.downloader.app.ui.common.message
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

enum class StatusFilter(val label: String) {
    ALL("Semua"),
    PHOTO("Foto"),
    VIDEO("Video"),
}

fun interface StatusEnqueuer {
    suspend fun enqueue(specs: List<DownloadSpec>)
}

/** Addresses of the statuses that are saved or on their way. */
internal fun savedStatusUris(records: List<DownloadRecord>): Set<String> = records
    .filter { it.spec.platform == Platform.WHATSAPP && it.status in SAVED_STATUSES }
    .mapTo(HashSet()) { it.spec.sourceUrl }

private val SAVED_STATUSES = setOf(DownloadStatus.DONE, DownloadStatus.QUEUED, DownloadStatus.RUNNING)

data class StatusUiState(
    val installedAccounts: List<WhatsAppAccount> = emptyList(),
    val selectedAccount: WhatsAppAccount? = null,
    val hasAccess: Boolean = false,
    val items: List<StatusItem> = emptyList(),
    /** Saved or on their way. May hold addresses that are not in [items]. */
    val savedUris: Set<String> = emptySet(),
    val filter: StatusFilter = StatusFilter.ALL,
    val selectedUris: Set<String> = emptySet(),
    val isSelectionMode: Boolean = false,
    val previewItem: StatusItem? = null,
    val isRefreshing: Boolean = false,
    val isSaving: Boolean = false,
    val hasLoaded: Boolean = false,
    val message: String? = null,
) {
    val visibleItems: List<StatusItem>
        get() = when (filter) {
            StatusFilter.ALL -> items
            StatusFilter.PHOTO -> items.filter { it.kind == MediaKind.IMAGE }
            StatusFilter.VIDEO -> items.filter { it.kind == MediaKind.VIDEO }
        }
}

class StatusViewModel(
    private val statusSource: WhatsAppStatusSource,
    private val settingsRepository: SettingsRepository,
    private val enqueuer: StatusEnqueuer,
    downloads: Flow<List<DownloadRecord>>,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _state = MutableStateFlow(StatusUiState())
    val state: StateFlow<StatusUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var loadVersion: Long = 0L

    init {
        viewModelScope.launch {
            downloads.conflate().map(::savedStatusUris).distinctUntilChanged().flowOn(ioDispatcher).collect { saved ->
                _state.update { it.copy(savedUris = saved) }
            }
        }
    }

    fun refresh(fromPull: Boolean = false) {
        val version = ++loadVersion
        loadJob?.cancel()
        if (fromPull) {
            _state.update { it.copy(isRefreshing = true) }
        }
        loadJob = viewModelScope.launch {
            try {
                val installed = withContext(ioDispatcher) {
                    WhatsAppAccount.entries.filter { statusSource.isInstalled(it) }
                }
                val currentAccount = _state.value.selectedAccount
                val targetAccount = when {
                    currentAccount != null && currentAccount in installed -> currentAccount
                    else -> installed.firstOrNull()
                }
                val hasAccess = targetAccount != null && withContext(ioDispatcher) {
                    statusSource.hasAccess(targetAccount)
                }
                val items = if (targetAccount != null && hasAccess) {
                    withContext(ioDispatcher) { statusSource.list(targetAccount) }
                } else {
                    emptyList()
                }
                if (version != loadVersion) return@launch
                _state.update { current ->
                    val accountChanged = current.selectedAccount != targetAccount
                    val validUris = items.mapTo(HashSet()) { it.uri }
                    val keptSelection = if (accountChanged) {
                        emptySet()
                    } else {
                        current.selectedUris.filterTo(HashSet()) { it in validUris }
                    }
                    val preview = if (accountChanged) {
                        null
                    } else {
                        current.previewItem?.takeIf { it.uri in validUris }
                    }
                    current.copy(
                        installedAccounts = installed,
                        selectedAccount = targetAccount,
                        hasAccess = hasAccess,
                        items = items,
                        selectedUris = keptSelection,
                        isSelectionMode = if (accountChanged) false else current.isSelectionMode && keptSelection.isNotEmpty(),
                        previewItem = preview,
                        isRefreshing = false,
                        hasLoaded = true,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadException) {
                if (version == loadVersion) {
                    _state.update {
                        it.copy(isRefreshing = false, hasLoaded = true, message = e.error.message())
                    }
                }
            } catch (_: Exception) {
                if (version == loadVersion) {
                    _state.update {
                        it.copy(
                            isRefreshing = false,
                            hasLoaded = true,
                            message = DownloadError.UNKNOWN.message(),
                        )
                    }
                }
            }
        }
    }

    fun selectAccount(account: WhatsAppAccount) {
        if (_state.value.selectedAccount == account) return
        _state.update {
            it.copy(
                selectedAccount = account,
                hasAccess = false,
                items = emptyList(),
                selectedUris = emptySet(),
                isSelectionMode = false,
                previewItem = null,
            )
        }
        refresh()
    }

    fun onFolderPicked(folder: Uri) {
        val account = _state.value.selectedAccount ?: return
        viewModelScope.launch {
            try {
                val granted = withContext(ioDispatcher) {
                    statusSource.grantAccess(account, folder)
                }
                if (granted) {
                    refresh()
                } else {
                    _state.update {
                        it.copy(message = INVALID_FOLDER_MESSAGE)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(message = DownloadError.UNKNOWN.message()) }
            }
        }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    fun selectFilter(filter: StatusFilter) {
        _state.update { current ->
            val filtered = current.copy(filter = filter)
            val visibleUris = filtered.visibleItems.mapTo(HashSet()) { it.uri }
            val keptSelection = current.selectedUris.filterTo(HashSet()) { it in visibleUris }
            filtered.copy(
                selectedUris = keptSelection,
                isSelectionMode = current.isSelectionMode && keptSelection.isNotEmpty(),
            )
        }
    }

    fun onItemClick(item: StatusItem) {
        val current = _state.value
        if (current.isSelectionMode) {
            toggleSelection(item)
        } else {
            _state.update { it.copy(previewItem = item) }
        }
    }

    fun onItemLongClick(item: StatusItem) {
        _state.update { current ->
            val updated = current.selectedUris + item.uri
            current.copy(isSelectionMode = true, selectedUris = updated, previewItem = null)
        }
    }

    fun toggleSelection(item: StatusItem) {
        _state.update { current ->
            val updated = if (item.uri in current.selectedUris) {
                current.selectedUris - item.uri
            } else {
                current.selectedUris + item.uri
            }
            current.copy(
                selectedUris = updated,
                isSelectionMode = updated.isNotEmpty(),
            )
        }
    }

    fun selectAll() {
        _state.update { current ->
            val visibleUris = current.visibleItems.mapTo(HashSet()) { it.uri }
            val unsavedUris = visibleUris - current.savedUris
            when {
                visibleUris.isEmpty() -> current
                unsavedUris.isEmpty() -> current.copy(message = ALL_SAVED_MESSAGE)
                else -> current.copy(isSelectionMode = true, selectedUris = unsavedUris)
            }
        }
    }

    fun clearSelection() {
        _state.update { it.copy(isSelectionMode = false, selectedUris = emptySet()) }
    }

    fun closePreview() {
        _state.update { it.copy(previewItem = null) }
    }

    fun saveSelected() {
        val current = _state.value
        if (current.isSaving) return
        val itemsToSave = current.visibleItems.filter { it.uri in current.selectedUris }
        if (itemsToSave.isEmpty()) return
        enqueueItems(itemsToSave, closePreview = false, exitSelection = true)
    }

    fun savePreview() {
        val current = _state.value
        if (current.isSaving) return
        val item = current.previewItem ?: return
        enqueueItems(listOf(item), closePreview = true, exitSelection = false)
    }

    private fun enqueueItems(
        items: List<StatusItem>,
        closePreview: Boolean,
        exitSelection: Boolean,
    ) {
        _state.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                val toGallery = Platform.WHATSAPP in settingsRepository.settings.first().galleryPlatforms
                val specs = items.map { DownloadSpecs.status(it, toGallery) }
                enqueuer.enqueue(specs)
                _state.update { current ->
                    current.copy(
                        isSaving = false,
                        previewItem = if (closePreview) null else current.previewItem,
                        selectedUris = if (exitSelection) emptySet() else current.selectedUris,
                        isSelectionMode = if (exitSelection) false else current.isSelectionMode,
                        message = "Menyimpan ${items.size} status",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadException) {
                _state.update { it.copy(isSaving = false, message = e.error.message()) }
            } catch (_: Exception) {
                _state.update { it.copy(isSaving = false, message = DownloadError.UNKNOWN.message()) }
            }
        }
    }

    companion object {
        const val INVALID_FOLDER_MESSAGE =
            "Folder yang dipilih bukan folder status. Coba lagi tanpa pindah folder."
        const val ALL_SAVED_MESSAGE = "Semua status di sini sudah disimpan"
    }
}
