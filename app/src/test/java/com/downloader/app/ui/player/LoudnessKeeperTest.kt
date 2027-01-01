package com.downloader.app.ui.player

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoudnessKeeperTest {
    private val started = mutableListOf<String>()
    private val results = mutableMapOf<String, CompletableDeferred<Float?>>()
    private val saved = mutableMapOf<Long, Float>()

    private fun result(uri: String) = results.getOrPut(uri) { CompletableDeferred() }

    private fun TestScope.keeper() = LoudnessKeeper(
        backgroundScope,
        measure = { uri ->
            started += uri
            result(uri).await()
        },
        load = { saved[it] },
        save = { id, lufs -> saved[id] = lufs },
    )

    private fun TestScope.finish(uri: String, lufs: Float?) {
        result(uri).complete(lufs)
        runCurrent()
    }

    private fun clip(id: Long, uri: String = "$id") = Clip(id, uri, "video/mp4")

    @Test
    fun `leaving a video does not throw its measurement away`() = runTest {
        val keeper = keeper()
        val page = launch { keeper.of(clip(1)) }
        runCurrent()
        page.cancel()
        runCurrent()

        val again = async { keeper.of(clip(1)) }
        runCurrent()
        finish("1", -20f)

        assertEquals(-20f, again.await())
        assertEquals(listOf("1"), started)
        assertEquals(mapOf(1L to -20f), saved)
    }

    @Test
    fun `neighbours are measured one at a time, in order`() = runTest {
        val keeper = keeper()
        keeper.measureAhead(listOf(clip(2), clip(1)))
        runCurrent()
        // As for every percent of a download.
        keeper.measureAhead(listOf(clip(2), clip(1)))
        runCurrent()
        assertEquals(listOf("2"), started)

        finish("2", -20f)
        assertEquals(listOf("2", "1"), started)

        finish("1", -25f)
        assertEquals(listOf("2", "1"), started)
        assertEquals(mapOf(2L to -20f, 1L to -25f), saved)
    }

    @Test
    fun `the opened video goes before a neighbour`() = runTest {
        val keeper = keeper()
        keeper.measureAhead(listOf(clip(2), clip(1)))
        runCurrent()

        val opened = async { keeper.of(clip(3)) }
        runCurrent()
        assertEquals(listOf("2", "3"), started)
        keeper.measureAhead(listOf(clip(2)))
        runCurrent()
        assertEquals("a neighbour waits for the opened video", listOf("2", "3"), started)

        finish("3", -20f)
        assertEquals(-20f, opened.await())
        assertEquals(listOf("2", "3", "2"), started)
    }

    @Test
    fun `opening the neighbour that is being measured waits for that measurement`() = runTest {
        val keeper = keeper()
        keeper.measureAhead(listOf(clip(2), clip(1)))
        runCurrent()

        val opened = async { keeper.of(clip(2)) }
        runCurrent()
        finish("2", -20f)

        assertEquals(-20f, opened.await())
        assertEquals(listOf("2"), started)
    }

    @Test
    fun `a known loudness is not measured again`() = runTest {
        saved[1] = -20f
        saved[2] = -25f
        val keeper = keeper()

        assertEquals(-20f, keeper.of(clip(1)))
        keeper.measureAhead(listOf(clip(2)))
        runCurrent()

        assertEquals(emptyList<String>(), started)
    }

    @Test
    fun `a failure is not saved, and only tried again at another address`() = runTest {
        val keeper = keeper()
        result("old").complete(null)
        assertNull(keeper.of(clip(1, "old")))
        assertNull(keeper.of(clip(1, "old")))
        assertEquals(listOf("old"), started)
        assertEquals(emptyMap<Long, Float>(), saved)

        result("new").complete(-20f)
        assertEquals(-20f, keeper.of(clip(1, "new")))
        assertEquals(mapOf(1L to -20f), saved)
    }

    @Test
    fun `a file of another app is measured but not saved`() = runTest {
        result("outside").complete(-20f)

        assertEquals(-20f, keeper().of(clip(OUTSIDE_ID, "outside")))
        assertEquals(emptyMap<Long, Float>(), saved)
    }

    @Test
    fun `stopping ends the neighbours`() = runTest {
        val keeper = keeper()
        keeper.measureAhead(listOf(clip(2), clip(1)))
        runCurrent()

        keeper.stopAhead(opened = clip(3))
        finish("2", -20f)

        assertEquals(listOf("2"), started)
        assertEquals(emptyMap<Long, Float>(), saved)

        keeper.measureAhead(listOf(clip(1)))
        runCurrent()
        assertEquals("it can go on later", listOf("2", "1"), started)
    }

    @Test
    fun `stopping leaves the opened video alone`() = runTest {
        val keeper = keeper()
        val opened = async { keeper.of(clip(1)) }
        runCurrent()

        keeper.stopAhead(opened = clip(1))
        finish("1", -20f)

        assertEquals(-20f, opened.await())
    }
}
