package com.downloader.app.core.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNamesTest {

    @Test
    fun replacesForbiddenAndControlCharsAndCollapsesSpaces() {
        assertEquals(
            "foo bar baz qux a b c d e f",
            sanitizeFileName("foo/bar\\baz:qux*a?b\"c<d>e|f"),
        )
        assertEquals(
            "halo dunia",
            sanitizeFileName("halo\n\t\r\u0000\u007F   dunia"),
        )
    }

    @Test
    fun trimsLeadingAndTrailingDotsAndSpaces() {
        assertEquals("judul..episode", sanitizeFileName("  ..judul..episode..  "))
        assertEquals("video", sanitizeFileName(". . video . ."))
    }

    @Test
    fun returnsMediaForEmptyOrDotOnlyNames() {
        assertEquals("media", sanitizeFileName(""))
        assertEquals("media", sanitizeFileName("   "))
        assertEquals("media", sanitizeFileName("."))
        assertEquals("media", sanitizeFileName(".."))
        assertEquals("media", sanitizeFileName(" . .. . "))
        assertEquals("media", sanitizeFileName("/\\:*?\"<>|"))
    }

    @Test
    fun truncatesByUtf8BytesWithoutSplittingEmojiOrMultibyteChars() {
        assertEquals("a😀", sanitizeFileName("a😀b", maxBytes = 5))
        assertEquals("a", sanitizeFileName("a😀b", maxBytes = 4))
        assertEquals("caf", sanitizeFileName("café", maxBytes = 4))
        assertEquals("media", sanitizeFileName("😀", maxBytes = 3))

        val emojiName = "😀".repeat(50)
        val result = sanitizeFileName(emojiName)
        assertEquals(148, result.toByteArray(Charsets.UTF_8).size)
        assertValidUtf16(result)
    }

    @Test
    fun trimsAgainAfterTruncation() {
        assertEquals("halo", sanitizeFileName("halo...dunia", maxBytes = 6))
        assertEquals("halo", sanitizeFileName("halo dunia", maxBytes = 5))
        assertEquals("a", sanitizeFileName("a . b", maxBytes = 4))
    }

    @Test
    fun removesLoneSurrogates() {
        assertEquals("foo bar", sanitizeFileName("foo\uD83Dbar"))
        assertEquals("media", sanitizeFileName("\uD83D\uD83D"))
    }

    private fun assertValidUtf16(value: String) {
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (Character.isHighSurrogate(ch)) {
                assertTrue("Missing low surrogate at $i", i + 1 < value.length)
                assertTrue("Expected low surrogate at ${i + 1}", Character.isLowSurrogate(value[i + 1]))
                i += 2
            } else {
                assertFalse("Unexpected low surrogate at $i", Character.isLowSurrogate(ch))
                i += 1
            }
        }
    }
}
