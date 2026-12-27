package com.downloader.app.extractor.ytdlp

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Remembers what [load] printed for the last [capacity] links. Each link has its own lock: the same link is read once
 * for everyone who waits for it, and different links do not wait for each other.
 */
internal class MetadataCache(
    private val capacity: Int = 8,
    private val now: () -> Long = System::currentTimeMillis,
    private val load: suspend (url: String) -> String,
) {
    /** Text takes a fraction of the memory of parsed JSON, and YouTube describes one video in about a megabyte. */
    private class Entry {
        val lock = Mutex()
        var users = 0
        var text: String? = null
        var loadedAt = 0L
    }

    /** Least recently used first. */
    private val entries = LinkedHashMap<String, Entry>(16, 0.75f, true)

    suspend fun get(url: String, maxAgeMillis: Long): String = use(url) { entry ->
        entry.fresh(maxAgeMillis) ?: load(url).also {
            entry.text = it
            entry.loadedAt = now()
        }
    }

    /** What is already known. Waits only if this same link is being read right now. */
    suspend fun peek(url: String, maxAgeMillis: Long): String? = use(url) { it.fresh(maxAgeMillis) }

    private fun Entry.fresh(maxAgeMillis: Long) = text?.takeIf { now() - loadedAt < maxAgeMillis }

    private suspend fun <T> use(url: String, block: suspend (Entry) -> T): T {
        val entry = synchronized(entries) { entries.getOrPut(url, ::Entry).also { it.users++ } }
        try {
            return entry.lock.withLock { block(entry) }
        } finally {
            synchronized(entries) {
                entry.users--
                // Links without an answer go first, so they never push out a useful one.
                entries.values.removeAll { it.users == 0 && it.text == null }
                entries.values.removeAll { it.users == 0 && entries.size > capacity }
            }
        }
    }
}
