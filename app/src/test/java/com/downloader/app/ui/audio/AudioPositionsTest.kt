package com.downloader.app.ui.audio

import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** With a player that knows its queue but never loads anything. */
@RunWith(RobolectricTestRunner::class)
class AudioPositionsTest {
    private val scope = MainScope()
    private lateinit var player: ExoPlayer
    private lateinit var positions: AudioPositions
    private lateinit var sleep: SleepTimer
    private lateinit var turns: AudioTurns

    @Before
    fun setUp() {
        player = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        positions = AudioPositions(player, scope) { _, _, _ -> }
        sleep = SleepTimer(MutableStateFlow(null), scope, setVolume = {}, pause = {})
        turns = AudioTurns(player, positions, sleep)
        player.addListener(positions)
        player.addListener(turns)
        positions.load(mapOf(2L to LEFT_AT))
        player.setMediaItems((1..3).map { AudioTrack("$it", "content://$it", "audio/mpeg", "Lagu $it", "YouTube", null).toMediaItem() })
        settle()
    }

    @After
    fun tearDown() {
        scope.cancel()
        player.release()
    }

    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    @Test
    fun `long audio continues where it was left`() = assertEquals(20 * MINUTE, positionToResume(20 * MINUTE, 60 * MINUTE))

    @Test
    fun `short audio starts over`() {
        assertEquals(0, positionToResume(5 * MINUTE, LONG_AUDIO_MS - 1))
        assertEquals(5 * MINUTE, positionToResume(5 * MINUTE, LONG_AUDIO_MS))
    }

    @Test
    fun `audio that is nearly over starts over`() {
        assertEquals(0, positionToResume(57 * MINUTE, 60 * MINUTE))
        assertEquals(56 * MINUTE, positionToResume(56 * MINUTE, 60 * MINUTE))
        assertEquals(0, positionToResume(LONG_AUDIO_MS, LONG_AUDIO_MS))
    }

    @Test
    fun `a jump to audio that was left in the middle continues there`() {
        player.seekToNextMediaItem()
        assertEquals(LEFT_AT, player.currentPosition)

        player.seekToNextMediaItem()
        assertEquals(0, player.currentPosition)
    }

    @Test
    fun `a jump to a place of its own stays there`() {
        player.seekTo(1, 5_000)
        assertEquals(5_000, player.currentPosition)
    }

    @Test
    fun `the player only stops before audio that continues in the middle`() {
        assertTrue(player.pauseAtEndOfMediaItems)

        player.repeatMode = Player.REPEAT_MODE_ONE
        settle()
        assertFalse("it repeats instead", player.pauseAtEndOfMediaItems)

        player.repeatMode = Player.REPEAT_MODE_OFF
        player.seekTo(2, 0)
        settle()
        assertFalse("nothing follows", player.pauseAtEndOfMediaItems)
    }

    @Test
    fun `the sleep timer also stops audio that repeats`() {
        player.repeatMode = Player.REPEAT_MODE_ONE
        settle()

        sleep.set(Sleep.AfterTrack)
        turns.update()
        assertTrue(player.pauseAtEndOfMediaItems)

        sleep.set(null)
        turns.update()
        assertFalse(player.pauseAtEndOfMediaItems)
    }

    private companion object {
        const val MINUTE = 60_000L
        const val LEFT_AT = 20 * MINUTE
    }
}
