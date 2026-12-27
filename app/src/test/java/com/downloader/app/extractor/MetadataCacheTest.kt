package com.downloader.app.extractor

import com.downloader.app.extractor.ytdlp.MetadataCache
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MetadataCacheTest {
    private val loads = mutableListOf<String>()
    private val gates = mutableMapOf<String, CompletableDeferred<Unit>>()
    private var time = 0L
    private val cache = cache(capacity = 3)

    private fun cache(capacity: Int) = MetadataCache(capacity, now = { time }) { url ->
        loads += url
        gates[url]?.await()
        "about $url"
    }

    @Test
    fun `a slow link holds up neither another link nor a download that is ready`() = runTest {
        cache.get("a", 0)
        gates["slow"] = CompletableDeferred()
        val slow = async { cache.get("slow", 0) }
        runCurrent()

        val other = async { cache.get("b", 0) }
        val ready = async { cache.peek("a", MAX_AGE) }
        runCurrent()
        assertTrue(other.isCompleted && ready.isCompleted)
        assertEquals("about a", ready.await())
        assertFalse(slow.isCompleted)
        gates.getValue("slow").complete(Unit)
        assertEquals("about slow", slow.await())
    }

    @Test
    fun `reading a second link does not forget the first`() = runTest {
        cache.get("a", 0)
        cache.get("b", 0)

        assertEquals("about a", cache.get("a", MAX_AGE))
        assertEquals(listOf("a", "b"), loads)
    }

    @Test
    fun `everyone who waits for one link shares one read`() = runTest {
        gates["a"] = CompletableDeferred()
        val readers = List(3) { async { cache.get("a", MAX_AGE) } }
        runCurrent()
        gates.getValue("a").complete(Unit)

        readers.forEach { assertEquals("about a", it.await()) }
        assertEquals(listOf("a"), loads)
    }

    @Test
    fun `old answers and the least used link are dropped`() = runTest {
        val cache = cache(capacity = 2)
        cache.get("a", MAX_AGE)
        time = MAX_AGE
        assertEquals(null, cache.peek("a", MAX_AGE))

        cache.get("a", MAX_AGE)
        cache.get("b", MAX_AGE)
        cache.peek("a", MAX_AGE)
        cache.get("c", MAX_AGE)
        assertEquals(null, cache.peek("b", MAX_AGE))
        assertEquals("about a", cache.peek("a", MAX_AGE))
        assertEquals("about c", cache.peek("c", MAX_AGE))
    }

    private companion object {
        const val MAX_AGE = 1_000L
    }
}
