package com.downloader.app.whatsapp

import com.downloader.app.core.MediaKind
import com.downloader.app.core.WhatsAppAccount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppHelpersTest {

    @Test
    fun matchesStatusDocumentId_acceptsExactAndCaseInsensitivePrimaryPath() {
        val personalPath = WhatsAppAccount.PERSONAL.statusPath
        assertTrue(
            matchesStatusDocumentId(
                authority = EXTERNAL_STORAGE_AUTHORITY,
                treeDocumentId = "primary:$personalPath",
                statusPath = personalPath,
            ),
        )
        assertTrue(
            matchesStatusDocumentId(
                authority = EXTERNAL_STORAGE_AUTHORITY,
                treeDocumentId = "PRIMARY:${personalPath.lowercase()}",
                statusPath = personalPath,
            ),
        )
    }

    @Test
    fun matchesStatusDocumentId_acceptsBusinessPathAndRejectsOtherAccount() {
        val businessPath = WhatsAppAccount.BUSINESS.statusPath
        assertTrue(
            matchesStatusDocumentId(
                authority = EXTERNAL_STORAGE_AUTHORITY,
                treeDocumentId = "primary:$businessPath",
                statusPath = businessPath,
            ),
        )
        assertFalse(
            matchesStatusDocumentId(
                authority = EXTERNAL_STORAGE_AUTHORITY,
                treeDocumentId = "primary:${WhatsAppAccount.PERSONAL.statusPath}",
                statusPath = businessPath,
            ),
        )
    }

    @Test
    fun matchesStatusDocumentId_rejectsWrongAuthorityVolumeAndHierarchy() {
        val path = WhatsAppAccount.PERSONAL.statusPath
        assertFalse(
            matchesStatusDocumentId(
                authority = "com.android.providers.media.documents",
                treeDocumentId = "primary:$path",
                statusPath = path,
            ),
        )
        assertFalse(
            matchesStatusDocumentId(
                authority = EXTERNAL_STORAGE_AUTHORITY,
                treeDocumentId = "1234-5678:$path",
                statusPath = path,
            ),
        )
        assertFalse(
            matchesStatusDocumentId(
                authority = EXTERNAL_STORAGE_AUTHORITY,
                treeDocumentId = "primary:${path.substringBeforeLast('/')}",
                statusPath = path,
            ),
        )
        assertFalse(
            matchesStatusDocumentId(
                authority = EXTERNAL_STORAGE_AUTHORITY,
                treeDocumentId = "primary:$path/sub",
                statusPath = path,
            ),
        )
        assertFalse(
            matchesStatusDocumentId(
                authority = EXTERNAL_STORAGE_AUTHORITY,
                treeDocumentId = "primary:$path/",
                statusPath = path,
            ),
        )
        assertFalse(
            matchesStatusDocumentId(
                authority = EXTERNAL_STORAGE_AUTHORITY,
                treeDocumentId = null,
                statusPath = path,
            ),
        )
    }

    @Test
    fun resolveStatusMediaKind_usesMimeTypeAndSkipsNonMedia() {
        assertEquals(MediaKind.IMAGE, resolveStatusMediaKind("image/jpeg", "abc.jpg"))
        assertEquals(MediaKind.IMAGE, resolveStatusMediaKind("IMAGE/WEBP", "abc.webp"))
        assertEquals(MediaKind.VIDEO, resolveStatusMediaKind("video/mp4", "abc.mp4"))
        assertNull(resolveStatusMediaKind(DIRECTORY_MIME_TYPE, "folder"))
        assertNull(resolveStatusMediaKind(DIRECTORY_MIME_TYPE, "fake.jpg"))
        assertNull(resolveStatusMediaKind("image/jpeg", ".nomedia"))
        assertNull(resolveStatusMediaKind("application/octet-stream", ".NOMEDIA"))
        assertNull(resolveStatusMediaKind("audio/mpeg", "voice.mp3"))
        assertNull(resolveStatusMediaKind("audio/mpeg", "disguised.jpg"))
        assertNull(resolveStatusMediaKind("text/plain", "notes.txt"))
    }

    @Test
    fun resolveStatusMediaKind_fallsBackToExtensionWhenMimeMissingOrGeneric() {
        assertEquals(MediaKind.IMAGE, resolveStatusMediaKind(null, "photo.JPG"))
        assertEquals(MediaKind.IMAGE, resolveStatusMediaKind("", "photo.heic"))
        assertEquals(MediaKind.VIDEO, resolveStatusMediaKind("application/octet-stream", "clip.mp4"))
        assertEquals(MediaKind.VIDEO, resolveStatusMediaKind(null, "clip.3gp"))
        assertNull(resolveStatusMediaKind(null, "README"))
        assertNull(resolveStatusMediaKind("application/octet-stream", "archive.zip"))
    }

    @Test
    fun extractExtension_usesSanitizedExtensionOrKindFallback() {
        assertEquals("jpg", extractExtension("IMG-01.jpg", MediaKind.IMAGE))
        assertEquals("mp4", extractExtension("VID-01.MP4", MediaKind.VIDEO))
        assertEquals("jpeg", extractExtension("folder/my.photo.jpeg", MediaKind.IMAGE))
        assertEquals("jpg", extractExtension("noext", MediaKind.IMAGE))
        assertEquals("mp4", extractExtension(".hidden", MediaKind.VIDEO))
        assertEquals("mp4", extractExtension("bad.m\$p", MediaKind.VIDEO))
        assertEquals("jpg", extractExtension("trailing.", MediaKind.IMAGE))
        assertEquals("m4a", extractExtension("", MediaKind.AUDIO))
    }

    @Test
    fun computeProgressPercent_handlesKnownAndUnknownSizes() {
        assertNull(computeProgressPercent(100L, 0L))
        assertNull(computeProgressPercent(100L, -1L))
        assertEquals(0, computeProgressPercent(0L, 200L))
        assertEquals(50, computeProgressPercent(100L, 200L))
        assertEquals(100, computeProgressPercent(250L, 200L))
    }
}
