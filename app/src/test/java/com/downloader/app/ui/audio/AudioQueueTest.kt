package com.downloader.app.ui.audio

import androidx.media3.common.C
import androidx.media3.common.Player
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.MediaMeta
import com.downloader.app.core.Platform
import com.downloader.app.core.StoredMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** With Robolectric, because addresses are Android's own. */
@RunWith(RobolectricTestRunner::class)
class AudioQueueTest {
    private fun record(
        id: Long,
        kind: MediaKind = MediaKind.AUDIO,
        status: DownloadStatus = DownloadStatus.DONE,
        title: String = "Lagu $id",
        thumbnail: String? = null,
    ) = DownloadRecord(
        id = id,
        spec = DownloadSpec(Platform.YOUTUBE, "link", "audio", kind, title, null, "berkas $id", thumbnail, true),
        status = status,
        progress = null,
        error = null,
        media = if (status == DownloadStatus.DONE) {
            StoredMedia("content://$id", true, 1, "audio/mpeg", MediaMeta(Platform.YOUTUBE, kind, null, "berkas $id", "mp3"))
        } else {
            null
        },
        createdAt = id,
    )

    @Test
    fun `only finished audio is in the queue, in the order of the downloads`() {
        val records = listOf(
            record(5), record(4, MediaKind.VIDEO), record(3, status = DownloadStatus.RUNNING), record(2, MediaKind.IMAGE), record(1),
        )
        assertEquals(listOf("5", "1"), audioQueue(records).map { it.id })
    }

    @Test
    fun `audio whose file is gone is left out`() = assertEquals(emptyList<AudioTrack>(), audioQueue(listOf(record(1).copy(media = null))))

    @Test
    fun `audio without a title shows its file name`() = assertEquals("berkas 1", audioQueue(listOf(record(1, title = " "))).single().title)

    @Test
    fun `a track stays the same on its way through the player`() {
        val tracks = audioQueue(listOf(record(2, thumbnail = "https://example.com/2.jpg"), record(1)))
        assertEquals(tracks, tracks.map { it.toMediaItem().toTrack() })
    }

    private fun next(from: Int, count: Int, repeats: Boolean, vararg unplayable: Int) = nextPlayable(
        from, count,
        next = { if (it < count - 1) it + 1 else if (repeats) 0 else C.INDEX_UNSET },
        isUnplayable = { it in unplayable },
    )

    @Test
    fun `unplayable items are passed over`() = assertEquals(3, next(0, 4, repeats = false, 0, 1, 2))

    @Test
    fun `a queue that repeats comes back to what can be played`() = assertEquals(0, next(1, 3, repeats = true, 1, 2))

    @Test
    fun `skipping ends when nothing is left`() {
        assertNull(next(1, 2, repeats = false, 1))
        assertNull(next(0, 3, repeats = true, 0, 1, 2))
        assertNull(next(0, 1, repeats = true, 0))
    }

    @Test
    fun `an error in the last seconds belongs to the next item`() {
        assertTrue(isFromNextItem(58_000, 60_000))
        assertFalse(isFromNextItem(30_000, 60_000))
        assertFalse(isFromNextItem(0, 60_000))
    }

    @Test
    fun `an error at the start belongs to the item itself, however short it is`() {
        assertFalse(isFromNextItem(0, 1_000))
        assertFalse(isFromNextItem(100, 1_000))
        assertFalse(isFromNextItem(0, C.TIME_UNSET))
    }

    @Test
    fun `repeat goes from off to all to one and back`() {
        val modes = generateSequence(Player.REPEAT_MODE_OFF, ::nextRepeatMode).take(4).toList()
        assertEquals(listOf(Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ALL, Player.REPEAT_MODE_ONE, Player.REPEAT_MODE_OFF), modes)
    }
}
