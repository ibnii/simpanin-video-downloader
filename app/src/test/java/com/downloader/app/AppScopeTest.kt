package com.downloader.app

import java.io.IOException
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppScopeTest {
    private val reported = mutableListOf<Throwable>()
    private val crashes = mutableListOf<Throwable>()
    private val scope = appScope { reported += it }

    private fun fail(error: Exception) = runBlocking {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> crashes += e }
        try {
            scope.launch { throw error }.join()
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before)
        }
    }

    @Test
    fun `a full storage is reported and later work still runs`() = runBlocking {
        fail(IOException("ENOSPC"))
        assertEquals(1, reported.size)
        assertTrue(crashes.isEmpty())

        var ran = false
        scope.launch { ran = true }.join()
        assertTrue(ran)
    }

    @Test
    fun `a bug still closes the app`() {
        fail(IllegalStateException())
        assertTrue(reported.isEmpty())
        assertEquals(1, crashes.size)
    }
}
