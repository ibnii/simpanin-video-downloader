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
    /** Returns the ids of the downloads, in the same order. */
    suspend fun enqueue(specs: List<DownloadSpec>): List<Long>
}

enum class SaveState { NONE, SAVING, SAVED }

/** Addresses of the statuses whose file is on the phone. */
internal fun savedStatusUris(records: List<DownloadRecord>): Set<String> = records
    .filter { it.spec.platform == Platform.WHATSAPP && it.status == DownloadStatus.DONE && it.media != null }
    .mapTo(HashSet()) { it.spec.sourceUrl }

/** Addresses of the statuses on their way, which may still fail. */
internal fun savingStatusUris(records: List<DownloadRecord>): Set<String> = records
    .filter { it.spec.platform == Platform.WHATSAPP && it.status in ON_THEIR_WAY }
    .mapTo(HashSet()) { it.spec.sourceUrl }

private val ON_THEIR_WAY = setOf(DownloadStatus.QUEUED, DownloadStatus.RUNNING)

data class StatusUiState(
    val installedAccounts: List<WhatsAppAccount> = emptyList(),
    val selectedAccount: WhatsAppAccount? = null,
    val hasAccess: Boolean = false,
    val items: List<StatusItem> = emptyList(),
    /** May hold addresses that are not in [items], and so may [savingUris]. */
    val savedUris: Set<String> = emptySet(),
    /** On their way and not saved before. */
    val savingUris: Set<String> = emptySet(),
    val filter: StatusFilter = StatusFilter.ALL,
    val selectedUris: Set<String> = emptySet(),
    val isSelectionMode: Boolean = false,
    val previewItem: StatusItem? = null,
    /** Shown in the preview itself, which covers the messages of the main screen. */
    val previewError: String? = null,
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

    fun saveState(item: StatusItem): SaveState = when (item.uri) {
        in savedUris -> SaveState.SAVED
        in savingUris -> SaveState.SAVING
        else -> SaveState.NONE
    }

    /** False when only statuses that are saved or on their way are left to pick. */
    val canSelectMore: Boolean
        get() = visibleItems.any { saveState(it) == SaveState.NONE && it.uri !in selectedUris }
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

    private var records: List<DownloadRecord> = emptyList()
    /** Downloads started here whose outcome is not known yet. */
    private val watchedIds = HashSet<Long>()
    /** Address by id of downloads that [records] does not hold yet, because it follows a moment later. */
    private val startingUris = HashMap<Long, String>()

    init {
        viewModelScope.launch {
            downloads.conflate()
                .map { all -> all.filter { it.spec.platform == Platform.WHATSAPP } }
                .flowOn(ioDispatcher)
                .collect {
                    records = it
                    onRecordsChange()
                }
        }
    }

    private fun onRecordsChange() {
        records.forEach { startingUris.remove(it.id) }
        val failed = records.filter { it.id in watchedIds && it.status == DownloadStatus.FAILED }
        records.forEach { if (it.status !in ON_THEIR_WAY) watchedIds.remove(it.id) }
        val saved = savedStatusUris(records)
        val saving = savingStatusUris(records) + startingUris.values - saved
        _state.update { current ->
            val updated = current.copy(savedUris = saved, savingUris = saving)
            when {
                failed.isEmpty() -> updated
                current.previewItem == null -> updated.copy(message = failedMessage(failed))
                failed.singleOrNull()?.spec?.sourceUrl == current.previewItem.uri ->
                    updated.copy(previewError = failed.single().reason())
                else -> updated.copy(previewError = failedMessage(failed))
            }
        }
    }

    private fun failedMessage(failed: List<DownloadRecord>): String {
        val what = failed.singleOrNull()?.spec?.title ?: "${failed.size} status"
        return "$what gagal disimpan. ${failed.first().reason()}"
    }

    private fun DownloadRecord.reason(): String = (error ?: DownloadError.UNKNOWN).message()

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
                // Until it is read, nothing is known about the access to this account.
                hasLoaded = false,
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
            _state.update { it.copy(previewItem = item, previewError = null) }
        }
    }

    /** The preview was swiped to another status. */
    fun onPreviewChange(item: StatusItem) {
        _state.update { current ->
            if (current.previewItem == null || current.previewItem.uri == item.uri) current
            else current.copy(previewItem = item, previewError = null)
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
            val unsavedUris = visibleUris - current.savedUris - current.savingUris
            when {
                visibleUris.isEmpty() -> current
                unsavedUris.isEmpty() -> current.copy(message = ALL_SAVED_MESSAGE)
                else -> current.copy(isSelectionMode = true, selectedUris = current.selectedUris + unsavedUris)
            }
        }
    }

    fun clearSelection() {
        _state.update { it.copy(isSelectionMode = false, selectedUris = emptySet()) }
    }

    fun closePreview() {
        _state.update { it.copy(previewItem = null, previewError = null) }
    }

    fun saveSelected() {
        val current = _state.value
        if (current.isSaving) return
        val itemsToSave = current.visibleItems.filter { it.uri in current.selectedUris }
        if (itemsToSave.isEmpty()) return
        enqueueItems(itemsToSave, fromPreview = false)
    }

    fun savePreview() {
        val current = _state.value
        if (current.isSaving) return
        val item = current.previewItem ?: return
        if (current.saveState(item) != SaveState.NONE) return
        enqueueItems(listOf(item), fromPreview = true)
    }

    private fun enqueueItems(items: List<StatusItem>, fromPreview: Boolean) {
        _state.update { it.copy(isSaving = true, previewError = null) }
        viewModelScope.launch {
            try {
                val toGallery = Platform.WHATSAPP in settingsRepository.settings.first().galleryPlatforms
                val specs = items.map { DownloadSpecs.status(it, toGallery) }
                val ids = enqueuer.enqueue(specs)
                _state.update { current ->
                    current.copy(
                        isSaving = false,
                        selectedUris = if (fromPreview) current.selectedUris else emptySet(),
                        isSelectionMode = fromPreview && current.isSelectionMode,
                        // The preview marks its own status instead.
                        message = if (fromPreview) current.message else "Menyimpan ${items.size} status",
                    )
                }
                watchedIds += ids
                ids.zip(items).forEach { (id, item) -> startingUris[id] = item.uri }
                onRecordsChange()
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadException) {
                onSaveFailed(e.error, fromPreview)
            } catch (_: Exception) {
                onSaveFailed(DownloadError.UNKNOWN, fromPreview)
            }
        }
    }

    private fun onSaveFailed(error: DownloadError, fromPreview: Boolean) {
        _state.update {
            if (fromPreview && it.previewItem != null) it.copy(isSaving = false, previewError = error.message())
            else it.copy(isSaving = false, message = error.message())
        }
    }

    companion object {
        const val INVALID_FOLDER_MESSAGE =
            "Folder yang dipilih bukan folder status. Coba lagi tanpa pindah folder."
        const val ALL_SAVED_MESSAGE = "Semua status di sini sudah atau sedang disimpan"
    }
}
