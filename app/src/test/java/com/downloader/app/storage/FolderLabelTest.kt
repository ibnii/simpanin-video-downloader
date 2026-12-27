package com.downloader.app.storage

import org.junit.Assert.assertEquals
import org.junit.Test

class FolderLabelTest {
    @Test
    fun `names the folder the way a file manager shows it`() {
        assertEquals("Download/Simpanin", folderLabel(null))
        assertEquals("Simpanin", folderLabel("primary:Simpanin"))
        assertEquals("Video/Simpanin", folderLabel("primary:Video/Simpanin"))
        assertEquals("Memori internal", folderLabel("primary:"))
        assertEquals("Kartu SD/Simpanin", folderLabel("1A2B-3C4D:Simpanin"))
    }
}
