package com.downloader.app.ui.collection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PictureRatiosTest {
    @Test
    fun `each entry keeps its own shape`() {
        val ratios = PictureRatios()
        val first = ratios.of("file:1")
        ratios.of("file:1").value = 1.5f

        assertSame(first, ratios.of("file:1"))
        assertEquals(1.5f, first.value)
        assertNull(ratios.of("file:2").value)
    }
}
