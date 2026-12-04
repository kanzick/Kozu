package vn.kozu.game.mania.gamestage.mods

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameModsTest {
    @Test
    fun selectionIsSnapshotOfCallerSet() {
        val source = mutableSetOf(GameMod.HT)
        val mods = GameMods(source)
        source.clear()
        assertEquals(0.75, mods.rate, 0.0)
    }

    @Test
    fun speedModsReplaceEachOtherWhileVisibilityModsCanCombine() {
        val mods = GameMods().toggle(GameMod.HT).toggle(GameMod.DT)
            .toggle(GameMod.HD).toggle(GameMod.FL)
        assertFalse(GameMod.HT in mods.enabled)
        assertTrue(GameMod.DT in mods.enabled)
        assertTrue(GameMod.HD in mods.enabled && GameMod.FL in mods.enabled)
        assertEquals(1.5, mods.rate, 0.0)
    }

    @Test
    fun scoreReductionMatchesManiaForHalfTimeAndNoFail() {
        val mods = GameMods().toggle(GameMod.HT).toggle(GameMod.NF)
        assertEquals(0.75, mods.rate, 0.0)
        assertEquals(0.15, mods.scoreMultiplier, 0.00001)
    }

    @Test
    fun hardModBonusesAddBeforeEasyModMultipliers() {
        assertEquals(1.0, GameMods().scoreMultiplier, 0.00001)
        assertEquals(1.2, GameMods(setOf(GameMod.DT)).scoreMultiplier, 0.00001)
        assertEquals(1.4, GameMods(setOf(GameMod.HD, GameMod.FL)).scoreMultiplier, 0.00001)
        assertEquals(1.6, GameMods(setOf(GameMod.DT, GameMod.HD, GameMod.FL)).scoreMultiplier, 0.00001)
        assertEquals(0.21, GameMods(setOf(GameMod.HT, GameMod.NF, GameMod.HD, GameMod.FL)).scoreMultiplier, 0.00001)
    }
}
