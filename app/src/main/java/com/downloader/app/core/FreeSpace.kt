package com.downloader.app.core

/** Below this nothing is started. Android itself gets into trouble around here. */
const val MIN_FREE_BYTES = 50_000_000L

/**
 * What a download of [sizeBytes] takes at its peak: picture and sound are joined into a second file, and the finished
 * file is copied to its final place before the first copy goes.
 */
fun spaceNeeded(sizeBytes: Long): Long = sizeBytes * 2 + MIN_FREE_BYTES

/** Also true when the size is not known. */
fun hasRoomFor(sizeBytes: Long?, freeBytes: Long): Boolean = sizeBytes == null || freeBytes >= spaceNeeded(sizeBytes)
