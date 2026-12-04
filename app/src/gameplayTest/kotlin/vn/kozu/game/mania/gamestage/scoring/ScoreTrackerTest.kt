package vn.kozu.game.mania.gamestage.scoring

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.pow

class ScoreTrackerTest {
    @Test
    fun perfectPlayReachesMillion() {
        val tracker = ScoreTracker(500)
        repeat(500) { tracker.apply(Judgement.PERFECT) }
        assertEquals(1_000_000L, tracker.score)
        assertEquals(1.0, tracker.accuracy, 0.0)
        assertEquals("SS", tracker.rank)
    }

    @Test
    fun greatHasLazerAccuracyButKeepsSs() {
        val tracker = ScoreTracker(1)
        tracker.apply(Judgement.GREAT)
        val accuracy = 300.0 / 305.0
        val expected = Math.rint(150_000.0 + 850_000.0 * accuracy.pow(2.0 + 2.0 * accuracy)).toLong()
        assertEquals(accuracy, tracker.accuracy, 0.0000001)
        assertEquals(expected, tracker.score)
        assertEquals("SS", tracker.rank)
    }

    @Test
    fun breakResetsComboWithoutAddingAccuracyJudgement() {
        val tracker = ScoreTracker(2)
        tracker.apply(Judgement.PERFECT)
        tracker.breakCombo()
        tracker.apply(Judgement.PERFECT)
        assertEquals(2, tracker.judged)
        assertEquals(1, tracker.maxCombo)
        assertEquals(1.0, tracker.accuracy, 0.0)
        assertEquals(1_000_000L, tracker.score)
    }
}
