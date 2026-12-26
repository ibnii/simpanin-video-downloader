package com.downloader.app.core

import java.io.File

interface MediaExtractor {
    val platforms: Set<Platform>

    /** Throws [DownloadException] when the link cannot be read. */
    suspend fun resolve(link: ParsedLink): ResolvedMedia

    /** Downloads into the empty directory [workDir] and returns the finished file. Cancellable. */
    suspend fun download(spec: DownloadSpec, workDir: File, onProgress: (Int?) -> Unit): File
}

data class ParsedLink(val url: String, val platform: Platform)
