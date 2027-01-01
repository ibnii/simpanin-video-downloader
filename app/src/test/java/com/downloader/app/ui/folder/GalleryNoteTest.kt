package com.downloader.app.ui.folder

import com.downloader.app.core.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GalleryNoteTest {
    private val all = Platform.entries.toSet()

    @Test
    fun `silent when everything goes to the gallery`() {
        assertNull(galleryNote(all, isHome = false, privateHint = "Hanya di aplikasi"))
    }

    @Test
    fun `tells that private files are not in the folder`() {
        assertEquals(
            "Simpan ke galeri: semua kecuali PineDrama. File dari platform yang dimatikan tidak masuk ke folder ini: hanya di aplikasi.",
            galleryNote(all - Platform.PINEDRAMA, isHome = false, privateHint = "Hanya di aplikasi"),
        )
    }

    @Test
    fun `names the subfolder of the folder the app creates`() {
        assertEquals(
            "Simpan ke galeri: tidak ada platform. File dari platform yang dimatikan masuk ke Simpanin/Pribadi.",
            galleryNote(emptySet(), isHome = true, privateHint = "Masuk ke Simpanin/Pribadi"),
        )
    }
}
