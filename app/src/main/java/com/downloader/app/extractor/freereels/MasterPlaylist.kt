package com.downloader.app.extractor.freereels

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl

/** A playlist and the address that answered with it, which its relative addresses refer to. */
internal class FetchedPlaylist(val text: String, val address: HttpUrl)

/**
 * Describes the streams of a master playlist like `yt-dlp -J`, with everything yt-dlp needs to choose and fetch them.
 * Null if there is anything in it that only yt-dlp itself should judge.
 */
internal fun describeStreams(playlist: FetchedPlaylist): JsonObject? {
    if (!playlist.text.startsWith("#EXTM3U") || UNUSUAL_TAG.containsMatchIn(playlist.text)) return null
    val lines = playlist.text.lines().map(String::trim)
    val renditions = lines.filter { it.startsWith(RENDITION) }.map(::attributes)
        .filter { "TYPE" in it && "GROUP-ID" in it && "NAME" in it }
    if (renditions.any { it["TYPE"] == "VIDEO" }) return null

    val ids = FormatIds()
    val formats = mutableListOf<JsonObject>()
    renditions.filter { it["TYPE"] == "AUDIO" && "URI" in it }.forEach { formats += sound(it, playlist.address, ids) ?: return null }

    val variants = mutableListOf<Map<String, String>>()
    var variant: Map<String, String>? = null
    for (line in lines) {
        if (line.startsWith(VARIANT)) variant = attributes(line)
        if (line.isEmpty() || line.startsWith("#")) continue
        variants += variant?.plus("URI" to line) ?: return null
        variant = null
    }
    // With several groups of sound, yt-dlp ranks them by the pictures they belong to.
    if (variants.isEmpty() || variants.mapNotNull { it["AUDIO"] }.distinct().size > 1) return null
    val separateSound = renditions.groupBy { it["GROUP-ID"] }.filterValues { "URI" in it.first() }.keys
    variants.forEach { formats += video(it, hasSeparateSound = it["AUDIO"] in separateSound, playlist.address, ids) ?: return null }

    return buildJsonObject {
        // Without "webpage_url" yt-dlp reports an address that fails, instead of reading the link again.
        put("id", "episode")
        put("title", "episode")
        put("extractor", "generic")
        put("extractor_key", "Generic")
        put("formats", JsonArray(formats))
    }
}

private const val RENDITION = "#EXT-X-MEDIA:"
private const val VARIANT = "#EXT-X-STREAM-INF:"

/** A playlist without a choice of streams, or a protected one. */
private val UNUSUAL_TAG = Regex("""^#EXT-X-(TARGETDURATION|KEY|SESSION-KEY|FAXS-CM|DEFINE)\b""", RegexOption.MULTILINE)
private val ATTRIBUTE = Regex("""([A-Z0-9-]+)=("[^"]+"|[^",]+)(?:,|$)""")
private val RESOLUTION = Regex("""(\d+)[xX](\d+)""")
private val VIDEO_CODECS = setOf("avc1", "avc3", "hvc1", "hev1")
private val AUDIO_CODECS = setOf("mp4a", "ac-3", "ec-3")

private fun attributes(line: String): Map<String, String> =
    ATTRIBUTE.findAll(line).associate { it.groupValues[1] to it.groupValues[2].removeSurrounding("\"") }

private fun sound(rendition: Map<String, String>, address: HttpUrl, ids: FormatIds): JsonObject? {
    val url = address.absolute(rendition.getValue("URI")) ?: return null
    return buildJsonObject {
        put("format_id", ids.unique(rendition.getValue("GROUP-ID"), "-" + rendition.getValue("NAME")))
        put("url", url)
        put("ext", "mp4")
        put("protocol", "m3u8_native")
        put("vcodec", "none")
        // Keeps the original sound ahead of the other languages.
        if (rendition["DEFAULT"] == "NO" || rendition["AUTOSELECT"] == "NO") put("source_preference", -2)
    }
}

private fun video(variant: Map<String, String>, hasSeparateSound: Boolean, address: HttpUrl, ids: FormatIds): JsonObject? {
    if ("VIDEO" in variant || "PROGRESSIVE-URI" in variant) return null
    val url = address.absolute(variant.getValue("URI")) ?: return null
    val bandwidth = (variant["AVERAGE-BANDWIDTH"] ?: variant["BANDWIDTH"])?.toLongOrNull()?.takeIf { it > 0 } ?: return null
    val codecs = variant["CODECS"].orEmpty().split(',').map(String::trim).filter(String::isNotEmpty)
    val (pictures, others) = codecs.partition { it.family in VIDEO_CODECS }
    if (others.any { it.family !in AUDIO_CODECS }) return null
    val size = variant["RESOLUTION"]?.let(RESOLUTION::find)?.destructured
    return buildJsonObject {
        put("format_id", ids.unique(variant["NAME"] ?: (bandwidth / 1000).toString()))
        put("url", url)
        put("ext", "mp4")
        put("protocol", "m3u8_native")
        put("tbr", bandwidth / 1000.0)
        variant["FRAME-RATE"]?.toDoubleOrNull()?.takeIf(Double::isFinite)?.let { put("fps", it) }
        size?.let { (width, height) ->
            put("width", width.toIntOrNull())
            put("height", height.toIntOrNull())
        }
        // Without them yt-dlp takes a stream for picture and sound together, even if it names a group of sounds.
        if (codecs.isNotEmpty()) {
            put("vcodec", pictures.firstOrNull() ?: "none")
            put("acodec", if (hasSeparateSound && pictures.isNotEmpty()) "none" else others.firstOrNull() ?: "none")
        }
    }
}

private val String.family get() = substringBefore('.').lowercase()

/** Left as it is if complete, because a signature may not survive being written differently. */
private fun HttpUrl.absolute(uri: String): String? =
    uri.takeIf { it.startsWith("https://") || it.startsWith("http://") } ?: resolve(uri)?.toString()

/**
 * Names streams like yt-dlp, so a download that an older version of the app began is continued. Only a name that occurs
 * again differs: yt-dlp would number it at the end, where the language of the sound has to stay.
 */
private class FormatIds {
    private val taken = mutableSetOf<String>()

    fun unique(start: String, end: String = ""): String =
        (sequenceOf("") + generateSequence(2) { it + 1 }.map { "_$it" })
            .map { number -> "$start$number$end".replace(RESERVED, "_") }
            .first(taken::add)

    private companion object {
        /** yt-dlp uses these to choose formats. */
        val RESERVED = Regex("""[\s,/+\[\]()]""")
    }
}
