package com.downloader.app.whatsapp

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import com.downloader.app.core.StatusItem
import com.downloader.app.core.WhatsAppAccount
import com.downloader.app.core.WhatsAppStatusSource
import java.io.FileNotFoundException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class SafWhatsAppStatusSource(context: Context) : WhatsAppStatusSource {
    private val appContext = context.applicationContext
    private val resolver get() = appContext.contentResolver
    private val packageManager get() = appContext.packageManager

    override fun isInstalled(account: WhatsAppAccount): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(
                account.packageName,
                PackageManager.PackageInfoFlags.of(0L),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(account.packageName, 0)
        }
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    override fun accessIntent(account: WhatsAppAccount): Intent {
        val initialUri = DocumentsContract.buildDocumentUri(
            EXTERNAL_STORAGE_AUTHORITY,
            statusDocumentId(currentStatusPath(account, Build.VERSION.SDK_INT)),
        )
        return Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
            )
            putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
        }
    }

    override fun grantAccess(account: WhatsAppAccount, folder: Uri): Boolean {
        if (!isMatchingStatusTreeUri(folder, account)) {
            return false
        }
        return try {
            resolver.takePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * After an update from Android 10 WhatsApp moves its files, and may leave an empty folder behind. Access to that one
     * does not count, or the screen would stay empty and never ask for the new one. On Android 10 the newer place
     * counts as soon as it exists, because the user went there on purpose.
     */
    override fun hasAccess(account: WhatsAppAccount): Boolean {
        val currentPath = currentStatusPath(account, Build.VERSION.SDK_INT)
        return grantedTrees(account).any { tree ->
            matchesStatusDocumentId(tree.authority, DocumentsContract.getTreeDocumentId(tree), currentPath) ||
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) hasStatuses(tree) else exists(tree)
        }
    }

    override suspend fun list(account: WhatsAppAccount): List<StatusItem> =
        withContext(Dispatchers.IO) {
            mergeStatuses(grantedTrees(account).map { readFolder(it) })
        }

    /** Empty if the folder is gone or access to it was taken away. */
    private suspend fun readFolder(treeUri: Uri): List<StatusItem> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri),
        )
        val items = mutableListOf<StatusItem>()
        try {
            resolver.query(childrenUri, STATUS_PROJECTION, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modifiedCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                while (cursor.moveToNext()) {
                    coroutineContext.ensureActive()
                    val documentId = if (idCol >= 0 && !cursor.isNull(idCol)) {
                        cursor.getString(idCol)
                    } else {
                        continue
                    }
                    val name = if (nameCol >= 0 && !cursor.isNull(nameCol)) {
                        cursor.getString(nameCol)
                    } else {
                        continue
                    }
                    if (name.isBlank()) continue

                    val mimeType = if (mimeCol >= 0 && !cursor.isNull(mimeCol)) {
                        cursor.getString(mimeCol)
                    } else {
                        null
                    }
                    val kind = resolveStatusMediaKind(mimeType, name) ?: continue
                    val modifiedAt = if (modifiedCol >= 0 && !cursor.isNull(modifiedCol)) {
                        cursor.getLong(modifiedCol)
                    } else {
                        0L
                    }
                    val sizeBytes = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) {
                        cursor.getLong(sizeCol)
                    } else {
                        0L
                    }
                    val itemUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
                    items += StatusItem(
                        uri = itemUri.toString(),
                        name = name,
                        kind = kind,
                        modifiedAt = modifiedAt,
                        sizeBytes = sizeBytes,
                    )
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: FileNotFoundException) {
            return emptyList()
        } catch (_: IllegalArgumentException) {
            return emptyList()
        }
        return items
    }

    private fun grantedTrees(account: WhatsAppAccount): List<Uri> =
        resolver.persistedUriPermissions
            .filter { it.isReadPermission && isMatchingStatusTreeUri(it.uri, account) }
            .map { it.uri }

    private fun exists(treeUri: Uri): Boolean =
        find(DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))) { true }

    private fun hasStatuses(treeUri: Uri): Boolean =
        find(DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))) {
            val mimeType = it.getString(it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE))
            val name = it.getString(it.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME))
            resolveStatusMediaKind(mimeType, name) != null
        }

    /** Whether [uri] answers with a row that [matches]. */
    private fun find(uri: Uri, matches: (Cursor) -> Boolean): Boolean = try {
        resolver.query(uri, STATUS_PROJECTION, null, null, null)?.use { cursor ->
            generateSequence { cursor.takeIf { it.moveToNext() } }.any(matches)
        } ?: false
    } catch (_: SecurityException) {
        false
    } catch (_: FileNotFoundException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }

    private fun isMatchingStatusTreeUri(uri: Uri, account: WhatsAppAccount): Boolean {
        if (uri.authority != EXTERNAL_STORAGE_AUTHORITY) {
            return false
        }
        val treeDocumentId = try {
            DocumentsContract.getTreeDocumentId(uri)
        } catch (_: IllegalArgumentException) {
            return false
        }
        return isStatusFolder(uri.authority, treeDocumentId, account)
    }

    private companion object {
        val STATUS_PROJECTION = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
    }
}
