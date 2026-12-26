package com.downloader.app.core

import android.content.Intent
import android.net.Uri

enum class WhatsAppAccount(val packageName: String, val statusPath: String) {
    PERSONAL("com.whatsapp", "Android/media/com.whatsapp/WhatsApp/Media/.Statuses"),
    BUSINESS("com.whatsapp.w4b", "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses"),
}

data class StatusItem(val uri: String, val name: String, val kind: MediaKind, val modifiedAt: Long, val sizeBytes: Long)

interface WhatsAppStatusSource {
    fun isInstalled(account: WhatsAppAccount): Boolean

    /** System folder picker, opened at the status folder of [account]. */
    fun accessIntent(account: WhatsAppAccount): Intent

    /** Keeps read access to the picked folder. Returns false, keeping nothing, if it is not [account]'s status folder. */
    fun grantAccess(account: WhatsAppAccount, folder: Uri): Boolean
    fun hasAccess(account: WhatsAppAccount): Boolean

    /** Viewed photo and video statuses, newest first. Empty when there is no access. */
    suspend fun list(account: WhatsAppAccount): List<StatusItem>
}
