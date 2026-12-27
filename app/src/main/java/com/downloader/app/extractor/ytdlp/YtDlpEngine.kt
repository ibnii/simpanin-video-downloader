package com.downloader.app.extractor.ytdlp

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.downloader.app.core.DownloadException
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Owns the bundled Python, FFmpeg and yt-dlp, and keeps yt-dlp recent. [mayUpdateByItself] is false while the user wants
 * to save mobile data.
 */
class YtDlpEngine(
    private val context: Context,
    http: OkHttpClient,
    private val mayUpdateByItself: suspend () -> Boolean,
) {
    enum class UpdateResult { UPDATED, ALREADY_LATEST, BUSY, FAILED }

    private class Downloaded(val release: YtDlpRelease, val file: File)

    private val preferences = context.getSharedPreferences("ytdlp_engine", Context.MODE_PRIVATE)

    /** Where youtubedl-android keeps the version it reports. */
    private val libraryPreferences = context.getSharedPreferences("youtubedl-android", Context.MODE_PRIVATE)
    private val plugins = File(context.filesDir, "ytdlp-plugins")
    private val updater = YtDlpUpdater(http, File(context.noBackupFilesDir, "ytdlp-update"))

    /** Guards what is installed. Never held during network traffic. */
    private val lock = Mutex()

    /** One check at a time. Links wait for it only as long as yt-dlp was never updated. */
    private val updateLock = Mutex()
    private var running = 0
    private var initialized = false

    /** Checked, and waiting until no download uses the current program. */
    private var downloaded: Downloaded? = null

    fun installedVersion(): String? = YoutubeDL.getInstance().versionName(context)

    suspend fun update(): UpdateResult = updateLock.withLock { fetchUpdate() }

    /** Unpacks and updates ahead of time, so the first link does not have to wait for it. */
    suspend fun prepare() {
        lock.withLock { initialize() }
        if (isCheckDue() && (!hasUpdated() || mayUpdateByItself())) updateLock.withLock { if (isCheckDue()) fetchUpdate() }
    }

    /** The bundled version is too old for most sites, so the first update is worth waiting for, on any network. */
    private suspend fun prepareToRun() {
        lock.withLock { initialize() }
        if (!hasUpdated()) updateLock.withLock { if (!hasUpdated()) fetchUpdate() }
    }

    private fun hasUpdated() = libraryPreferences.contains(KEY_VERSION)

    private fun isCheckDue() = System.currentTimeMillis() - preferences.getLong(KEY_CHECKED_AT, 0) !in 0..CHECK_INTERVAL

    private suspend fun fetchUpdate(): UpdateResult {
        try {
            lock.withLock { initialize() }
            val release = updater.latest()
            if (release.version == libraryPreferences.getString(KEY_VERSION, null)) {
                preferences.edit { putLong(KEY_CHECKED_AT, System.currentTimeMillis()) }
                return UpdateResult.ALREADY_LATEST
            }
            if (lock.withLock { downloaded }?.release != release) {
                val file = updater.download(release)
                lock.withLock { downloaded = Downloaded(release, file) }
            }
            return lock.withLock {
                installDownloaded()
                if (downloaded == null) UpdateResult.UPDATED else UpdateResult.BUSY
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The installed version may still work; the next check tries to update again.
            Log.w("YtDlpEngine", "yt-dlp was not updated", e)
            return UpdateResult.FAILED
        }
    }

    /** Replacing the program would break a download that is still reading it, so it waits until none is running. */
    private suspend fun installDownloaded() = withContext(Dispatchers.IO) {
        val new = downloaded ?: return@withContext
        if (running > 0) return@withContext
        val program = File(context.noBackupFilesDir, "youtubedl-android/yt-dlp/yt-dlp")
        // Both are in the same storage, so this replaces the program in one step.
        if (!new.file.renameTo(program)) {
            downloaded = null
            throw IOException("Cannot replace $program")
        }
        downloaded = null
        libraryPreferences.edit {
            putString(KEY_VERSION, new.release.version)
            putString(KEY_VERSION_NAME, new.release.name)
        }
        preferences.edit { putLong(KEY_CHECKED_AT, System.currentTimeMillis()) }
    }

    private suspend fun installIfIdle() {
        try {
            installDownloaded()
        } catch (e: IOException) {
            Log.w("YtDlpEngine", "yt-dlp was not replaced", e)
        }
    }

    /** Runs yt-dlp and returns what it printed. Cancelling the coroutine stops the process. */
    suspend fun run(
        url: String,
        onLine: ((progress: Float, line: String) -> Unit)? = null,
        options: YoutubeDLRequest.() -> Unit,
    ): String {
        prepareToRun()
        lock.withLock {
            installIfIdle()
            running++
        }
        try {
            val request = YoutubeDLRequest(url).apply {
                // The YouTube plugin loads a lot of code, so other sites do not pay for it.
                addOption("--plugin-dirs", File(plugins, if ("youtube.com/" in url) "youtube" else "other").absolutePath)
                // Keeps the prepared YouTube player, which takes a phone over ten seconds to work out.
                addOption("--cache-dir", File(context.cacheDir, "ytdlp").absolutePath)
                addOption("--socket-timeout", 20)
                addOption("--retries", 3)
                options()
            }
            return runInterruptible(Dispatchers.IO) {
                YoutubeDL.getInstance().execute(request, UUID.randomUUID().toString()) { progress, _, line ->
                    onLine?.invoke(progress, line)
                }.out
            }
        } catch (e: YoutubeDL.CanceledException) {
            throw CancellationException("yt-dlp was stopped", e)
        } catch (e: YoutubeDLException) {
            throw DownloadException(classifyYtDlpError(e.message.orEmpty()), e.message.orEmpty(), e)
        } finally {
            withContext(NonCancellable) {
                lock.withLock {
                    running--
                    installIfIdle()
                }
            }
        }
    }

    private suspend fun initialize() = withContext(Dispatchers.IO) {
        if (initialized) return@withContext
        YoutubeDL.getInstance().init(context)
        FFmpeg.getInstance().init(context)
        plugins.deleteRecursively()
        copyAssets("ytdlp-plugins", plugins)
        initialized = true
    }

    private fun copyAssets(path: String, target: File) {
        val children = context.assets.list(path).orEmpty()
        if (children.isEmpty()) {
            target.parentFile?.mkdirs()
            context.assets.open(path).use { input -> target.outputStream().use(input::copyTo) }
        } else {
            children.forEach { copyAssets("$path/$it", File(target, it)) }
        }
    }

    private companion object {
        const val KEY_VERSION = "dlpVersion"
        const val KEY_VERSION_NAME = "dlpVersionName"
        const val KEY_CHECKED_AT = "checked_at"
        const val CHECK_INTERVAL = 2 * 24 * 60 * 60_000L
    }
}
