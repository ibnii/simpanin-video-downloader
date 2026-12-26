package com.downloader.app.whatsapp

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
            statusDocumentId(account.statusPath),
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

    override fun hasAccess(account: WhatsAppAccount): Boolean =
        findPersistedTreeUri(account) != null

    override suspend fun list(account: WhatsAppAccount): List<StatusItem> =
        withContext(Dispatchers.IO) {
            val treeUri = findPersistedTreeUri(account) ?: return@withContext emptyList()
            val treeDocumentId = try {
                DocumentsContract.getTreeDocumentId(treeUri)
            } catch (_: IllegalArgumentException) {
                return@withContext emptyList()
            }
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocumentId)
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
                return@withContext emptyList()
            } catch (_: FileNotFoundException) {
                return@withContext emptyList()
            } catch (_: IllegalArgumentException) {
                return@withContext emptyList()
            }
            items.sortedByDescending { it.modifiedAt }
        }

    private fun findPersistedTreeUri(account: WhatsAppAccount): Uri? =
        resolver.persistedUriPermissions.firstOrNull { permission ->
            permission.isReadPermission && isMatchingStatusTreeUri(permission.uri, account)
        }?.uri

    private fun isMatchingStatusTreeUri(uri: Uri, account: WhatsAppAccount): Boolean {
        if (uri.authority != EXTERNAL_STORAGE_AUTHORITY) {
            return false
        }
        val treeDocumentId = try {
            DocumentsContract.getTreeDocumentId(uri)
        } catch (_: IllegalArgumentException) {
            return false
        }
        return matchesStatusDocumentId(uri.authority, treeDocumentId, account.statusPath)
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
