package com.downloader.app.extractor

import java.io.File
import java.util.zip.CRC32
import org.apache.commons.compress.archivers.zip.ZipFile
import org.apache.commons.compress.archivers.zip.ZipMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The library unpacks what trimPython made with the same ZipFile. */
class PythonArchiveTest {
    private val archives = File(System.getProperty("trimmedPython")!!).walk().filter { it.name == "libpython.zip.so" }.toList()

    @Test
    fun everyFileCanBeReadAndIsWhole() {
        assertEquals(setOf("arm64-v8a", "armeabi-v7a"), archives.map { it.parentFile!!.name }.toSet())
        archives.forEach { archive ->
            ZipFile.builder().setFile(archive).get().use { zip ->
                val entries = zip.entries.toList()
                entries.forEach { entry ->
                    val content = zip.getInputStream(entry).use { it.readBytes() }
                    assertEquals(entry.name, entry.crc, CRC32().apply { update(content) }.value)
                }
                assertTrue(entries.any { it.method == ZipMethod.XZ.code })
                assertTrue(entries.any { it.isUnixSymlink })
                assertTrue(entries.any { it.name == "usr/etc/tls/cert.pem" })
                assertFalse(entries.any { "sqlite" in it.name && it.name.endsWith(".so") })
            }
        }
    }
}
