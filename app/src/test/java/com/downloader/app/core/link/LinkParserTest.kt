package com.downloader.app.core.link

import com.downloader.app.core.ParsedLink
import com.downloader.app.core.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkParserTest {

    @Test
    fun parsesYouTubeFormatsAndNormalizesToWatchUrl() {
        val expected = ParsedLink("https://www.youtube.com/watch?v=dQw4w9WgXcQ", Platform.YOUTUBE)
        assertEquals(expected, parseLink("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL123&index=4"))
        assertEquals(expected, parseLink("https://www.youtube.com/watch?list=PL123&v=dQw4w9WgXcQ"))
        assertEquals(expected, parseLink("http://m.youtube.com/watch?v=dQw4w9WgXcQ&feature=share#t=10s"))
        assertEquals(expected, parseLink("https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=xyz"))
        assertEquals(expected, parseLink("https://youtube.com/shorts/dQw4w9WgXcQ?feature=share"))
        assertEquals(expected, parseLink("https://www.youtube.com/live/dQw4w9WgXcQ"))
        assertEquals(expected, parseLink("https://youtu.be/dQw4w9WgXcQ?si=abc"))
        assertEquals(
            ParsedLink("https://www.youtube.com/watch?v=abc", Platform.YOUTUBE),
            parseLink("youtu.be/abc"),
        )
    }

    @Test
    fun parsesYouTubePlaylistsAndKeepsOnlyTheListId() {
        val expected = ParsedLink("https://www.youtube.com/playlist?list=PL12_3-a", Platform.YOUTUBE)
        assertEquals(expected, parseLink("https://www.youtube.com/playlist?list=PL12_3-a"))
        assertEquals(expected, parseLink("https://youtube.com/playlist?list=PL12_3-a&si=xyz"))
        assertEquals(expected, parseLink("http://m.youtube.com/playlist?si=xyz&list=PL12_3-a"))
        assertEquals(expected, parseLink("https://music.youtube.com/playlist?list=PL12_3-a&feature=share"))
        assertEquals(expected, parseLink("Dengar ini: youtube.com/playlist?list=PL12_3-a."))
    }

    @Test
    fun rejectsYouTubePlaylistsWithoutIdOrOnlyForTheSignedInUser() {
        assertNull(parseLink("https://www.youtube.com/playlist"))
        assertNull(parseLink("https://www.youtube.com/playlist?list="))
        assertNull(parseLink("https://www.youtube.com/playlist?list=PL%20123"))
        assertNull(parseLink("https://www.youtube.com/playlist?list=WL"))
        assertNull(parseLink("https://www.youtube.com/playlist?list=LL&si=xyz"))
        assertNull(parseLink("https://music.youtube.com/playlist?list=LM"))
    }

    @Test
    fun rejectsYouTubePagesWithoutVideoId() {
        assertNull(parseLink("https://www.youtube.com/"))
        assertNull(parseLink("https://www.youtube.com/@channel"))
        assertNull(parseLink("https://www.youtube.com/watch?v=&list=PL123"))
        assertNull(parseLink("https://www.youtube.com/shorts/"))
        assertNull(parseLink("https://www.youtube.com/live/"))
        assertNull(parseLink("https://youtu.be/"))
    }

    @Test
    fun parsesPineDramaLinks() {
        assertEquals(
            ParsedLink("https://shortdrama.tiktok.com/t/ZSt8CjwSc/", Platform.PINEDRAMA),
            parseLink("https://shortdrama.tiktok.com/t/ZSt8CjwSc/"),
        )
        assertEquals(
            ParsedLink("https://shortdrama.tiktok.com/t/ZSt8CjwSc/", Platform.PINEDRAMA),
            parseLink("http://shortdrama.tiktok.com/t/ZSt8CjwSc/"),
        )
        assertEquals(
            ParsedLink("https://shortdrama.tiktok.com/t/ZSt8CjwSc/", Platform.PINEDRAMA),
            parseLink("shortdrama.tiktok.com/t/ZSt8CjwSc/"),
        )
        assertEquals(
            ParsedLink("https://www.tiktok.com/drama/123456", Platform.PINEDRAMA),
            parseLink("https://www.tiktok.com/drama/123456"),
        )
        assertEquals(
            ParsedLink("https://tiktok.com/shortdrama/cerita-seru", Platform.PINEDRAMA),
            parseLink("https://tiktok.com/shortdrama/cerita-seru"),
        )
    }

    @Test
    fun rejectsPineDramaPagesWithoutId() {
        assertNull(parseLink("https://shortdrama.tiktok.com/"))
        assertNull(parseLink("https://shortdrama.tiktok.com/t/"))
        assertNull(parseLink("https://shortdrama.tiktok.com/@creator"))
        assertNull(parseLink("https://www.tiktok.com/drama/"))
        assertNull(parseLink("https://www.tiktok.com/shortdrama/"))
    }

    @Test
    fun parsesFreeReelsLinks() {
        assertEquals(
            ParsedLink("https://apiv2.free-reels.com/frv2-api/l/2xSgBLiTF2o", Platform.FREEREELS),
            parseLink("https://apiv2.free-reels.com/frv2-api/l/2xSgBLiTF2o"),
        )
        assertEquals(
            ParsedLink("https://m.mydramawave.com/free-app/share/episode/fJ5eFWdxcR", Platform.FREEREELS),
            parseLink("Tonton https://m.mydramawave.com/free-app/share/episode/fJ5eFWdxcR?language=id&share_user_id=1"),
        )
    }

    @Test
    fun rejectsOtherFreeReelsAddresses() {
        assertNull(parseLink("https://apiv2.free-reels.com/frv2-api/drama/info_v2"))
        assertNull(parseLink("https://apiv2.free-reels.com/frv2-api/l/"))
        assertNull(parseLink("https://m.mydramawave.com/share/episode/fJ5eFWdxcR"))
        assertNull(parseLink("https://apiv2.free-reels.com.evil.com/frv2-api/l/abc"))
    }

    @Test
    fun parsesTikTokLinksAndStripsQueryOnVideoAndPhoto() {
        assertEquals(
            ParsedLink("https://vt.tiktok.com/ZS123abc/", Platform.TIKTOK),
            parseLink("https://vt.tiktok.com/ZS123abc/"),
        )
        assertEquals(
            ParsedLink("https://vm.tiktok.com/ZM123abc/", Platform.TIKTOK),
            parseLink("http://vm.tiktok.com/ZM123abc/"),
        )
        assertEquals(
            ParsedLink("https://www.tiktok.com/t/ZTR123/", Platform.TIKTOK),
            parseLink("https://www.tiktok.com/t/ZTR123/?_t=1"),
        )
        assertEquals(
            ParsedLink("https://www.tiktok.com/@user.name/video/71234567890", Platform.TIKTOK),
            parseLink("https://www.tiktok.com/@user.name/video/71234567890?is_from_webapp=1&sender_device=pc"),
        )
        assertEquals(
            ParsedLink("https://www.tiktok.com/@user/photo/71234567890", Platform.TIKTOK),
            parseLink("https://tiktok.com/@user/photo/71234567890?lang=id"),
        )
        assertEquals(
            ParsedLink("https://www.tiktok.com/@/video/71234567890", Platform.TIKTOK),
            parseLink("https://m.tiktok.com/v/71234567890.html?u_code=abc"),
        )
    }

    @Test
    fun rejectsTikTokPagesWithoutId() {
        assertNull(parseLink("https://www.tiktok.com/"))
        assertNull(parseLink("https://www.tiktok.com/@user"))
        assertNull(parseLink("https://www.tiktok.com/@user/video/"))
        assertNull(parseLink("https://www.tiktok.com/t/"))
        assertNull(parseLink("https://vt.tiktok.com/"))
        assertNull(parseLink("https://vm.tiktok.com/"))
    }

    @Test
    fun parsesInstagramLinksNormalizesReelsAndStripsQuery() {
        assertEquals(
            ParsedLink("https://www.instagram.com/p/-Cmh1cukG2/", Platform.INSTAGRAM),
            parseLink("https://www.instagram.com/p/-Cmh1cukG2/"),
        )
        assertEquals(
            ParsedLink("https://www.instagram.com/p/-Cmh1cukG2/", Platform.INSTAGRAM),
            parseLink("https://www.instagram.com/p/-Cmh1cukG2/?igsh=abc123"),
        )
        assertEquals(
            ParsedLink("https://instagram.com/reel/AbC_123/", Platform.INSTAGRAM),
            parseLink("http://instagram.com/reels/AbC_123/?utm_source=ig"),
        )
        assertEquals(
            ParsedLink("https://www.instagram.com/some.user/reel/AbC_123/", Platform.INSTAGRAM),
            parseLink("https://www.instagram.com/some.user/reels/AbC_123/?igsh=xyz"),
        )
        assertEquals(
            ParsedLink("https://www.instagram.com/tv/TvId99/", Platform.INSTAGRAM),
            parseLink("https://www.instagram.com/tv/TvId99/?foo=bar"),
        )
        assertEquals(
            ParsedLink("https://www.instagram.com/share/BAabc123/", Platform.INSTAGRAM),
            parseLink("https://www.instagram.com/share/BAabc123/?r=1"),
        )
        assertEquals(
            ParsedLink("https://www.instagram.com/share/reel/BAabc123/", Platform.INSTAGRAM),
            parseLink("https://www.instagram.com/share/reels/BAabc123/?r=1"),
        )
    }

    @Test
    fun rejectsInstagramPagesWithoutId() {
        assertNull(parseLink("https://www.instagram.com/"))
        assertNull(parseLink("https://www.instagram.com/some.user/"))
        assertNull(parseLink("https://www.instagram.com/p/"))
        assertNull(parseLink("https://www.instagram.com/reel/"))
        assertNull(parseLink("https://www.instagram.com/share/"))
        assertNull(parseLink("https://www.instagram.com/share/reel/"))
        assertNull(parseLink("https://www.instagram.com/stories/some.user/12345/"))
    }

    @Test
    fun extractsFirstSupportedUrlFromShareText() {
        val shareText = """
            Lihat ini dulu https://example.com/artikel
            Tapi yang ini seru banget! 🔥
            (https://vt.tiktok.com/ZS123abc/)...
            Atau ini https://youtu.be/abc123
        """.trimIndent()
        assertEquals(
            ParsedLink("https://vt.tiktok.com/ZS123abc/", Platform.TIKTOK),
            parseLink(shareText),
        )
        assertEquals(
            ParsedLink("https://www.youtube.com/watch?v=abc", Platform.YOUTUBE),
            parseLink("Tonton sekarang: youtu.be/abc!🔥"),
        )
        assertEquals(
            ParsedLink("https://www.instagram.com/p/-Cmh1cukG2/", Platform.INSTAGRAM),
            parseLink("Cek postingan \"https://www.instagram.com/p/-Cmh1cukG2/\"."),
        )
    }

    @Test
    fun rejectsSpoofedHostsUserInfoAndInvalidSchemes() {
        assertNull(parseLink("https://evil-youtube.com/watch?v=x"))
        assertNull(parseLink("evil-youtube.com/watch?v=x"))
        assertNull(parseLink("https://youtube.com.evil.com/watch?v=x"))
        assertNull(parseLink("youtube.com.evil.com/watch?v=x"))
        assertNull(parseLink("https://youtube.com@evil.com/watch?v=x"))
        assertNull(parseLink("https://evil.com/redirect?url=https://youtu.be/abc"))
        assertNull(parseLink("https://evil.com/redirect?url=youtu.be/abc"))
        assertNull(parseLink("https://sub.youtube.com/watch?v=abc"))
        assertNull(parseLink("https://www.youtu.be/abc"))
        assertNull(parseLink("https://evil-tiktok.com/t/abc"))
        assertNull(parseLink("https://tiktok.com.evil.com/@u/video/123"))
        assertNull(parseLink("https://instagram.com@evil.com/p/abc/"))
        assertNull(parseLink("https://evil.instagram.com/p/abc/"))
        assertNull(parseLink("ftp://youtu.be/abc"))
        assertNull(parseLink("javascript:youtube.com/watch?v=abc"))
        assertNull(parseLink("   "))
        assertNull(parseLink("halo dunia tanpa link"))
    }
}
