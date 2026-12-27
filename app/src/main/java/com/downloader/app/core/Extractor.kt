package com.downloader.app.core

import java.io.File

interface MediaExtractor {
    val platforms: Set<Platform>

    /** Throws [DownloadException] when the link cannot be read. */
    suspend fun resolve(link: ParsedLink): ResolvedMedia

    /**
     * Downloads into [workDir] and returns the finished file. Cancellable. The directory is empty the first time. After
     * an interruption it still holds what the earlier attempt for the same [spec] left there: that may be continued or
     * overwritten, but never be taken for the finished file.
     */
    suspend fun download(spec: DownloadSpec, workDir: File, onProgress: (Int?) -> Unit): File
}

data class ParsedLink(val url: String, val platform: Platform)
