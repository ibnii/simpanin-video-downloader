package com.downloader.app.extractor.pinedrama

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.core.Episode
import com.downloader.app.core.EpisodeAccess
import com.downloader.app.extractor.BROWSER_USER_AGENT
import com.downloader.app.extractor.array
import com.downloader.app.extractor.await
import com.downloader.app.extractor.bool
import com.downloader.app.extractor.errorForStatus
import com.downloader.app.extractor.int
import com.downloader.app.extractor.long
import com.downloader.app.extractor.obj
import com.downloader.app.extractor.parseObject
import com.downloader.app.extractor.retryWhenRefused
import com.downloader.app.extractor.string
import com.downloader.app.extractor.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

internal const val PINEDRAMA_USER_AGENT =
    "com.ss.android.ttmd.video/48.1.5 (Linux; U; Android 14; en_US; Pixel 8; Build/AP2A; Cronet/119.0.6045.193)"

internal data class DramaVideo(
    val collectionId: String?,
    val collectionName: String?,
    val coverUrl: String?,
    val streams: List<DramaStream>,
    /** Works without a choice of quality. */
    val defaultUrls: List<String>,
) {
    /** The best stream that does not exceed [height], or the smallest one if all of them do. */
    fun playUrls(height: Int): List<String> {
        val fitting = streams.filter { it.height <= height }
            .ifEmpty { streams.filter { stream -> stream.height == streams.minOf { it.height } } }
        val best = fitting.maxWithOrNull(compareBy({ it.height }, { it.isH264 }, { it.bitRate }))
        return (best?.urls.orEmpty() + defaultUrls).distinct()
    }
}

/** [height] is the short side, or 0 if unknown. */
internal data class DramaStream(val height: Int, val isH264: Boolean, val bitRate: Long, val urls: List<String>)

/** Undocumented endpoints of the PineDrama app that answer without an account. */
internal class PineDramaApi(private val http: OkHttpClient) {

    suspend fun video(videoId: String): DramaVideo? {
        // The server expects numbers here, and they do not fit in a JSON double.
        val body = """{"video_ids":[$videoId]}""".toRequestBody("application/json".toMediaType())
        return parseVideo(call("tiktok/v1/paid_content/mini_drama/video_by_ids", body = body))
    }

    suspend fun episodes(collectionId: String): List<Episode> =
        parseEpisodes(call("tiktok/md/collection/episode_panel/v1/", query = mapOf("collection_id" to collectionId)))

    /** Follows a share link and returns the numeric id at the end of the page it leads to. */
    suspend fun idFromShareLink(url: String): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", BROWSER_USER_AGENT).build()
        http.newCall(request).await().use { response ->
            response.request.url.pathSegments.lastOrNull { segment -> segment.length in 15..20 && segment.all(Char::isDigit) }
        }
    }

    private suspend fun call(
        path: String,
        query: Map<String, String> = emptyMap(),
        body: RequestBody? = null,
    ): JsonObject {
        val url = "https://api.tiktokv.com/$path".toHttpUrl().newBuilder().apply {
            (COMMON_QUERY + query).forEach { (key, value) -> addQueryParameter(key, value) }
        }.build()
        val request = Request.Builder().url(url)
            .header("User-Agent", PINEDRAMA_USER_AGENT)
            .header("Accept", "application/json")
            .apply { if (body != null) post(body) }
            .build()
        return retryWhenRefused(listOf(1_000, 2_000, 4_000)) {
            withContext(Dispatchers.IO) {
                http.newCall(request).await().use { response ->
                    if (!response.isSuccessful) throw DownloadException(errorForStatus(response.code), "HTTP ${response.code}")
                    val json = parseObject(response.text())
                        ?: throw DownloadException(DownloadError.RATE_LIMITED, "Empty answer from $path")
                    when (val status = json.int("status_code") ?: 0) {
                        0 -> json
                        8 -> throw DownloadException(DownloadError.LOGIN_REQUIRED, "status $status")
                        else -> throw DownloadException(DownloadError.NOT_FOUND, "status $status ${json.string("status_msg")}")
                    }
                }
            }
        }
    }

    internal companion object {
        private val COMMON_QUERY = mapOf(
            "region" to "US",
            "language" to "en",
            "app_language" to "id",
            "aid" to "845221",
            "app_name" to "tiktok_drama",
            "device_platform" to "android",
            "version_code" to "480105",
        )

        fun parseEpisodes(json: JsonObject): List<Episode> = json.array("episode_list").mapNotNull { item ->
            val videoId = item.string("video_id") ?: return@mapNotNull null
            val number = item.int("num") ?: return@mapNotNull null
            Episode(videoId, number, accessOf(item))
        }.distinctBy(Episode::videoId).sortedBy(Episode::number)

        /** Without a clear sign that an episode may be watched, it counts as locked. */
        fun accessOf(item: JsonElement): EpisodeAccess = when {
            item.bool("has_purchased") == true -> EpisodeAccess.PURCHASED
            item.bool("is_limited_free") == true -> EpisodeAccess.LIMITED_FREE
            item.bool("is_paid") == false -> EpisodeAccess.FREE
            else -> EpisodeAccess.LOCKED
        }

        fun parseVideo(json: JsonObject): DramaVideo? {
            val item = json.array("video_list").firstOrNull() ?: return null
            val aweme = item.obj("video").obj("aweme") ?: return null
            val video = aweme.obj("video")
            val streams = video.array("bit_rate").map { rate ->
                val address = rate.obj("play_addr")
                DramaStream(
                    height = minOf(address.int("width") ?: 0, address.int("height") ?: 0),
                    isH264 = rate.int("is_bytevc1") == 0,
                    bitRate = rate.long("bit_rate") ?: 0L,
                    urls = address.urls(),
                )
            }
            return DramaVideo(
                collectionId = item.string("collection_id")?.takeIf { it != "0" },
                collectionName = aweme.obj("paid_content_info").string("collection_name"),
                coverUrl = video.obj("cover").urls().firstOrNull(),
                streams = streams.filter { it.urls.isNotEmpty() },
                defaultUrls = video.obj("play_addr").urls(),
            )
        }

        private fun JsonElement?.urls(): List<String> =
            array("url_list").mapNotNull { (it as? JsonPrimitive)?.content }
                .filter { it.startsWith("https://") }
    }
}
