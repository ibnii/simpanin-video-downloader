package com.downloader.app.storage

import java.io.InputStream

/** One of the places a saved file can be in. All of them address files by content:// URI. */
internal interface MediaPlace {
    fun openInputStream(uriString: String): InputStream

    /** Ignores a file that is already gone, and throws if it is still there or out of reach. */
    fun delete(uriString: String)

    /** Also false for a file that is out of reach. */
    fun exists(uriString: String): Boolean
}
