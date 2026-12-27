package com.downloader.app.ui.settings

import com.downloader.app.core.Platform
import com.downloader.app.core.link.parseLink
import org.junit.Assert.assertEquals
import org.junit.Test

class PlatformInfoTest {

    @Test
    fun everyListedAddressIsReadAsThatPlatform() {
        val paths = mapOf(
            "youtube.com" to "watch?v=abc",
            "youtu.be" to "abc",
            "tiktok.com" to "@user/video/123",
            "vt.tiktok.com" to "ZS123/",
            "vm.tiktok.com" to "ZM123/",
            "shortdrama.tiktok.com" to "t/ZSt8/",
            "apiv2.free-reels.com" to "frv2-api/l/abc",
            "m.mydramawave.com" to "free-app/share/episode/abc",
            "instagram.com" to "reel/abc/",
        )
        val listed = Platform.entries.flatMap { platform -> platform.info.hosts.map { it to platform } }
        assertEquals(paths.keys, listed.map { it.first }.toSet())
        listed.forEach { (host, platform) ->
            assertEquals(host, platform, parseLink("https://$host/${paths[host]}")?.platform)
        }
    }
}
