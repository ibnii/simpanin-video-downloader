package com.downloader.app.core.link

import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import java.net.URI
import java.net.URISyntaxException

private const val URL_CHAR = """[A-Za-z0-9._~:/?#@!${'$'}&*+,;=%-]"""
private const val TRAILING_PUNCTUATION = ".,;:!?)]}>'\"»”’…"

// Consume full scheme-prefixed URLs in the first branch so host spoofing and redirect query
// strings are rejected as a unit instead of being re-scanned for embedded bare domains.
private val URL_REGEX = Regex(
    """(?i)(?:[a-z][a-z0-9+.-]*://$URL_CHAR+)""" +
        """|(?<![A-Za-z0-9._/@:-])(?:(?:www|m|music|vm|vt|shortdrama)\.)?(?:youtube\.com|youtu\.be|tiktok\.com|instagram\.com)$URL_CHAR*""" +
        """|(?<![A-Za-z0-9._/@:-])(?:apiv2\.free-reels\.com|m\.mydramawave\.com)$URL_CHAR*"""
)

private val YOUTUBE_HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com")
// Watch later, liked videos and liked music: everyone has their own, so without a login there is nothing behind them.
private val PERSONAL_LISTS = setOf("WL", "LL", "LM")
private val TIKTOK_MAIN_HOSTS = setOf("tiktok.com", "www.tiktok.com", "m.tiktok.com")
private val TIKTOK_SHORT_HOSTS = setOf("vm.tiktok.com", "vt.tiktok.com")
private val INSTAGRAM_HOSTS = setOf("instagram.com", "www.instagram.com")
private val INSTAGRAM_MEDIA_TYPES = setOf("p", "reel", "reels", "tv", "share")
private val PINEDRAMA_PREFIXES = setOf("drama", "shortdrama")

// yt-dlp only knows these pages under the www host.
private const val TIKTOK_ORIGIN = "https://www.tiktok.com"

private val ID_REGEX = Regex("""^[A-Za-z0-9_-]+$""")
private val INSTAGRAM_USERNAME_REGEX = Regex("""^[A-Za-z0-9._]+$""")
private val SCHEME_REGEX = Regex("""^[A-Za-z][A-Za-z0-9+.-]*://""")

fun parseLink(text: String): ParsedLink? {
    for (match in URL_REGEX.findAll(text)) {
        val cleaned = match.value.trimEnd { it in TRAILING_PUNCTUATION }
        if (cleaned.isEmpty()) continue
        val candidate = if (SCHEME_REGEX.containsMatchIn(cleaned)) cleaned else "https://$cleaned"
        parseCandidate(candidate)?.let { return it }
    }
    return null
}

private fun parseCandidate(rawUrl: String): ParsedLink? {
    if ('\\' in rawUrl) return null
    val uri = try {
        URI(rawUrl)
    } catch (e: URISyntaxException) {
        return null
    }

    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme != "http" && scheme != "https") return null
    if (uri.rawUserInfo != null || uri.rawAuthority?.contains('@') == true) return null
    if (uri.port != -1 && uri.port != 80 && uri.port != 443) return null

    val host = uri.host?.lowercase() ?: return null
    val path = uri.rawPath.orEmpty()
    val segments = path.split('/').filter { it.isNotEmpty() }

    return when {
        host == "youtu.be" -> parseYouTubeShort(segments)
        host in YOUTUBE_HOSTS -> parseYouTube(segments, uri.rawQuery)
        host == "shortdrama.tiktok.com" -> parsePineDramaShortHost(host, path, uri.rawQuery, segments)
        host in TIKTOK_SHORT_HOSTS -> parseTikTokShortHost(host, path, uri.rawQuery, segments)
        host in TIKTOK_MAIN_HOSTS -> parseTikTokOrPineDrama(host, path, uri.rawQuery, segments)
        host == "apiv2.free-reels.com" -> parseFreeReels(host, segments, listOf("frv2-api", "l"))
        host == "m.mydramawave.com" -> parseFreeReels(host, segments, listOf("free-app", "share", "episode"))
        host in INSTAGRAM_HOSTS -> parseInstagram(host, segments)
        else -> null
    }
}

private fun parseYouTubeShort(segments: List<String>): ParsedLink? {
    if (segments.size != 1) return null
    val id = segments[0]
    if (!ID_REGEX.matches(id)) return null
    return ParsedLink(url = "https://www.youtube.com/watch?v=$id", platform = Platform.YOUTUBE)
}

private fun parseYouTube(segments: List<String>, rawQuery: String?): ParsedLink? {
    if (segments == listOf("playlist")) return parseYouTubePlaylist(rawQuery)
    val id = when {
        segments.size == 1 && segments[0] == "watch" -> findQueryParam(rawQuery, "v")
        segments.size == 2 && (segments[0] == "shorts" || segments[0] == "live") -> segments[1]
        else -> null
    } ?: return null

    if (!ID_REGEX.matches(id)) return null
    return ParsedLink(url = "https://www.youtube.com/watch?v=$id", platform = Platform.YOUTUBE)
}

private fun parseYouTubePlaylist(rawQuery: String?): ParsedLink? {
    val id = findQueryParam(rawQuery, "list") ?: return null
    if (!ID_REGEX.matches(id) || id in PERSONAL_LISTS) return null
    return ParsedLink(url = "https://www.youtube.com/playlist?list=$id", platform = Platform.YOUTUBE)
}

private fun parsePineDramaShortHost(
    host: String,
    path: String,
    rawQuery: String?,
    segments: List<String>,
): ParsedLink? {
    if (segments.isEmpty()) return null
    val first = segments[0]
    if (first.startsWith("@") && segments.size == 1) return null
    if ((first == "t" || first in PINEDRAMA_PREFIXES) && segments.size < 2) return null
    return ParsedLink(url = buildHttpsUrl(host, path, rawQuery), platform = Platform.PINEDRAMA)
}

private fun parseTikTokShortHost(
    host: String,
    path: String,
    rawQuery: String?,
    segments: List<String>,
): ParsedLink? {
    if (segments.size != 1 || !ID_REGEX.matches(segments[0])) return null
    return ParsedLink(url = buildHttpsUrl(host, path, rawQuery), platform = Platform.TIKTOK)
}

private fun parseTikTokOrPineDrama(
    host: String,
    path: String,
    rawQuery: String?,
    segments: List<String>,
): ParsedLink? {
    if (segments.isEmpty()) return null

    if (segments[0] in PINEDRAMA_PREFIXES) {
        if (segments.size < 2) return null
        return ParsedLink(url = buildHttpsUrl(host, path, rawQuery), platform = Platform.PINEDRAMA)
    }

    if (segments.size == 2 && segments[0] == "t" && ID_REGEX.matches(segments[1])) {
        return ParsedLink(url = "$TIKTOK_ORIGIN/t/${segments[1]}/", platform = Platform.TIKTOK)
    }

    if (
        segments.size == 3 &&
        segments[0].startsWith("@") &&
        segments[0].length > 1 &&
        (segments[1] == "video" || segments[1] == "photo") &&
        ID_REGEX.matches(segments[2])
    ) {
        val normalized = "$TIKTOK_ORIGIN/${segments[0]}/${segments[1]}/${segments[2]}"
        return ParsedLink(url = normalized, platform = Platform.TIKTOK)
    }

    if (
        host == "m.tiktok.com" &&
        segments.size == 2 &&
        segments[0] == "v" &&
        segments[1].endsWith(".html", ignoreCase = true)
    ) {
        val id = segments[1].dropLast(5)
        if (ID_REGEX.matches(id)) {
            return ParsedLink(url = "$TIKTOK_ORIGIN/@/video/$id", platform = Platform.TIKTOK)
        }
    }

    return null
}

/** The query is dropped because it names the user who shared the link. */
private fun parseFreeReels(host: String, segments: List<String>, prefix: List<String>): ParsedLink? {
    if (segments.dropLast(1) != prefix || !ID_REGEX.matches(segments.last())) return null
    return ParsedLink(url = "https://$host/${segments.joinToString("/")}", platform = Platform.FREEREELS)
}

private fun parseInstagram(host: String, segments: List<String>): ParsedLink? {
    val normalizedPath = when {
        segments.size == 2 && segments[0] in INSTAGRAM_MEDIA_TYPES -> {
            val type = normalizeInstagramType(segments[0])
            val id = segments[1]
            if (type == "share" && id in INSTAGRAM_MEDIA_TYPES) return null
            if (!ID_REGEX.matches(id)) return null
            "/$type/$id/"
        }

        segments.size == 3 && segments[0] == "share" && segments[1] in INSTAGRAM_MEDIA_TYPES -> {
            val type = normalizeInstagramType(segments[1])
            val id = segments[2]
            if (!ID_REGEX.matches(id)) return null
            "/share/$type/$id/"
        }

        segments.size == 3 &&
            INSTAGRAM_USERNAME_REGEX.matches(segments[0]) &&
            segments[1] in INSTAGRAM_MEDIA_TYPES -> {
            val type = normalizeInstagramType(segments[1])
            val id = segments[2]
            if (!ID_REGEX.matches(id)) return null
            "/${segments[0]}/$type/$id/"
        }

        else -> return null
    }

    return ParsedLink(url = "https://$host$normalizedPath", platform = Platform.INSTAGRAM)
}

private fun normalizeInstagramType(type: String): String =
    if (type == "reels") "reel" else type

private fun buildHttpsUrl(host: String, path: String, rawQuery: String?): String =
    if (rawQuery.isNullOrEmpty()) "https://$host$path" else "https://$host$path?$rawQuery"

private fun findQueryParam(rawQuery: String?, name: String): String? {
    if (rawQuery.isNullOrEmpty()) return null
    for (pair in rawQuery.split('&')) {
        val eq = pair.indexOf('=')
        if (eq <= 0) continue
        if (pair.substring(0, eq) == name) {
            return pair.substring(eq + 1).takeIf { it.isNotEmpty() }
        }
    }
    return null
}
