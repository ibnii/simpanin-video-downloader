package com.downloader.app.storage

import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import com.downloader.app.core.HOME_FOLDER
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.StoredMedia
import java.io.File
import java.io.OutputStream

/**
 * Shared files in Simpanin next to DCIM and Download. The app creates that folder itself, which Android only
 * allows with access to all files. Files kept out of the gallery go to [PRIVATE_NAME] inside it.
 */
internal class HomeFolder(private val context: Context) : FileFolder(context) {

    suspend fun write(
        meta: MediaMeta,
        mimeType: String,
        toGallery: Boolean,
        writer: suspend (OutputStream) -> Long,
    ): StoredMedia {
        val folder = if (toGallery) root() else File(root(), PRIVATE_NAME).also(::hideFromGallery)
        val saved = saveFile(folder, meta, writer)
        if (toGallery) MediaScannerConnection.scanFile(context, arrayOf(saved.file.path), arrayOf(mimeType), null)
        return StoredMedia(uriOf(saved.file).toString(), inGallery = toGallery, saved.sizeBytes, mimeType, meta)
    }

    override fun rootNamed(pathName: String): File? = if (pathName == PATH_NAME) root() else null

    override fun isReachable(): Boolean = hasAccess()

    override suspend fun deleteLeftovers() {
        if (hasAccess()) cleanUpEach(listOf(root(), File(root(), PRIVATE_NAME)), ::deleteLeftoversBelow)
    }

    companion object {
        private const val NAME = "Simpanin"
        private const val PRIVATE_NAME = "Pribadi"
        private const val PATH_NAME = "home_folder"

        /** Where files kept out of the gallery are, as shown to the user. */
        const val PRIVATE_LABEL = "$NAME/$PRIVATE_NAME"

        /** How the folder picker names the same folder. */
        const val DOCUMENT_ID = "primary:$NAME"

        /** Android 10 has no such access, so there the folder picker is the only way. */
        val isSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

        fun hasAccess(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()

        /** Whether [folder], a value of AppSettings.downloadFolder, is this one and can be used now. */
        fun isInUse(folder: String?): Boolean = folder == HOME_FOLDER && hasAccess()

        fun isHomeFile(uri: Uri): Boolean = uri.pathSegments.firstOrNull() == PATH_NAME

        /** False if Android does not let the app create it after all. */
        fun create(): Boolean = root().run { isDirectory || mkdirs() || isDirectory }

        /** The switch for this app first, then the list of all apps for phones without that screen. */
        fun accessIntents(context: Context): List<Intent> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            listOf(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.fromParts("package", context.packageName, null)),
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
            )
        } else {
            emptyList()
        }

        @Suppress("DEPRECATION")
        private fun root() = File(Environment.getExternalStorageDirectory(), NAME)
    }
}
