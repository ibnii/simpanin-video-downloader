package com.downloader.app.core

/** What a queued download waits for. */
enum class WaitReason {
    TURN,
    WIFI,
    INTERNET;

    /** Statuses are copied from this phone, so a network never holds them up. */
    fun of(platform: Platform): WaitReason = if (platform == Platform.WHATSAPP) TURN else this
}
