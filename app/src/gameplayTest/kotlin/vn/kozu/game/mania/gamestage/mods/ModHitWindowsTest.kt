package vn.kozu.game.mania.gamestage.mods

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.kozu.game.mania.gamestage.scoring.HitWindows
import vn.kozu.game.mania.gamestage.scoring.Judgement

class ModHitWindowsTest {
    @Test
    fun hitWindowsScaleWithRateInChartTime() {
        val halfTime = HitWindows(5.0, 0.75)
        val doubleTime = HitWindows(5.0, 1.5)
        assertEquals(14.5, halfTime.perfect, 0.0)
        assertEquals(29.5, doubleTime.perfect, 0.0)
        assertEquals(Judgement.PERFECT, doubleTime.classify(29.0))
        assertEquals(Judgement.GREAT, halfTime.classify(15.0))
    }
}
