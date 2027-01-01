import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipFile
import org.apache.commons.compress.archivers.zip.ZipMethod
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.tukaani.xz.ARM64Options
import org.tukaani.xz.ARMThumbOptions
import org.tukaani.xz.FilterOptions
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Repacks the Python that comes with youtubedl-android without the parts yt-dlp never loads, and with XZ instead of
 * deflate. The library unpacks it again after an app update because the size of the archive changed.
 */
@CacheableTask
abstract class TrimPython : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val library: ConfigurableFileCollection

    @get:Input
    abstract val abis: ListProperty<String>

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    private class Packed(val entry: ZipArchiveEntry, val bytes: ByteArray)

    @TaskAction
    fun trim() {
        val root = output.get().asFile.apply { deleteRecursively() }
        ZipFile.builder().setFile(library.singleFile).get().use { aar ->
            abis.get().forEach { abi ->
                val original = File(temporaryDir, "$abi.zip")
                aar.getInputStream(aar.getEntry("jni/$abi/$ARCHIVE")).use { input -> original.outputStream().use(input::copyTo) }
                repack(original, File(root, "$abi/$ARCHIVE").apply { parentFile.mkdirs() }, abi)
                original.delete()
            }
        }
    }

    private fun repack(from: File, to: File, abi: String) {
        ZipFile.builder().setFile(from).get().use { zip ->
            val entries = zip.entriesInPhysicalOrder.toList()
            val unused = UNUSED.filter { pattern -> entries.none { pattern.matches(it.name) } }
            if (unused.isNotEmpty()) throw GradleException("Python for $abi changed, nothing matches: $unused")
            val kept = entries.filter { entry -> UNUSED.none { it.matches(entry.name) } }
                .map { it to zip.getInputStream(it).use { input -> input.readBytes() } }
            val packed = kept.parallelStream().map { (entry, bytes) -> pack(entry, bytes, abi) }.toList()
            ZipArchiveOutputStream(to).use { out ->
                packed.forEach { out.addRawArchiveEntry(it.entry, it.bytes.inputStream()) }
            }
        }
    }

    private fun pack(original: ZipArchiveEntry, bytes: ByteArray, abi: String): Packed {
        // Keeps the permissions, and the mark that says an entry is a link.
        val entry = ZipArchiveEntry(original.name).apply {
            time = original.time
            unixMode = original.unixMode
            size = bytes.size.toLong()
            crc = original.crc
        }
        val xz = if (original.isDirectory || original.isUnixSymlink) bytes else compress(bytes, filters(original.name, bytes, abi))
        val smaller = xz.size < bytes.size
        entry.method = if (smaller) ZipMethod.XZ.code else ZipMethod.STORED.code
        val content = if (smaller) xz else bytes
        entry.compressedSize = content.size.toLong()
        return Packed(entry, content)
    }

    private fun filters(name: String, bytes: ByteArray, abi: String): Array<FilterOptions> {
        // The phone reserves as much memory as the dictionary, so it is never larger than the file needs.
        val lzma = LZMA2Options(LZMA2Options.PRESET_MAX).apply { dictSize = bytes.size.coerceIn(LZMA2Options.DICT_SIZE_MIN, MAX_DICTIONARY) }
        if (".so" !in name) return arrayOf(lzma)
        val code: FilterOptions = when (abi) {
            "arm64-v8a" -> ARM64Options()
            else -> ARMThumbOptions()
        }
        return arrayOf(code, lzma)
    }

    private fun compress(bytes: ByteArray, filters: Array<FilterOptions>) =
        ByteArrayOutputStream().also { out -> XZOutputStream(out, filters).use { it.write(bytes) } }.toByteArray()

    private companion object {
        const val ARCHIVE = "libpython.zip.so"
        const val MAX_DICTIONARY = 8 shl 20

        /** Every pattern must match something, so that a new version of the library cannot make one pointless unnoticed. */
        val UNUSED = listOf(
            // For compiling programs against QuickJS.
            """usr/lib/quickjs/.*\.a""",
            // Only the FFmpeg of youtubedl-android used it.
            """usr/lib/libc\+\+_shared\.so""",
            // Browser cookies.
            """usr/lib/libsqlite3\..*""",
            """usr/lib/python3\.12/sqlite3/.*""",
            """usr/lib/python3\.12/lib-dynload/_sqlite3\..*""",
            // A terminal, and small databases.
            """usr/lib/lib(n?curses|termcap|tic|tinfo|readline|history|form|menu|panel|gdbm).*""",
            """usr/lib/python3\.12/curses/.*""",
            """usr/lib/python3\.12/lib-dynload/(_curses|_curses_panel|readline|_gdbm|_dbm)\..*""",
            // Python's tests and examples.
            """usr/lib/python3\.12/lib-dynload/(_test|_ctypes_test|_xxtest|xxlimited|xxsubtype).*""",
            // Developer tools.
            """usr/lib/python3\.12/lib2to3/.*""",
            """usr/lib/python3\.12/(pydoc|doctest)\.py""",
            // Chinese, Japanese and Korean encodings from before UTF-8.
            """usr/lib/python3\.12/lib-dynload/_codecs_(cn|hk|iso2022|jp|kr|tw)\..*""",
            // Cryptography with elliptic curves. yt-dlp uses AES and RSA.
            """usr/lib/python3\.12/site-packages/Cryptodome/PublicKey/_(ec_ws|ed448|ed25519|curve448|curve25519)\..*""",
        ).map(::Regex)
    }
}
