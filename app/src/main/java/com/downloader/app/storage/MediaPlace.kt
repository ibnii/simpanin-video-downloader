package com.downloader.app.storage

import java.io.InputStream

/** One of the places a saved file can be in. All of them address files by content:// URI. */
internal interface MediaPlace {
    fun openInputStream(uriString: String): InputStream

    /** Ignores a file that is already gone. */
    fun delete(uriString: String)
    fun deleteStrictly(uriString: String)
    fun exists(uriString: String): Boolean
}
