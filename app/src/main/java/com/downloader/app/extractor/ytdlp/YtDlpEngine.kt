package com.downloader.app.extractor.ytdlp

import android.content.Context
import com.downloader.app.core.DownloadException
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** Owns the bundled Python, FFmpeg and yt-dlp, and keeps yt-dlp recent. */
class YtDlpEngine(private val context: Context) {
    enum class UpdateResult { UPDATED, ALREADY_LATEST, BUSY, FAILED }

    private val preferences = context.getSharedPreferences("ytdlp_engine", Context.MODE_PRIVATE)
    private val plugins = File(context.filesDir, "ytdlp-plugins")
    private val lock = Mutex()
    private val running = AtomicInteger()
    private var initialized = false

    fun installedVersion(): String? = YoutubeDL.getInstance().versionName(context)

    suspend fun update(): UpdateResult = lock.withLock {
        initialize()
        // Replacing the program file would break a download that is still reading it.
        if (running.get() > 0) UpdateResult.BUSY else updateLocked()
    }

    /** Unpacks and updates ahead of time, so the first link does not have to wait for it. */
    suspend fun prepare() = lock.withLock { prepareLocked() }

    private suspend fun prepareLocked() {
        initialize()
        val age = System.currentTimeMillis() - preferences.getLong(KEY_CHECKED_AT, 0)
        if (age !in 0..CHECK_INTERVAL && running.get() == 0) updateLocked()
    }

    /** Runs yt-dlp and returns what it printed. Cancelling the coroutine stops the process. */
    suspend fun run(
        url: String,
        onLine: ((progress: Float, line: String) -> Unit)? = null,
        options: YoutubeDLRequest.() -> Unit,
    ): String {
        lock.withLock {
            prepareLocked()
            running.incrementAndGet()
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
            running.decrementAndGet()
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

    private suspend fun updateLocked(): UpdateResult = withContext(Dispatchers.IO) {
        try {
            val status = YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel._STABLE)
            preferences.edit().putLong(KEY_CHECKED_AT, System.currentTimeMillis()).apply()
            if (status == YoutubeDL.UpdateStatus.DONE) UpdateResult.UPDATED else UpdateResult.ALREADY_LATEST
        } catch (_: YoutubeDLException) {
            // The installed version may still work; the next run tries to update again.
            UpdateResult.FAILED
        }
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
        const val KEY_CHECKED_AT = "checked_at"
        const val CHECK_INTERVAL = 2 * 24 * 60 * 60_000L
    }
}
