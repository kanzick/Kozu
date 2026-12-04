package vn.kozu.game.mania.gamestage.scoring

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.kozu.game.mania.gamestage.chart.ManiaChartParser

class ManiaHealthTest {
    @Test
    fun depletedHealthCanRecoverAfterFurtherJudgements() {
        val health = ManiaHealth(5.0, 2.0)
        repeat(30) { health.apply(Judgement.MISS, false) }
        assertEquals(0.0, health.value, 0.0)
        assertEquals(0.006, health.apply(Judgement.PERFECT, false), 0.000001)
    }

    @Test
    fun holdMissCostsHalfOfNoteMissAndRecoveryIsScaled() {
        val health = ManiaHealth(5.0, 2.0)
        assertEquals(0.955, health.apply(Judgement.MISS, false), 0.000001)
        assertEquals(0.9325, health.apply(Judgement.MISS, true), 0.000001)
        assertEquals(0.9385, health.apply(Judgement.PERFECT, false), 0.000001)
    }

    @Test
    fun legacyRecoverySimulationAndBreakParsing() {
        fun chart(events: String) = ManiaChartParser.parse(
            """
            [General]
            Mode:3
            [Difficulty]
            CircleSize:4
            HPDrainRate:5
            [Events]
            $events
            [HitObjects]
            64,192,1000,1,0
            """.trimIndent(),
        )
        val withBreak = chart("2,2000,9000")
        assertEquals(1, withBreak.breaks.size)
        val multiplier = ManiaHealth.recoveryMultiplier(withBreak)
        assertTrue(multiplier >= 0.02 / 0.003)
        assertTrue(multiplier < 0.02 / 0.003 * 1.01)
    }
}
