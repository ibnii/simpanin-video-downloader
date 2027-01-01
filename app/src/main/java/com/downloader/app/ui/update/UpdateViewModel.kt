package com.downloader.app.ui.update

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.update.AppRelease
import com.downloader.app.update.isNewer
import java.io.File
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class UpdateStatus { CHECKING, UP_TO_DATE, AVAILABLE, FAILED }

data class UpdateUiState(
    val installedVersion: String,
    /** Stays AVAILABLE while a known update is checked again, so it can still be installed. */
    val status: UpdateStatus = UpdateStatus.CHECKING,
    val isChecking: Boolean = false,
    val release: AppRelease? = null,
    /** Time of the last check that got an answer. */
    val checkedAt: LocalTime? = null,
    val error: String? = null,
    val isDownloading: Boolean = false,
    /** 0..100, or null while the size is unknown. */
    val progress: Int? = null,
    val downloaded: File? = null,
    /** Set once when a download finishes, so the installer opens by itself. */
    val openInstaller: Boolean = false,
    /** Whether to tell the user about [release] outside this page. */
    val isOffered: Boolean = false,
)

class UpdateViewModel(
    installedVersion: String,
    private val latest: suspend () -> AppRelease,
    private val download: suspend (AppRelease, (Int?) -> Unit) -> File,
    private val mayDownload: suspend () -> Boolean = { true },
    private val now: () -> LocalTime = LocalTime::now,
    private val elapsedMs: () -> Long = SystemClock::elapsedRealtime,
) : ViewModel() {
    private val _state = MutableStateFlow(UpdateUiState(installedVersion))
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var downloadJob: Job? = null
    /** The user asked for the update while it was being checked again. */
    private var isDownloadWanted = false
    private var hasEntered = false
    private var leftAt: Long? = null

    /** Like [check], and offers what it finds. Coming back from another app after a moment does not count as entering. */
    fun checkOnEntry() {
        val isBack = hasEntered && leftAt?.let { elapsedMs() - it < ENTRY_MS } != false
        hasEntered = true
        if (!isBack) check(isEntry = true)
    }

    fun onLeave() {
        leftAt = elapsedMs()
    }

    fun dismissOffer() = _state.update { it.copy(isOffered = false) }

    fun check() = check(isEntry = false)

    private fun check(isEntry: Boolean) {
        if (_state.value.isChecking || _state.value.isDownloading) return
        _state.update {
            it.copy(
                status = if (it.status == UpdateStatus.AVAILABLE) it.status else UpdateStatus.CHECKING,
                isChecking = true,
                // The page checks by itself when it opens, right after a download from the popup was refused.
                error = it.error.takeIf { error -> error == WIFI_ONLY },
            )
        }
        viewModelScope.launch {
            try {
                val release = latest()
                // The user may have connected to Wi-Fi or changed the setting since.
                val isRefused = _state.value.error == WIFI_ONLY && !mayDownload()
                _state.update { current ->
                    val available = isNewer(release.version, current.installedVersion)
                    current.copy(
                        status = if (available) UpdateStatus.AVAILABLE else UpdateStatus.UP_TO_DATE,
                        release = release,
                        checkedAt = now(),
                        error = if (isRefused) WIFI_ONLY else null,
                        downloaded = current.downloaded.takeIf { release == current.release },
                        // Without a file for this phone there is nothing to accept.
                        isOffered = available && release.apk != null && !isDownloadWanted && (isEntry || current.isOffered),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadException) {
                _state.update {
                    it.copy(
                        status = if (it.status == UpdateStatus.AVAILABLE) it.status else UpdateStatus.FAILED,
                        error = checkMessage(e.error),
                    )
                }
            } finally {
                _state.update { it.copy(isChecking = false) }
            }
            if (isDownloadWanted) {
                isDownloadWanted = false
                download()
            }
        }
    }

    fun download() {
        val current = _state.value
        val release = current.release ?: return
        if (current.isDownloading || current.status != UpdateStatus.AVAILABLE) return
        if (current.isChecking) {
            isDownloadWanted = true
            return
        }
        if (current.downloaded != null) {
            _state.update { it.copy(openInstaller = true) }
            return
        }
        _state.update { it.copy(isDownloading = true, progress = null, error = null) }
        val previous = downloadJob
        downloadJob = viewModelScope.launch {
            // Both would write the same file.
            previous?.join()
            if (!mayDownload()) {
                _state.update { it.copy(isDownloading = false, error = WIFI_ONLY) }
                return@launch
            }
            try {
                val file = download(release) { percent -> _state.update { it.copy(progress = percent) } }
                _state.update { it.copy(isDownloading = false, downloaded = file, openInstaller = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadException) {
                _state.update { it.copy(isDownloading = false, error = downloadMessage(e.error)) }
            }
        }
    }

    fun cancelDownload() {
        if (!_state.value.isDownloading) return
        downloadJob?.cancel()
        _state.update { it.copy(isDownloading = false, progress = null) }
    }

    fun onInstallerOpened() {
        _state.update { it.copy(openInstaller = false) }
    }

    private companion object {
        const val ENTRY_MS = 60 * 60_000L
        const val WIFI_ONLY = "“Hanya lewat Wi-Fi” sedang menyala. Sambungkan ke Wi-Fi, atau matikan di Pengaturan."
    }

    private fun checkMessage(error: DownloadError) = when (error) {
        DownloadError.NO_INTERNET -> "Tidak bisa menghubungi GitHub. Periksa internet, lalu coba lagi."
        DownloadError.RATE_LIMITED -> "GitHub menolak untuk sementara. Coba lagi nanti."
        DownloadError.NOT_FOUND -> "Belum ada rilis di GitHub."
        else -> "Jawaban GitHub tidak bisa dibaca. Coba lagi nanti."
    }

    private fun downloadMessage(error: DownloadError) = when (error) {
        DownloadError.NO_INTERNET -> "Unduhan terputus. Periksa internet, lalu coba lagi."
        DownloadError.STORAGE_FULL -> "Penyimpanan HP penuh. Kosongkan ruang, lalu coba lagi."
        else -> "Pembaruan gagal diunduh. Coba lagi nanti."
    }
}
