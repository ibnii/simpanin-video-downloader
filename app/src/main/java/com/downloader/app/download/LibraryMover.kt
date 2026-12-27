package com.downloader.app.download

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.SettingsRepository
import com.downloader.app.core.StoredMedia
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch

sealed interface MoveState {
    data object Idle : MoveState
    data class Running(val done: Int, val total: Int, val isStopping: Boolean = false) : MoveState
    data class Finished(val moved: Int, val failed: Int, val isStorageFull: Boolean = false) : MoveState
}

/** Brings shared files saved in an earlier folder to the current one. */
class LibraryMover(
    private val scope: CoroutineScope,
    private val repository: DownloadRepository,
    private val storage: MediaStorage,
    private val settings: SettingsRepository,
) {
    private val _state = MutableStateFlow<MoveState>(MoveState.Idle)
    val state: StateFlow<MoveState> = _state.asStateFlow()

    private val sharedFiles: Flow<Map<Long, StoredMedia>> = repository.observeAll().map { records ->
        records.filter { it.status == DownloadStatus.DONE }
            .mapNotNull { record -> record.media?.takeIf { it.inGallery }?.let { record.id to it } }
            .toMap()
    }.distinctUntilChanged()

    /** How many files can still be brought over. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val waiting: Flow<Int> = combine(sharedFiles, settings.settings.map { it.downloadFolder }.distinctUntilChanged()) { files, _ -> files }
        .mapLatest { files -> elsewhere(files).size }

    fun start() {
        val before = _state.value
        if (before is MoveState.Running || !_state.compareAndSet(before, MoveState.Running(0, 0))) return
        scope.launch {
            var moved = 0
            var failed = 0
            var isStorageFull = false
            try {
                val files = elsewhere(sharedFiles.first())
                for ((id, media) in files) {
                    if ((_state.value as? MoveState.Running)?.isStopping == true) break
                    _state.value = MoveState.Running(moved + failed, files.size)
                    try {
                        if (bring(id, media)) moved++ else failed++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: DownloadException) {
                        failed++
                        isStorageFull = e.error == DownloadError.STORAGE_FULL
                        if (isStorageFull) break
                    } catch (_: Exception) {
                        // The file stays where it was, and the rest can still move.
                        failed++
                    }
                }
            } finally {
                _state.value = MoveState.Finished(moved, failed, isStorageFull)
            }
        }
    }

    /** Takes effect after the current file. */
    fun stop() {
        val running = _state.value as? MoveState.Running ?: return
        _state.compareAndSet(running, running.copy(isStopping = true))
    }

    fun onResultSeen() {
        val finished = _state.value as? MoveState.Finished ?: return
        _state.compareAndSet(finished, MoveState.Idle)
    }

    private suspend fun elsewhere(files: Map<Long, StoredMedia>) =
        files.filterValues { !storage.isInCurrentFolder(it) && storage.exists(it) }

    /** The record points to the copy before the original goes, so the file is never lost halfway. */
    private suspend fun bring(id: Long, media: StoredMedia): Boolean {
        val copy = storage.copyToCurrentFolder(media)
        if (repository.get(id)?.media != media) {
            // Deleted or moved by the user in the meantime.
            storage.delete(copy)
            return false
        }
        repository.updateMedia(id, copy)
        storage.delete(media)
        if (!storage.exists(media)) return true
        repository.updateMedia(id, media)
        storage.delete(copy)
        return false
    }
}
