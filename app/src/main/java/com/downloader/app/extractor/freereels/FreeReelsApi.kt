package com.downloader.app.extractor.freereels

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.EpisodeAccess
import com.downloader.app.core.Platform
import com.downloader.app.core.link.parseLink
import com.downloader.app.extractor.array
import com.downloader.app.extractor.await
import com.downloader.app.extractor.bool
import com.downloader.app.extractor.errorForStatus
import com.downloader.app.extractor.int
import com.downloader.app.extractor.obj
import com.downloader.app.extractor.parseObject
import com.downloader.app.extractor.retryWhenRefused
import com.downloader.app.extractor.string
import com.downloader.app.extractor.text
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** [playlistUrl] and [subtitleUrl] are null when the drama does not offer them. */
internal data class FreeReelsEpisode(
    val id: String,
    val number: Int,
    val access: EpisodeAccess,
    val playlistUrl: String?,
    val subtitleUrl: String?,
)

internal data class FreeReelsDrama(
    val id: String,
    val title: String,
    val coverUrl: String?,
    val episodes: List<FreeReelsEpisode>,
)

/** Undocumented endpoints of the FreeReels app, used as a guest. Without a [signKey] every link is refused. */
internal class FreeReelsApi(
    private val http: OkHttpClient,
    private val signKey: String,
    private val baseUrl: String = "https://apiv2.free-reels.com/frv2-api",
) {
    private class Session(val key: String, val secret: String)

    private val deviceId = UUID.randomUUID().toString()
    private val sessionLock = Mutex()
    private var session: Session? = null

    /** The drama behind a share link. The page a short link leads to is not opened, because its address names the sharer. */
    suspend fun seriesId(link: String): String? {
        requireKey()
        idIn(link)?.let { return it }
        val direct = http.newBuilder().followRedirects(false).followSslRedirects(false).build()
        return withContext(Dispatchers.IO) {
            direct.newCall(Request.Builder().url(link).build()).await().use { response ->
                if (!response.isRedirect) throw DownloadException(errorForStatus(response.code), "HTTP ${response.code}")
                response.header("Location")?.let(::idIn)
            }
        }
    }

    suspend fun drama(seriesId: String): FreeReelsDrama {
        requireKey()
        val url = "$baseUrl/drama/info_v2".toHttpUrl().newBuilder().addQueryParameter("series_id", seriesId).build()
        val json = retryWhenRefused(listOf(1_000, 2_000, 4_000)) {
            val first = session(refused = null)
            val answer = answer(Request.Builder().url(url), first)
            if (answer.int("code") != EXPIRED) return@retryWhenRefused answer
            answer(Request.Builder().url(url), session(refused = first)).also {
                if (it.int("code") == EXPIRED) throw DownloadException(DownloadError.RATE_LIMITED, "Guest session refused")
            }
        }
        return parseDrama(json) ?: throw DownloadException(DownloadError.NOT_FOUND, "No drama $seriesId")
    }

    suspend fun subtitle(url: String): String = retryWhenRefused {
        text(Request.Builder().url(url).build()).also {
            if (it.isBlank()) throw DownloadException(DownloadError.RATE_LIMITED, "Empty subtitle")
        }
    }

    suspend fun hasIndonesianDub(playlistUrl: String): Boolean = retryWhenRefused {
        val playlist = playlist(playlistUrl).text
        if ("#EXTM3U" !in playlist) throw DownloadException(DownloadError.RATE_LIMITED, "Not a playlist")
        namesIndonesianDub(playlist)
    }

    /** Asks only once, and returns whatever the answer is. */
    suspend fun playlist(url: String): FetchedPlaylist =
        fetch(Request.Builder().url(url).build()) { FetchedPlaylist(it.text(), it.request.url) }

    private fun requireKey() {
        if (signKey.isEmpty()) throw DownloadException(DownloadError.UNSUPPORTED_LINK, "Built without a FreeReels key")
    }

    private fun idIn(link: String): String? =
        parseLink(link)?.takeIf { it.platform == Platform.FREEREELS && "/share/" in it.url }?.url?.substringAfterLast('/')

    /** Concurrent downloads share one guest. [refused] is replaced unless another download already did so. */
    private suspend fun session(refused: Session?): Session = sessionLock.withLock {
        session?.takeIf { it !== refused } ?: login().also { session = it }
    }

    private suspend fun login(): Session {
        val body = """{"device_id":"$deviceId","device_name":"Android","sign":"${md5(signKey + deviceId)}"}"""
        val data = answer(
            Request.Builder().url("$baseUrl/anonymous/login").post(body.toRequestBody("application/json".toMediaType())),
            session = null,
        ).obj("data")
        return Session(
            data.string("auth_key") ?: throw DownloadException(DownloadError.RATE_LIMITED, "Guest login refused"),
            data.string("auth_secret") ?: throw DownloadException(DownloadError.RATE_LIMITED, "Guest login refused"),
        )
    }

    private suspend fun answer(request: Request.Builder, session: Session?): JsonObject {
        request.header("Content-Type", "application/json")
            .header("app-name", "com.freereels.app")
            .header("app-version", "2.3.40")
            .header("device", "android")
            .header("device-id", deviceId)
            .header("language", "id-ID")
        if (session != null) {
            val signature = md5("$signKey&${session.secret}")
            request.header(
                "Authorization",
                "oauth_signature=$signature,oauth_token=${session.key},ts=${System.currentTimeMillis()}",
            )
        }
        return parseObject(text(request.build())) ?: throw DownloadException(DownloadError.RATE_LIMITED, "Answer is not JSON")
    }

    private suspend fun text(request: Request): String = fetch(request) { it.text() }

    private suspend fun <T> fetch(request: Request, read: suspend (Response) -> T): T = withContext(Dispatchers.IO) {
        http.newCall(request).await().use { response ->
            if (!response.isSuccessful) throw DownloadException(errorForStatus(response.code), "HTTP ${response.code}")
            read(response)
        }
    }

    internal companion object {
        /** Errors arrive inside a successful HTTP answer. */
        private const val EXPIRED = 401
        private const val INDONESIAN = "id-ID"

        fun parseDrama(json: JsonObject): FreeReelsDrama? {
            val info = json.obj("data").obj("info") ?: return null
            return FreeReelsDrama(
                id = info.string("id") ?: return null,
                title = info.string("name") ?: return null,
                coverUrl = info.string("cover")?.takeIf(::isSecure),
                episodes = info.array("episode_list").mapNotNull(::parseEpisode)
                    .distinctBy(FreeReelsEpisode::id).sortedBy(FreeReelsEpisode::number),
            )
        }

        /** Without a clear sign that an episode may be watched, it counts as locked. Its price is set even when it is free. */
        private fun parseEpisode(item: JsonElement): FreeReelsEpisode? {
            val playlist = listOf("external_audio_h264_m3u8", "m3u8_url", "external_audio_h265_m3u8")
                .firstNotNullOfOrNull { key -> item.string(key)?.takeIf(::isSecure) }
            val isOpen = item.bool("unlock") == true && playlist != null
            return FreeReelsEpisode(
                id = item.string("id") ?: return null,
                number = item.int("index") ?: return null,
                access = if (isOpen) EpisodeAccess.FREE else EpisodeAccess.LOCKED,
                playlistUrl = playlist,
                subtitleUrl = item.array("subtitle_list").firstOrNull { it.string("language") == INDONESIAN }
                    .string("subtitle")?.takeIf(::isSecure),
            )
        }

        /** The drama itself does not say which languages it is spoken in; only its master playlist does. */
        fun namesIndonesianDub(playlist: String): Boolean = playlist.lineSequence().any {
            it.startsWith("#EXT-X-MEDIA:") && "TYPE=AUDIO" in it && "NAME=\"$INDONESIAN\"" in it
        }

        private fun isSecure(url: String) = url.startsWith("https://")

        private fun md5(text: String): String =
            MessageDigest.getInstance("MD5").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
