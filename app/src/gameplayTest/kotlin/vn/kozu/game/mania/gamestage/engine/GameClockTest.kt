package vn.kozu.game.mania.gamestage.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameClockTest {
    @Test
    fun rateAppliesToPrerollPauseAndResume() {
        for (rate in listOf(0.75, 1.5)) {
            var nano = 0L
            val clock = GameClock(rate) { nano }
            clock.start(-300.0, withAudio = false)
            nano = 100_000_000L
            assertEquals(-300.0 + 100.0 * rate, clock.now(), 0.0001)
            clock.pause()
            nano += 500_000_000L
            assertEquals(-300.0 + 100.0 * rate, clock.now(), 0.0001)
            clock.resume()
            nano += 100_000_000L
            assertEquals(-300.0 + 200.0 * rate, clock.now(), 0.0001)
        }
    }

    @Test
    fun audioAnchorInterpolatesAtPlaybackRate() {
        var nano = 1_000_000_000L
        val clock = GameClock(1.5) { nano }
        clock.start(0.0)
        nano += 20_000_000L
        clock.onAudioAnchor(AudioAnchor(15.0, nano - 10_000_000L, rate = 1.5))
        assertEquals(30.0, clock.now(), 0.0001)
        nano += 100_000_000L
        assertEquals(180.0, clock.now(), 0.0001)
    }

    @Test
    fun pauseFreezesTimeAndDefersAudioUntilResume() {
        var nano = 0L
        val clock = GameClock { nano }
        clock.start(-100.0)
        nano = 50_000_000L
        clock.pause()
        nano = 500_000_000L
        assertEquals(-50.0, clock.now(), 0.0)
        assertFalse(clock.shouldStartAudio(100.0))
        clock.onAudioAnchor(AudioAnchor(0.0, nano))
        assertFalse(clock.isAudioLocked)
        clock.resume()
        assertEquals(-50.0, clock.now(), 0.0)
        assertTrue(clock.shouldStartAudio(100.0))
        nano += 50_000_000L
        assertEquals(0.0, clock.now(), 0.0)
    }

    @Test
    fun restartingClockClearsPausedState() {
        var nano = 0L
        val clock = GameClock { nano }
        clock.start(0.0, withAudio = false)
        clock.pause()
        clock.start(-100.0, withAudio = false)
        nano += 25_000_000L
        assertEquals(-75.0, clock.now(), 0.0)
    }
}
