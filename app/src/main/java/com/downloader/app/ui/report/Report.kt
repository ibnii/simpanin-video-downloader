package com.downloader.app.ui.report

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.MediaKind
import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import com.downloader.app.ui.common.label

/** A failure the user may want to report. */
data class ReportSubject(
    val platform: Platform,
    val error: DownloadError,
    val link: String,
    /** What was being done, such as "Membaca link". */
    val step: String,
    /** Everything else that would tell what the user was downloading. */
    val names: List<String> = emptyList(),
)

internal fun reportSubject(link: ParsedLink, error: DownloadError) =
    ReportSubject(link.platform, error, link.url, step = "Membaca link")

internal fun reportSubject(record: DownloadRecord): ReportSubject {
    val spec = record.spec
    // Of the other selectors, all that could help is an id that belongs to the link.
    val quality = Regex("video:\\d+").find(spec.selector)?.value?.let { " ${it.removePrefix("video:")}p" }.orEmpty()
    return ReportSubject(
        spec.platform, record.error ?: DownloadError.UNKNOWN, spec.sourceUrl,
        step = "Mengunduh ${if (spec.kind == MediaKind.AUDIO) "audio" else spec.kind.label().lowercase()}$quality",
        names = listOfNotNull(spec.title, spec.fileName, spec.folder) + spec.selector.split(':').filter { it.length >= ID_LENGTH },
    )
}

/** [appVersion], [engineVersion] and [phone] tell where it happened. */
internal fun buildReport(
    subject: ReportSubject,
    detail: String?,
    appVersion: String,
    engineVersion: String?,
    phone: String,
    withLink: Boolean,
): String = buildString {
    appendLine("Laporan Simpanin")
    appendLine("Versi: $appVersion")
    appendLine("Mesin unduh: ${engineVersion ?: "tidak diketahui"}")
    appendLine("HP: $phone")
    appendLine("Platform: ${subject.platform.label}")
    appendLine("Langkah: ${subject.step}")
    appendLine("Kesalahan: ${subject.error.name}")
    if (withLink) appendLine("Link: ${subject.link}")
    val text = detail?.trim().orEmpty()
    if (text.isNotEmpty()) {
        appendLine()
        append(if (withLink) text else withoutContent(text, subject))
    }
}.trim()

/** Takes out addresses and everything else in [text] that says what was being downloaded. */
internal fun withoutContent(text: String, subject: ReportSubject): String {
    val ids = subject.link.split('/', '?', '&', '=', '%', ':').filter { it.length >= ID_LENGTH && it.any(Char::isDigit) }
    return (subject.names + ids).distinct().filter { it.length >= MIN_NAME_LENGTH }.sortedByDescending(String::length)
        // The addresses go first, because a name inside one would leave the rest of it behind.
        .fold(text.replace(ADDRESS, "<link>").replace(YT_DLP_ID, "$1 <id>:")) { rest, name -> rest.replace(name, "<id>", ignoreCase = true) }
}

private val ADDRESS = Regex("""(?:https?|content|file)://[^\s"'<>]+""")

/** As in "[youtube] dQw4w9WgXcQ: Video unavailable". */
private val YT_DLP_ID = Regex("""(\[[\w:+]+]) [\w-]{5,}:""")
private const val ID_LENGTH = 8
private const val MIN_NAME_LENGTH = 4
