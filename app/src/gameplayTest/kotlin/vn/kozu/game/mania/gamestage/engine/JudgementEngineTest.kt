package vn.kozu.game.mania.gamestage.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.kozu.game.mania.gamestage.chart.ChartNote
import vn.kozu.game.mania.gamestage.chart.ManiaChartParser
import vn.kozu.game.mania.gamestage.scoring.HitWindows
import vn.kozu.game.mania.gamestage.scoring.Judgement
import vn.kozu.game.mania.gamestage.scoring.ScoreTracker

class JudgementEngineTest {
    private class Game(objects: String) {
        val chart = ManiaChartParser.parse(
            """
            [General]
            Mode:3
            [Difficulty]
            CircleSize:4
            OverallDifficulty:5
            [HitObjects]
            $objects
            """.trimIndent(),
        )
        val tracker = ScoreTracker(chart.totalNotes + chart.holdCount)
        val events = mutableListOf<Pair<Int, Judgement>>()
        var breaks = 0
        val engine = JudgementEngine(chart, tracker, object : JudgementEngine.Listener {
            override fun onJudgement(note: ChartNote, judgement: Judgement, errorMs: Double) {
                events += note.id to judgement
            }

            override fun onHit(note: ChartNote) {}

            override fun onComboBreak(note: ChartNote) {
                breaks++
            }
        })
    }

    @Test
    fun hitWindowsUseOdAndSymmetricFractionalBoundaries() {
        assertEquals(22.5, HitWindows(0.0).perfect, 0.0)
        val windows = HitWindows(5.0)
        assertEquals(19.5, windows.perfect, 0.0)
        assertEquals(13.5, HitWindows(10.0).perfect, 0.0)
        assertEquals(Judgement.PERFECT, windows.classify(-19.5))
        assertEquals(Judgement.GREAT, windows.classify(19.6))
        assertEquals(Judgement.MEH, windows.classify(-136.5))
        assertEquals(Judgement.MEH, windows.classify(136.5))
        assertEquals(Judgement.MISS, windows.classify(-137.0))
        assertEquals(null, windows.classify(173.6))
    }

    @Test
    fun perfectHoldJudgesHeadAndTailSeparately() {
        val game = Game("64,192,1000,128,0,1500:0:0:0:0:")
        game.engine.press(0, 1000.0)
        assertEquals(1, game.tracker.combo)
        assertFalse(game.engine.isFinished)
        game.engine.release(0, 1500.0)
        assertEquals(listOf(0 to Judgement.PERFECT, 0 to Judgement.PERFECT), game.events)
        assertEquals(1_000_000L, game.tracker.score)
        assertEquals(2, game.tracker.maxCombo)
        assertTrue(game.engine.isFinished)
    }

    @Test
    fun releaseWindowsAreLenientAndEarlyBreakCapsTail() {
        val game = Game("64,192,1000,128,0,1500:0:0:0:0:")
        game.engine.press(0, 1000.0)
        game.engine.release(0, 1200.0)
        assertEquals(1, game.breaks)
        assertEquals(0, game.tracker.combo)
        game.engine.press(0, 1300.0)
        game.engine.release(0, 1500.0)
        assertEquals(listOf(0 to Judgement.PERFECT, 0 to Judgement.MEH), game.events)
        assertEquals(1, game.breaks)
        assertEquals(1, game.tracker.combo)
        assertTrue(game.engine.broken[0])

        val lenient = Game("64,192,1000,128,0,1500:0:0:0:0:")
        lenient.engine.press(0, 1000.0)
        lenient.engine.release(0, 1529.0)
        assertEquals(Judgement.PERFECT, lenient.events.last().second)
    }

    @Test
    fun missedHeadCanBeRecoveredButTailIsCapped() {
        val game = Game("64,192,1000,128,0,1500:0:0:0:0:")
        game.engine.press(0, 1200.0)
        game.engine.release(0, 1500.0)
        assertEquals(listOf(0 to Judgement.MISS, 0 to Judgement.MEH), game.events)
        assertTrue(game.engine.isFinished)
    }

    @Test
    fun noteLockMissesEarlierNoteWhenNextStarts() {
        val game = Game("64,192,1000,1,0\n64,192,1050,1,0")
        game.engine.press(0, 1050.0)
        assertEquals(listOf(0 to Judgement.MISS, 1 to Judgement.PERFECT), game.events)
        assertTrue(game.engine.isFinished)
    }

    @Test
    fun noteBeforeNextStartIsStillHittable() {
        val game = Game("64,192,1000,1,0\n64,192,1050,1,0")
        game.engine.press(0, 1049.0)
        game.engine.release(0, 1049.0)
        game.engine.press(0, 1050.0)
        assertEquals(listOf(0 to Judgement.GREAT, 1 to Judgement.PERFECT), game.events)
    }

    @Test
    fun overlappingNoteDoesNotDiscardUnfinishedHold() {
        val game = Game("64,192,1000,128,0,2000:0:0:0:0:\n64,192,1500,1,0")
        game.engine.press(0, 1000.0)
        game.engine.release(0, 1500.0)
        game.engine.press(0, 1500.0)
        game.engine.release(0, 1501.0)
        game.engine.press(0, 1600.0)
        game.engine.release(0, 2000.0)
        assertEquals(listOf(0 to Judgement.PERFECT, 1 to Judgement.PERFECT, 0 to Judgement.MEH), game.events)
        assertEquals(1, game.breaks)
        assertTrue(game.engine.isFinished)
    }

    @Test
    fun overlappingHoldStopsForcedMissTraversal() {
        val game = Game("64,192,1000,128,0,2000:0:0:0:0:\n64,192,1400,1,0\n64,192,1450,1,0")
        game.engine.press(0, 1000.0)
        game.engine.release(0, 1300.0)
        game.engine.press(0, 1450.0)
        assertEquals(listOf(0 to Judgement.PERFECT, 2 to Judgement.PERFECT), game.events)
        game.engine.advance(1537.0)
        assertEquals(1 to Judgement.MISS, game.events.last())
    }

    @Test
    fun finishMissesUnplayedHoldHeadAndTailOnce() {
        val game = Game("64,192,1000,128,0,1500:0:0:0:0:")
        game.engine.finish()
        game.engine.finish()
        assertEquals(listOf(0 to Judgement.MISS, 0 to Judgement.MISS), game.events)
        assertEquals(1, game.breaks)
        assertTrue(game.engine.isFinished)
    }
}
