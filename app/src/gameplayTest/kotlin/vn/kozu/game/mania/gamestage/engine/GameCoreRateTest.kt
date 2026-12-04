package vn.kozu.game.mania.gamestage.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.kozu.game.mania.gamestage.chart.ChartNote
import vn.kozu.game.mania.gamestage.chart.ManiaChartParser
import vn.kozu.game.mania.gamestage.mods.GameMod
import vn.kozu.game.mania.gamestage.mods.GameMods
import vn.kozu.game.mania.gamestage.scoring.Judgement
import vn.kozu.game.mania.gamestage.settings.GameSettings

class GameCoreRateTest {
    @Test
    fun moddedResultAppliesMultiplierAndSilverRank() {
        val mods = GameMods().toggle(GameMod.HT).toggle(GameMod.NF).toggle(GameMod.HD).toggle(GameMod.FL)
        val chart = ManiaChartParser.parse(
            """
            [General]
            Mode:3
            [Difficulty]
            CircleSize:4
            [HitObjects]
            64,192,1000,1,0
            """.trimIndent(),
        )
        val core = GameCore(chart, GameSettings(), listener = object : JudgementEngine.Listener {
            override fun onJudgement(note: ChartNote, judgement: Judgement, errorMs: Double) {}
            override fun onHit(note: ChartNote) {}
        }, mods = mods)
        core.engine.press(0, 1000.0)
        val result = core.result()
        assertEquals(210_000L, result.score)
        assertEquals("SSH", result.rank)
        assertEquals(mods.storageKey, result.mods.storageKey)
    }

    @Test
    fun inputUsesPlaybackRateAndRealTimeHitWindow() {
        for (mod in listOf(GameMod.HT, GameMod.DT)) {
            val mods = GameMods().toggle(mod)
            val chart = ManiaChartParser.parse(
                """
                [General]
                Mode:3
                [Difficulty]
                CircleSize:4
                OverallDifficulty:5
                [HitObjects]
                64,192,1000,1,0
                """.trimIndent(),
            )
            var nano = 0L
            var result: Judgement? = null
            val core = GameCore(chart, GameSettings(), { nano }, object : JudgementEngine.Listener {
                override fun onJudgement(note: ChartNote, judgement: Judgement, errorMs: Double) {
                    result = judgement
                }
                override fun onHit(note: ChartNote) {}
            }, mods)
            core.begin(withAudio = false)
            nano = ((core.prerollMs + 1000.0) / mods.rate * 1_000_000.0).toLong()
            core.press(0, nano)
            assertEquals(Judgement.PERFECT, result)
            assertEquals(1000.0, core.chartTimeNow(), 0.001)
        }
    }
}
