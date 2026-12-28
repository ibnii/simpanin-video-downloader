package com.downloader.app.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.MediaStore
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.StoredMedia
import com.downloader.app.core.link.sanitizeFileName
import com.downloader.app.whatsapp.EXTERNAL_STORAGE_AUTHORITY
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Shared files in a folder the user picked, such as Simpanin next to DCIM and Download. */
internal class PickedFolder(private val context: Context) : MediaPlace {
    private val resolver = context.contentResolver

    /**
     * Android checks whether a name is free before it uses it, but not in one step. Without this, two downloads
     * that finish together could create a folder twice or overwrite each other.
     */
    private val nameLock = Mutex()

    /**
     * Keeps the access Android just gave. False for a folder that is not on the phone or its SD card.
     * Access to earlier folders is kept as well, because their files are still in the library.
     */
    fun accept(tree: Uri): Boolean {
        if (tree.authority != EXTERNAL_STORAGE_AUTHORITY) return false
        return try {
            resolver.takePersistableUriPermission(
                tree,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            true
        } catch (_: SecurityException) {
            false
        }
    }

    /** False once the folder is deleted or its access is taken away. */
    fun isUsable(tree: String): Boolean {
        val uri = Uri.parse(tree)
        return isGranted(uri) && exists(rootOf(uri).toString())
    }

    private fun isGranted(tree: Uri) = resolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission }

    /** False without access to the folder or without its SD card, when a file that exists looks deleted. */
    private fun isReachable(uri: Uri): Boolean {
        val folderId = DocumentsContract.getTreeDocumentId(uri)
        val volume = folderId.substringBefore(':')
        return isGranted(DocumentsContract.buildTreeDocumentUri(uri.authority, folderId)) &&
            (volume in INTERNAL_VOLUMES || MediaStore.getExternalVolumeNames(context).any { it.equals(volume, ignoreCase = true) })
    }

    suspend fun write(
        tree: String,
        meta: MediaMeta,
        mimeType: String,
        writer: suspend (OutputStream) -> Long,
    ): StoredMedia {
        val folder = nameLock.withLock {
            subFolders(meta).fold(rootOf(Uri.parse(tree))) { parent, name -> findFolder(parent, name) ?: create(parent, Document.MIME_TYPE_DIR, name) }
        }
        // Hidden until it is complete, so the gallery never shows half a video.
        var file = create(folder, PART_MIME_TYPE, PartNames.next())
        try {
            val sizeBytes = resolver.openOutputStream(file, "w")?.use { writer(it) }
                ?: throw IOException("Failed to open output stream for $file")
            file = nameLock.withLock { rename(file, folder, meta) }
            return StoredMedia(file.toString(), inGallery = true, sizeBytes, mimeType, meta)
        } catch (e: Throwable) {
            withContext(NonCancellable) { deleteQuietly(file) }
            throw e
        }
    }

    /** Android adds a number when the name is taken, but only up to a limit. */
    private fun rename(file: Uri, folder: Uri, meta: MediaMeta): Uri {
        val baseName = sanitizeFileName(meta.fileName)
        val extension = MediaMimeTypes.normalizeExtension(meta.extension)
        val name = formatFileName(baseName, extension)
        val refusal = try {
            DocumentsContract.renameDocument(resolver, file, name)?.let { return it }
            IOException("Failed to name $file")
        } catch (e: FileNotFoundException) {
            e
        }
        val names = childrenOf(folder).map { it.name }
        // Android reports a file or folder that disappeared in the same way.
        if (names.none { it.equals(name, ignoreCase = true) }) throw refusal
        val freeName = formatFileName(baseName, extension, freeNumber(baseName, extension, names))
        return DocumentsContract.renameDocument(resolver, file, freeName) ?: throw refusal
    }

    override fun openInputStream(uriString: String): InputStream =
        resolver.openInputStream(Uri.parse(uriString)) ?: throw FileNotFoundException("Failed to open $uriString")

    override fun delete(uriString: String) {
        val uri = Uri.parse(uriString)
        deleteQuietly(uri)
        if (exists(uriString) || !isReachable(uri)) throw IOException("Failed to delete $uriString")
    }

    private fun deleteQuietly(uri: Uri) {
        try {
            DocumentsContract.deleteDocument(resolver, uri)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Already removed, or its folder is.
        }
    }

    override fun exists(uriString: String): Boolean = try {
        resolver.query(Uri.parse(uriString), arrayOf(Document.COLUMN_DOCUMENT_ID), null, null)?.use { it.moveToFirst() } ?: false
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    override fun isGone(uriString: String): Boolean {
        val uri = Uri.parse(uriString)
        return isMissing(uri) && isReachable(uri)
    }

    private fun isMissing(uri: Uri): Boolean {
        // Unlike the resolver, a client does not answer with null as well when the provider itself is out of order.
        val client = resolver.acquireUnstableContentProviderClient(uri) ?: return false
        return try {
            client.use { it.query(uri, arrayOf(Document.COLUMN_DOCUMENT_ID), null, null)?.use { cursor -> !cursor.moveToFirst() } ?: true }
        } catch (e: IllegalArgumentException) {
            // Android fails to check that a deleted file is in the folder. Without its SD card the message is another one.
            e.message?.contains("Missing file for") == true
        }
    }

    override suspend fun deleteLeftovers() {
        val trees = resolver.persistedUriPermissions
            .filter { it.isWritePermission && isDocument(it.uri) && DocumentsContract.isTreeUri(it.uri) }
        cleanUpEach(trees.map { rootOf(it.uri) }) { root ->
            // The user may have picked a folder full of other things, so only the app's own folders are opened.
            val platforms = childrenOf(root).filter { child -> child.isFolder && PLATFORM_FOLDERS.any { it.equals(child.name, ignoreCase = true) } }
            cleanUpEach(platforms) { platform -> cleanUpEach(deleteLeftoversIn(platform)) { deleteLeftoversIn(it) } }
        }
    }

    /** Returns the folders in [folder]. */
    private fun deleteLeftoversIn(folder: Child): List<Child> {
        val (leftovers, others) = childrenOf(folder.uri).partition { PartNames.isLeftover(it.name) }
        leftovers.forEach { deleteQuietly(it.uri) }
        return others.filter { it.isFolder }
    }

    private fun rootOf(tree: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    private fun create(parent: Uri, mimeType: String, name: String): Uri =
        DocumentsContract.createDocument(resolver, parent, mimeType, name) ?: throw IOException("Failed to create $name in $parent")

    // The phone's storage ignores case, so "Cinta" and "cinta" are one folder.
    private fun findFolder(parent: Uri, name: String): Uri? =
        childrenOf(parent).firstOrNull { it.isFolder && it.name.equals(name, ignoreCase = true) }?.uri

    private class Child(val uri: Uri, val name: String, val isFolder: Boolean) {
        override fun toString() = uri.toString()
    }

    private fun childrenOf(parent: Uri): List<Child> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(parent, DocumentsContract.getDocumentId(parent))
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        return resolver.query(children, columns, null, null)?.use { cursor ->
            generateSequence { cursor.takeIf { it.moveToNext() } }
                .map {
                    Child(
                        uri = DocumentsContract.buildDocumentUriUsingTree(parent, it.getString(0)),
                        name = it.getString(1).orEmpty(),
                        isFolder = it.getString(2) == Document.MIME_TYPE_DIR,
                    )
                }
                .toList()
        }.orEmpty()
    }

    companion object {
        /** The phone's own storage, and the Documents folder in it. */
        private val INTERNAL_VOLUMES = setOf("primary", "home")

        private const val PART_MIME_TYPE = "application/octet-stream"

        /** Opens the picker at the top of the phone's storage. */
        val START: Uri = DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, "primary:")

        fun isDocument(uri: Uri) = uri.authority == EXTERNAL_STORAGE_AUTHORITY

        /** Works for the folder itself and for any file in it. */
        fun folderId(uriString: String): String = DocumentsContract.getTreeDocumentId(Uri.parse(uriString))

        fun label(tree: String): String = folderLabel(folderId(tree))
    }
}

/** Reads a document id such as "primary:Simpanin". Null stands for the folder used without a choice. */
internal fun folderLabel(documentId: String?): String {
    if (documentId == null) return "Download/Simpanin"
    val path = documentId.substringAfter(':').ifEmpty { null }
    return if (documentId.substringBefore(':') == "primary") path ?: "Memori internal" else listOfNotNull("Kartu SD", path).joinToString("/")
}
