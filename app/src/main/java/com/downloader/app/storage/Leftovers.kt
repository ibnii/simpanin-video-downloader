package com.downloader.app.storage

import android.util.Log
import com.downloader.app.core.Platform
import com.downloader.app.core.link.sanitizeFileName
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Hidden names for files that are still being written. They stay behind when the process is killed. */
internal object PartNames {
    private val pattern = Regex("""\.[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\.part""")
    private val fromThisProcess = ConcurrentHashMap.newKeySet<String>()

    fun next(): String = ".${UUID.randomUUID()}.part".also(fromThisProcess::add)

    /** False for a file of this process, which may be writing it right now. */
    fun isLeftover(name: String): Boolean = pattern.matches(name) && name !in fromThisProcess
}

/** The only folders the app creates below a root. Drama folders are one level deeper. */
internal val PLATFORM_FOLDERS: List<String> = Platform.entries.map { sanitizeFileName(it.label) }

internal suspend fun deleteLeftoversBelow(root: File) {
    PLATFORM_FOLDERS.forEach { name ->
        deleteLeftoversIn(File(root, name)).forEach { deleteLeftoversIn(it) }
    }
}

/** Returns the folders in [dir]. */
private suspend fun deleteLeftoversIn(dir: File): List<File> {
    currentCoroutineContext().ensureActive()
    val (leftovers, others) = dir.listFiles().orEmpty().partition { PartNames.isLeftover(it.name) }
    leftovers.forEach(File::delete)
    return others.filter(File::isDirectory)
}

/** Cleans up each of [places], even if one of them fails. */
internal suspend fun <T> cleanUpEach(places: Iterable<T>, cleanUp: suspend (T) -> Unit) {
    for (place in places) {
        currentCoroutineContext().ensureActive()
        try {
            cleanUp(place)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Leftovers", "Not cleaned up: $place", e)
        }
    }
}
