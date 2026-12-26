package com.downloader.app.core.link

private const val DEFAULT_FILE_NAME = "media"
private val FORBIDDEN_CHARS = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

fun sanitizeFileName(name: String, maxBytes: Int = 150): String {
    val normalized = normalize(name)
    if (normalized.isEmpty() || maxBytes <= 0) return DEFAULT_FILE_NAME

    val truncated = truncateUtf8(normalized, maxBytes)
        .trim { it == '.' || it == ' ' }
    return truncated.ifEmpty { DEFAULT_FILE_NAME }
}

private fun normalize(input: String): String {
    val out = StringBuilder(input.length)
    var pendingSpace = false
    var index = 0
    while (index < input.length) {
        val cp = input.codePointAt(index)
        val charCount = Character.charCount(cp)
        val isLoneSurrogate = charCount == 1 && cp in 0xD800..0xDFFF
        val isBad = isLoneSurrogate ||
            Character.isISOControl(cp) ||
            Character.isWhitespace(cp) ||
            Character.isSpaceChar(cp) ||
            (cp <= 0x7F && cp.toChar() in FORBIDDEN_CHARS)
        if (isBad) {
            if (out.isNotEmpty()) pendingSpace = true
        } else {
            if (pendingSpace) {
                out.append(' ')
                pendingSpace = false
            }
            out.appendCodePoint(cp)
        }
        index += charCount
    }
    return out.toString().trim { it == '.' || it == ' ' }
}

private fun truncateUtf8(value: String, maxBytes: Int): String {
    val out = StringBuilder(minOf(value.length, maxBytes))
    var bytesUsed = 0
    var index = 0
    while (index < value.length) {
        val cp = value.codePointAt(index)
        val cpBytes = utf8ByteLength(cp)
        if (bytesUsed + cpBytes > maxBytes) break
        out.appendCodePoint(cp)
        bytesUsed += cpBytes
        index += Character.charCount(cp)
    }
    return out.toString()
}

private fun utf8ByteLength(codePoint: Int): Int = when {
    codePoint <= 0x7F -> 1
    codePoint <= 0x7FF -> 2
    codePoint <= 0xFFFF -> 3
    else -> 4
}
