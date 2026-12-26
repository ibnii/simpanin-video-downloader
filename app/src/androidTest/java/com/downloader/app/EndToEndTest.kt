package com.downloader.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.downloader.app.selftest.SelfTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeNotNull
import org.junit.Test
import org.junit.runner.RunWith

/** Downloads real links without taking over the screen. Runs only with `-e links tiktok,instagram`. */
@RunWith(AndroidJUnit4::class)
class EndToEndTest {
    @Test
    fun realLinks() {
        val links = InstrumentationRegistry.getArguments().getString("links")
        assumeNotNull(links)
        val lines = mutableListOf<String>()
        runBlocking { SelfTest(InstrumentationRegistry.getInstrumentation().targetContext) { lines += it }.run(links) }
        assertEquals(emptyList<String>(), lines.filter { it.startsWith("GAGAL") })
    }
}
