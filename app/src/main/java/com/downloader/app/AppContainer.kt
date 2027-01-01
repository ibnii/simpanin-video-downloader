package com.downloader.app

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.downloader.app.core.AppSettings
import com.downloader.app.core.DownloadRepository
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaExtractor
import com.downloader.app.core.MediaStorage
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.core.PlaybackStore
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.SettingsRepository
import com.downloader.app.core.WaitReason
import com.downloader.app.core.WhatsAppStatusSource
import com.downloader.app.data.AppDatabase
import com.downloader.app.data.DataStorePlaybackStore
import com.downloader.app.data.DataStoreSettingsRepository
import com.downloader.app.data.RoomDownloadRepository
import com.downloader.app.download.DownloadManager
import com.downloader.app.download.DownloadRound
import com.downloader.app.download.DownloadRunner
import com.downloader.app.download.DownloadWorker
import com.downloader.app.download.FailureLog
import com.downloader.app.download.Library
import com.downloader.app.download.LibraryMover
import com.downloader.app.download.LinkQueue
import com.downloader.app.download.Notices
import com.downloader.app.download.ReadingWorker
import com.downloader.app.download.isSameFileAs
import com.downloader.app.download.networkWait
import com.downloader.app.extractor.LinkExpander
import com.downloader.app.extractor.freereels.FreeReelsExtractor
import com.downloader.app.extractor.pinedrama.PineDramaExtractor
import com.downloader.app.extractor.ytdlp.YtDlpEngine
import com.downloader.app.extractor.ytdlp.YtDlpExtractor
import com.downloader.app.storage.AndroidMediaStorage
import com.downloader.app.update.AppUpdater
import com.downloader.app.whatsapp.SafWhatsAppStatusSource
import com.downloader.app.whatsapp.WhatsAppExtractor
import com.yausername.youtubedl_android.YoutubeDLException
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

class AppContainer(context: Context) {
    private val _storageFailures = Channel<Unit>(Channel.CONFLATED)

    /** Something could not be saved, and nobody else told the user. */
    val storageFailures: Flow<Unit> = _storageFailures.receiveAsFlow()

    val scope = appScope(::onStorageFailure)

    /** For what is watched as long as the app lives. Work in [scope] comes to an end. */
    internal val watchers = appScope(::onStorageFailure)

    private fun onStorageFailure(error: Throwable) {
        Log.e("AppContainer", "Could not save", error)
        _storageFailures.trySend(Unit)
    }

    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    val settings: SettingsRepository = DataStoreSettingsRepository(context)

    /** Read ahead of the first screen, which waits for it. Null until then. */
    val loadedSettings: StateFlow<AppSettings?> = settings.settings.stateIn(watchers, SharingStarted.Eagerly, null)
    /** Why queued downloads that need a network are not running. */
    val networkWait: StateFlow<WaitReason> = networkWait(connectivity, settings.settings.map { it.wifiOnly })
        .stateIn(watchers, SharingStarted.WhileSubscribed(5_000), WaitReason.TURN)
    val playback: PlaybackStore = DataStorePlaybackStore(context)
    private val records = RoomDownloadRepository(AppDatabase.create(context), sharingScope = watchers)
    val downloads: DownloadRepository = records
    private val files = AndroidMediaStorage(context) { settings.settings.first().downloadFolder }
    val storage: MediaStorage = files
    val library = Library(scope, downloads, storage)
    val statuses: WhatsAppStatusSource = SafWhatsAppStatusSource(context)
    val engine = YtDlpEngine(context, http, mayUpdateByItself = ::mayUseLargeDownloads)

    private val extractors: List<MediaExtractor> = listOf(
        YtDlpExtractor(engine, http, ::preferredHeight),
        PineDramaExtractor(http) { preferredHeight(Platform.PINEDRAMA) },
        FreeReelsExtractor(engine, http, BuildConfig.FREEREELS_SIGN_KEY) { preferredHeight(Platform.FREEREELS) },
        WhatsAppExtractor(context),
    )

    val versionName: String = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    val updater = AppUpdater(http, File(context.cacheDir, "updates"), Build.SUPPORTED_ABIS.toList())

    val failures = FailureLog(File(context.filesDir, "failures"))
    val runner = DownloadRunner(downloads, storage, extractors, File(context.cacheDir, "work"), failures::write)
    val round = DownloadRound()
    val manager = DownloadManager(downloads, storage, settings, runner, round) { isLocal, network, policy ->
        DownloadWorker.start(context, isLocal, network, policy)
    }
    val mover = LibraryMover(scope, downloads, storage, settings)

    /** Completes once leftovers of a previous process are deleted or queued again. Workers wait for it. */
    val ready = scope.launch {
        deleteLeftovers()
        downloads.requeueInterrupted()
        records.deleteOlderOfSameFile()
    }

    init {
        // Not part of [ready], because looking through every folder can take a while and new files are safe from it.
        scope.launch { files.deleteLeftovers() }
    }

    val links = LinkQueue(scope, settings, ::resolve, manager::enqueue, manager::replace, ::freeBytes, ::isKnown)

    private suspend fun isKnown(spec: DownloadSpec): Boolean = library.current().any { it.isSameFileAs(spec) }

    /** Whether any screen of the app is open, the players included. */
    private val isVisible: StateFlow<Boolean> = ProcessLifecycleOwner.get().lifecycle.currentStateFlow
        .map { it.isAtLeast(Lifecycle.State.STARTED) }
        .stateIn(watchers, SharingStarted.Eagerly, false)
    val notices = Notices(context, isVisible)

    init {
        watchers.launch { notices.follow(links.pending) }
        watchers.launch { ReadingWorker.follow(context, links.pending) }
    }

    private val workFolder = context.cacheDir

    /** What is left where downloads are put together. */
    suspend fun freeBytes(): Long = withContext(Dispatchers.IO) { workFolder.usableSpace }

    private suspend fun deleteLeftovers() {
        try {
            withContext(Dispatchers.IO) {
                updater.clearOld()
                runner.deleteLeftovers()
                failures.keepOnly(downloads.getAll().filter { it.status == DownloadStatus.FAILED }.mapTo(mutableSetOf()) { it.id })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // They only take up space, and the next start tries again.
            Log.w("AppContainer", "Leftovers were not deleted", e)
        }
    }

    private suspend fun preferredHeight(platform: Platform): Int = settings.settings.first().preferredHeight(platform)

    /** False on mobile data while the user wants to download over Wi-Fi only. */
    suspend fun mayUseLargeDownloads(): Boolean =
        !settings.settings.first().wifiOnly || !connectivity.isActiveNetworkMetered

    fun prepareEngine() {
        scope.launch {
            try {
                engine.prepare()
            } catch (e: YoutubeDLException) {
                onEngineNotReady(e)
            } catch (e: IOException) {
                onEngineNotReady(e)
            }
        }
    }

    /** The first download tries again and reports the problem to the user. */
    private fun onEngineNotReady(error: Exception) {
        Log.w("AppContainer", "Engine is not ready yet", error)
    }

    private val expander = LinkExpander(http)

    suspend fun resolve(link: ParsedLink): ResolvedMedia {
        val target = expander.expand(link)
        return extractors.first { target.platform in it.platforms }.resolve(target)
    }
}
