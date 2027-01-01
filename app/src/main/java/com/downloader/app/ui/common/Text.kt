package com.downloader.app.ui.common

import com.downloader.app.core.DownloadError
import com.downloader.app.core.MediaKind
import com.downloader.app.core.WaitReason
import java.util.Locale

/** What went wrong and what the user can do about it. */
fun DownloadError.message(): String = when (this) {
    DownloadError.UNSUPPORTED_LINK -> "Link ini belum didukung. Salin link langsung dari videonya."
    DownloadError.PRIVATE -> "Konten ini privat, jadi tidak bisa diunduh."
    DownloadError.LOGIN_REQUIRED -> "Konten ini hanya terbuka untuk pengguna yang login."
    DownloadError.REGION_BLOCKED -> "Konten ini tidak tersedia di wilayah Anda."
    DownloadError.EPISODE_LOCKED -> "Episode ini sedang terkunci di aplikasi asalnya."
    DownloadError.NOT_FOUND -> "Konten tidak ditemukan. Mungkin sudah dihapus."
    DownloadError.LIVE_STREAM -> "Siaran ini masih berlangsung atau belum dimulai. Coba lagi setelah siarannya selesai."
    DownloadError.RATE_LIMITED -> "Server menolak untuk sementara. Coba lagi beberapa menit lagi."
    DownloadError.NO_INTERNET -> "Koneksi terputus. Periksa internet, lalu coba lagi."
    DownloadError.STORAGE_FULL -> "Penyimpanan HP penuh. Kosongkan ruang, lalu coba lagi."
    DownloadError.UNKNOWN -> "Terjadi kesalahan. Coba lagi, atau perbarui mesin unduh lewat Pengaturan, Pembaruan."
}

/** What a queued download waits for. */
fun WaitReason.label(): String = when (this) {
    WaitReason.TURN -> "Menunggu giliran"
    WaitReason.WIFI -> "Menunggu Wi-Fi"
    WaitReason.INTERNET -> "Menunggu internet"
}

const val SAVE_FAILED = "Perubahan belum tersimpan. Periksa ruang kosong di HP, lalu coba lagi."

/** The files are still on the phone, so they stay in the list as well. */
fun deleteFailedMessage(count: Int): String =
    (if (count == 1) "File" else "$count file") + " belum terhapus. Pastikan izin foldernya masih menyala, lalu coba lagi."

/** False when the same link would only fail again with the same message. */
fun DownloadError.canRetry(): Boolean = when (this) {
    DownloadError.LIVE_STREAM, DownloadError.RATE_LIMITED, DownloadError.NO_INTERNET, DownloadError.STORAGE_FULL,
    DownloadError.UNKNOWN -> true
    DownloadError.UNSUPPORTED_LINK, DownloadError.PRIVATE, DownloadError.LOGIN_REQUIRED,
    DownloadError.REGION_BLOCKED, DownloadError.EPISODE_LOCKED, DownloadError.NOT_FOUND -> false
}

fun MediaKind.label(): String = when (this) {
    MediaKind.VIDEO -> "Video"
    MediaKind.IMAGE -> "Foto"
    MediaKind.AUDIO -> "Audio"
}

fun formatSize(bytes: Long): String {
    val id = Locale.forLanguageTag("id")
    return when {
        bytes >= 1_000_000_000 -> String.format(id, "%.1f GB", bytes / 1e9)
        bytes >= 1_000_000 -> String.format(id, "%.1f MB", bytes / 1e6)
        else -> "${(bytes + 999) / 1000} KB"
    }
}

fun formatDuration(seconds: Int): String {
    val hours = seconds / 3600
    val minutes = seconds % 3600 / 60
    val rest = seconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, rest) else "%d:%02d".format(minutes, rest)
}

/** Video heights offered as the usual quality. */
val VIDEO_HEIGHTS = listOf(2160, 1440, 1080, 720, 480, 360)
