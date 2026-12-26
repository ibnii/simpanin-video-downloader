package com.downloader.app.update

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.extractor.array
import com.downloader.app.extractor.await
import com.downloader.app.extractor.downloadTo
import com.downloader.app.extractor.errorForStatus
import com.downloader.app.extractor.long
import com.downloader.app.extractor.parseObject
import com.downloader.app.extractor.string
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.Instant
import java.time.format.DateTimeParseException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class AppRelease(val version: String, val publishedAt: Instant?, val notes: List<String>, val apk: Apk?) {
    /** [sha256] is lower-case hex, or null when GitHub does not report one. */
    data class Apk(val url: String, val sizeBytes: Long, val sha256: String?)
}

/** Reads this project's GitHub Releases. Android itself checks that an update is signed with the same key. */
class AppUpdater(private val http: OkHttpClient, private val folder: File, private val abis: List<String>) {

    suspend fun latest(): AppRelease = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(LATEST_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", USER_AGENT)
            .build()
        http.newCall(request).await().use { response ->
            if (!response.isSuccessful) throw DownloadException(errorForStatus(response.code), "HTTP ${response.code}")
            val body = try {
                response.body.string()
            } catch (e: IOException) {
                throw DownloadException(DownloadError.NO_INTERNET, e.message.orEmpty(), e)
            }
            parseRelease(body, abis) ?: throw DownloadException(DownloadError.UNKNOWN, "Unreadable release")
        }
    }

    suspend fun download(release: AppRelease, onProgress: (Int?) -> Unit): File = withContext(Dispatchers.IO) {
        val apk = release.apk ?: throw DownloadException(DownloadError.NOT_FOUND, "No APK for $abis")
        clear()
        folder.mkdirs()
        // The version comes from the network, so it never becomes part of the path.
        val file = http.downloadTo(apk.url, USER_AGENT, onProgress) { File(folder, "simpanin.apk") }
        if (apk.sha256 != null && file.sha256() != apk.sha256) {
            file.delete()
            throw DownloadException(DownloadError.UNKNOWN, "Checksum mismatch")
        }
        file
    }

    fun clear() {
        folder.deleteRecursively()
    }

    companion object {
        private const val REPOSITORY = "ibnii/simpanin-video-downloader"
        private const val LATEST_URL = "https://api.github.com/repos/$REPOSITORY/releases/latest"
        private const val USER_AGENT = "Simpanin-Android"
        const val RELEASES_PAGE = "https://github.com/$REPOSITORY/releases/latest"
    }
}

/** [abis] is in the phone's order of preference. */
internal fun parseRelease(text: String, abis: List<String>): AppRelease? {
    val json = parseObject(text) ?: return null
    val version = json.string("tag_name")?.removePrefix("v") ?: return null
    val assets = json.array("assets")
    val asset = abis.firstNotNullOfOrNull { abi -> assets.firstOrNull { it.string("name").orEmpty().endsWith("$abi.apk") } }
    val url = asset?.string("browser_download_url")?.takeIf { it.startsWith("https://github.com/") }
    return AppRelease(
        version = version,
        publishedAt = json.string("published_at")?.let {
            try {
                Instant.parse(it)
            } catch (_: DateTimeParseException) {
                null
            }
        },
        notes = releaseNotes(json.string("body").orEmpty()),
        apk = url?.let {
            AppRelease.Apk(it, asset.long("size") ?: 0L, asset.string("digest")?.removePrefix("sha256:")?.lowercase())
        },
    )
}

/** Only the first list holds the changes. Later ones cover limits and how to install. */
private fun releaseNotes(body: String): List<String> = body.lineSequence().map(String::trim)
    .dropWhile { !it.isBullet() }
    .takeWhile { it.isBullet() }
    .map { it.drop(2).replace("**", "").replace("`", "") }
    .toList()

private fun String.isBullet() = startsWith("- ") || startsWith("* ")

/** Compares number by number: as text, "1.10.0" would come before "1.9.0". */
internal fun isNewer(candidate: String, installed: String): Boolean {
    fun numbers(version: String) = version.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val (new, old) = numbers(candidate) to numbers(installed)
    for (index in 0 until maxOf(new.size, old.size)) {
        val difference = new.getOrElse(index) { 0 }.compareTo(old.getOrElse(index) { 0 })
        if (difference != 0) return difference > 0
    }
    return false
}

private fun File.sha256(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
