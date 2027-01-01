package com.downloader.app.extractor.ytdlp

import android.content.Context
import android.content.SharedPreferences
import android.os.Process
import android.util.Log
import androidx.core.content.edit
import com.downloader.app.core.DownloadException
import com.yausername.youtubedl_android.R as LibraryR
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipInputStream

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
    private val program = File(context.noBackupFilesDir, "youtubedl-android/yt-dlp/yt-dlp")
    private val plugins = File(context.filesDir, "ytdlp-plugins")
    private val updater = YtDlpUpdater(http, File(context.noBackupFilesDir, "ytdlp-update"))

    /** Guards what is installed. Never held during network traffic. */
    private val lock = Mutex()

    /** One check at a time. Links wait for it only as long as yt-dlp was never updated. */
    private val updateLock = Mutex()
    private var running = 0
    private var warmUp: Job? = null
    private var initialized = false

    /** Checked, and waiting until no download uses the current program. */
    private var downloaded: Downloaded? = null

    private val installs = MutableStateFlow(0)

    /** The installed version, again after every update. */
    val versions: Flow<String?> = installs.map { installedVersion() }.flowOn(Dispatchers.IO)

    fun installedVersion(): String? = YoutubeDL.getInstance().versionName(context)

    suspend fun update(): UpdateResult = updateLock.withLock { fetchUpdate() }

    /** Unpacks and updates ahead of time, so the first link does not have to wait for it. */
    suspend fun prepare() {
        lock.withLock { initialize() }
        if (isCheckDue() && (!hasUpdated() || mayUpdateByItself())) updateLock.withLock { if (isCheckDue()) fetchUpdate() }
        warmUp()
    }

    /**
     * Python compiles a new yt-dlp while it runs for the first time. This run exists only for that: a link with an
     * incomplete id loads the same code as a real one, and is refused before anything is sent. A real link stops it.
     */
    private suspend fun warmUp() = coroutineScope {
        launch {
            lock.withLock {
                if (running > 0 || !isNeverRun(program)) return@launch
                running++
                warmUp = coroutineContext.job
            }
            try {
                execute(request("https://www.youtube.com/watch?v=x"), onLine = null)
            } catch (_: YoutubeDLException) {
                // The refusal.
            } catch (_: YoutubeDL.CanceledException) {
                // What is already compiled stays.
            } finally {
                release()
            }
        }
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
        downloaded = null
        replaceProgram(new.file)
        libraryPreferences.edit {
            putString(KEY_VERSION, new.release.version)
            putString(KEY_VERSION_NAME, new.release.name)
        }
        preferences.edit { putLong(KEY_CHECKED_AT, System.currentTimeMillis()) }
        installs.update { it + 1 }
    }

    /** Interrupted halfway, this leaves no program, which [forgetLostUpdate] notices at the next start. */
    private fun replaceProgram(zip: File) {
        val unpacked = File(zip.parentFile, "unpacked")
        val source = try {
            unpackProgram(zip, unpacked)
            unpacked
        } catch (e: IOException) {
            // It also runs as it is, only slower.
            Log.w("YtDlpEngine", "yt-dlp was not unpacked", e)
            unpacked.deleteRecursively()
            zip
        }
        // All of them are in the same storage, so renaming is enough.
        if (source != program) program.deleteRecursively()
        if (source != program && !source.renameTo(program)) throw IOException("Cannot replace $program")
        if (source == unpacked && zip != program) zip.delete()
    }

    private suspend fun installIfIdle() {
        try {
            installDownloaded()
        } catch (e: IOException) {
            Log.w("YtDlpEngine", "yt-dlp was not replaced", e)
        }
    }

    /**
     * Runs yt-dlp and returns what it printed. Cancelling the coroutine stops the process and waits until it is gone.
     * With [asksAllClients], YouTube is not read the quick way, whose addresses it may refuse.
     */
    suspend fun run(
        url: String,
        onLine: ((progress: Float, line: String) -> Unit)? = null,
        asksAllClients: Boolean = false,
        options: YoutubeDLRequest.() -> Unit,
    ): String {
        try {
            prepareToRun()
        } catch (e: YoutubeDLException) {
            // Only its cause says that there is no room to unpack.
            val reasons = generateSequence<Throwable>(e) { it.cause }.mapNotNull { it.message }.joinToString("\n")
            throw DownloadException(classifyYtDlpError(reasons), reasons, e)
        }
        lock.withLock {
            warmUp?.cancel()
            installIfIdle()
            running++
        }
        try {
            return execute(request(url, asksAllClients).apply(options), onLine)
        } catch (e: YoutubeDL.CanceledException) {
            throw CancellationException("yt-dlp was stopped", e)
        } catch (e: YoutubeDLException) {
            // A process that could not start while it was being stopped did not fail.
            currentCoroutineContext().ensureActive()
            throw DownloadException(classifyYtDlpError(e.message.orEmpty()), e.message.orEmpty(), e)
        } finally {
            release()
        }
    }

    private suspend fun release() = withContext(NonCancellable) {
        lock.withLock {
            running--
            installIfIdle()
        }
    }

    private fun request(url: String, asksAllClients: Boolean = false) = YoutubeDLRequest(url).apply {
        // The YouTube plugin loads a lot of code, so other sites do not pay for it.
        addOption("--plugin-dirs", File(plugins, if (isYouTube(url)) "youtube" else "other").absolutePath)
        if (isYouTube(url)) {
            // YouTube slows down every single connection. Offered in pieces, a file can use several at once.
            // Naming the clients turns off ytjslessfirst.py, even if they are the usual ones.
            addOption("--extractor-args", "youtube:formats=dashy" + if (asksAllClients) ";player_client=default" else "")
            // A refused address stays refused, and every piece would try it ten times.
            addOption("--fragment-retries", 3)
        }
        // Keeps the prepared YouTube player, which takes a phone over ten seconds to work out.
        addOption("--cache-dir", File(context.cacheDir, "ytdlp").absolutePath)
        addOption("--socket-timeout", 20)
        addOption("--retries", 3)
    }

    /**
     * An interrupted thread would leave Python and FFmpeg running for a while, and the next attempt may continue the
     * files they write. So Python is stopped from outside, and this returns only after both are gone.
     */
    private suspend fun execute(request: YoutubeDLRequest, onLine: ((progress: Float, line: String) -> Unit)?): String =
        coroutineScope {
            val id = UUID.randomUUID().toString()
            val execution = async(Dispatchers.IO) {
                YoutubeDL.getInstance().execute(request, id) { progress, _, line -> onLine?.invoke(progress, line) }.out
            }
            try {
                execution.await()
            } finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    // Only a process that has already started can be stopped, so keep trying.
                    while (!execution.isCompleted) {
                        YoutubeDL.getInstance().destroyProcessById(id)
                        delay(20)
                    }
                    stopOrphans()
                }
            }
        }

    /** FFmpeg outlives the Python that started it. The library tries to stop it too, but looks for the wrong process id. */
    private suspend fun stopOrphans() {
        repeat(50) {
            val orphans = File("/proc").listFiles().orEmpty().filter { process ->
                process.name.toIntOrNull() != null && try {
                    isOrphan(File(process, "stat").readText())
                } catch (_: IOException) {
                    // It ended in the meantime.
                    false
                }
            }
            if (orphans.isEmpty()) return
            orphans.forEach { Process.killProcess(it.name.toInt()) }
            delay(20)
        }
        Log.w("YtDlpEngine", "FFmpeg is still running")
    }

    private suspend fun initialize() = withContext(Dispatchers.IO) {
        if (initialized) return@withContext
        val bundledSize = context.resources.openRawResource(LibraryR.raw.ytdlp).use { it.available() }
        forgetLostUpdate(program, bundledSize.toLong(), libraryPreferences, preferences)
        YoutubeDL.getInstance().init(context)
        // Installed by an older version of this app. The bundled program is about to be replaced anyway.
        if (program.isFile && hasUpdated()) replaceProgram(program)
        // Unpacked by older versions of this app. FFmpeg now runs from where Android installs it.
        File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg").deleteRecursively()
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
        const val CHECK_INTERVAL = 2 * 24 * 60 * 60_000L
    }
}

private const val KEY_VERSION = "dlpVersion"
private const val KEY_VERSION_NAME = "dlpVersionName"
private const val KEY_CHECKED_AT = "checked_at"
private const val MAIN_FILE = "__main__.py"

/**
 * Python runs a folder like the zip file it came from. But it compiles a zip file again for every run, and keeps what it
 * compiled from a folder.
 */
internal fun unpackProgram(zip: File, target: File) {
    target.deleteRecursively()
    zip.inputStream().buffered().use { input ->
        // Android's ZipFile refuses the line for the shell that comes before the archive.
        input.mark(2)
        if (input.read() == '#'.code && input.read() == '!'.code) while (input.read() !in setOf(-1, '\n'.code)) Unit else input.reset()
        val archive = ZipInputStream(input)
        generateSequence { archive.nextEntry }.filterNot { it.isDirectory }.forEach { entry ->
            val file = File(target, entry.name)
            if (!file.canonicalPath.startsWith(target.canonicalPath + File.separator)) throw IOException("Bad path ${entry.name}")
            file.parentFile?.mkdirs()
            file.outputStream().use(archive::copyTo)
        }
    }
    if (!File(target, MAIN_FILE).exists()) throw IOException("$zip has no $MAIN_FILE")
}

/** True until Python has kept what it compiled of the code for YouTube. False if the files are not where they used to be. */
internal fun isNeverRun(program: File): Boolean {
    val youTube = File(program, "yt_dlp/extractor/youtube")
    return youTube.isDirectory && !File(youTube, "__pycache__").exists()
}

/**
 * A phone move can keep the noted version but lose [program]. youtubedl-android then unpacks its old bundled one and goes
 * on reporting the noted version. The bundled program has no version of its own to compare, but its size gives it away,
 * also where this has already happened. Without a noted version the next link updates it.
 */
internal fun forgetLostUpdate(program: File, bundledSize: Long, versions: SharedPreferences, checks: SharedPreferences) {
    if (!versions.contains(KEY_VERSION)) return
    if (program.isDirectory) {
        if (File(program, MAIN_FILE).exists()) return
        // youtubedl-android would take the folder for a working program.
        program.deleteRecursively()
    }
    val size = program.length()
    if (size != 0L && size != bundledSize) return
    // The version goes last: as long as it is there, an interrupted attempt is repeated at the next start.
    checks.edit(commit = true) { remove(KEY_CHECKED_AT) }
    versions.edit(commit = true) {
        remove(KEY_VERSION)
        remove(KEY_VERSION_NAME)
    }
}

/**
 * Reads /proc/<pid>/stat: "pid (name) state parent ...". Programs of this app are named like libffmpeg.so, and Android's
 * first process adopts them once their parent is gone. One in state Z has ended.
 */
internal fun isOrphan(stat: String): Boolean {
    val name = stat.substringAfter('(').substringBeforeLast(')')
    val (state, parent) = stat.substringAfterLast(") ", "").split(' ').takeIf { it.size > 1 } ?: return false
    return name.startsWith("lib") && name.endsWith(".so") && parent == "1" && state != "Z"
}
