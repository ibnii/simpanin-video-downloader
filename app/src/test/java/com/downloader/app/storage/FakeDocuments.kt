package com.downloader.app.storage

import android.Manifest
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import com.downloader.app.whatsapp.EXTERNAL_STORAGE_AUTHORITY
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import org.robolectric.Robolectric

/** Answers like Android's own provider for the phone's storage, including its limits, but from the folder [root]. */
class FakeDocuments : DocumentsProvider() {
    lateinit var root: File

    /** Thrown by every look at a single document. */
    var failure: RuntimeException? = null

    override fun onCreate() = true

    override fun queryRoots(projection: Array<String>?): Cursor = MatrixCursor(COLUMNS)

    override fun queryDocument(documentId: String, projection: Array<String>?): Cursor {
        failure?.let { throw it }
        return cursorOf(projection, listOf(fileOf(documentId)))
    }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<String>?, sortOrder: String?): Cursor =
        cursorOf(projection, fileOf(parentDocumentId).listFiles().orEmpty().toList())

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean = try {
        fileOf(documentId).canonicalFile.startsWith(fileOf(parentDocumentId).canonicalFile)
    } catch (e: IOException) {
        throw IllegalArgumentException("Failed to determine if $documentId is child of $parentDocumentId: $e")
    }

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        val file = uniqueFile(fileOf(parentDocumentId), displayName)
        check(if (mimeType == Document.MIME_TYPE_DIR) file.mkdir() else file.createNewFile()) { "Failed to create $file" }
        return idOf(file)
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        val before = fileOf(documentId)
        val after = uniqueFile(before.parentFile!!, displayName)
        check(before.renameTo(after)) { "Failed to rename to $after" }
        return idOf(after)
    }

    override fun deleteDocument(documentId: String) {
        val file = fileOf(documentId)
        check(file.deleteRecursively()) { "Failed to delete $file" }
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor =
        ParcelFileDescriptor.open(
            fileOf(documentId),
            if ('w' in mode) ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_TRUNCATE else ParcelFileDescriptor.MODE_READ_ONLY,
        )

    private fun fileOf(documentId: String): File {
        val file = File(root, documentId.substringAfter(':'))
        if (!file.exists()) throw FileNotFoundException("Missing file for $documentId at $file")
        return file
    }

    private fun idOf(file: File) = "primary:" + file.relativeTo(root).invariantSeparatorsPath

    private fun uniqueFile(dir: File, displayName: String): File {
        val name = displayName.substringBeforeLast('.')
        val extension = displayName.substringAfterLast('.', "")
        val taken = dir.list().orEmpty()
        return (0 until NAMES).map { formatFileName(name, extension, it) }
            .firstOrNull { candidate -> taken.none { it.equals(candidate, ignoreCase = true) } }
            ?.let { File(dir, it) }
            ?: throw FileNotFoundException("Failed to create unique file")
    }

    private fun cursorOf(projection: Array<String>?, files: List<File>): Cursor {
        val cursor = MatrixCursor(projection ?: COLUMNS)
        files.forEach { file ->
            cursor.newRow()
                .add(Document.COLUMN_DOCUMENT_ID, idOf(file))
                .add(Document.COLUMN_DISPLAY_NAME, file.name)
                .add(Document.COLUMN_MIME_TYPE, if (file.isDirectory) Document.MIME_TYPE_DIR else "application/octet-stream")
        }
        return cursor
    }

    companion object {
        /** How many files of one name Android accepts. */
        const val NAMES = 32

        private val COLUMNS = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)

        fun install(root: File): FakeDocuments {
            val info = ProviderInfo().apply {
                authority = EXTERNAL_STORAGE_AUTHORITY
                exported = true
                grantUriPermissions = true
                readPermission = Manifest.permission.MANAGE_DOCUMENTS
                writePermission = Manifest.permission.MANAGE_DOCUMENTS
            }
            return Robolectric.buildContentProvider(FakeDocuments::class.java).create(info).get().also { it.root = root }
        }
    }
}
