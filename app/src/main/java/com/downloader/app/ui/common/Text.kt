package com.downloader.app.ui.common

import com.downloader.app.core.DownloadError
import com.downloader.app.core.MediaKind
import com.downloader.app.core.QualityOption
import java.util.Locale

/** What went wrong and what the user can do about it. */
fun DownloadError.message(): String = when (this) {
    DownloadError.UNSUPPORTED_LINK -> "Link ini belum didukung. Salin link langsung dari videonya."
    DownloadError.PRIVATE -> "Konten ini privat, jadi tidak bisa diunduh."
    DownloadError.LOGIN_REQUIRED -> "Konten ini hanya terbuka untuk pengguna yang login."
    DownloadError.REGION_BLOCKED -> "Konten ini tidak tersedia di wilayah Anda."
    DownloadError.EPISODE_LOCKED -> "Episode ini sedang terkunci di PineDrama."
    DownloadError.NOT_FOUND -> "Konten tidak ditemukan. Mungkin sudah dihapus."
    DownloadError.RATE_LIMITED -> "Server menolak untuk sementara. Coba lagi beberapa menit lagi."
    DownloadError.NO_INTERNET -> "Koneksi terputus. Periksa internet, lalu coba lagi."
    DownloadError.STORAGE_FULL -> "Penyimpanan HP penuh. Kosongkan ruang, lalu coba lagi."
    DownloadError.UNKNOWN -> "Unduhan gagal. Coba lagi, atau perbarui mesin unduh di Pengaturan."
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

/** The best quality that does not exceed [height], or the smallest one if all of them do. */
fun List<QualityOption>.preferred(height: Int): QualityOption? {
    val videos = filter { it.kind == MediaKind.VIDEO }
    return videos.filter { (it.height ?: 0) <= height }.maxByOrNull { it.height ?: 0 }
        ?: videos.minByOrNull { it.height ?: 0 }
        ?: firstOrNull()
}
