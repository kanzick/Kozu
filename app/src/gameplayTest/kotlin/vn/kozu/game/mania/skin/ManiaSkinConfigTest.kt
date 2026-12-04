package vn.kozu.game.mania.skin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ManiaSkinConfigTest {
    @Test
    fun usesSectionForMatchingKeyCountAndColumn() {
        val config = ManiaSkinConfig.parse(
            """
            [Mania]
            Keys: 4
            NoteImage0: four-note
            [Mania]
            Keys: 7
            NoteImage0: seven-note
            KeyImage0D: pressed
            """.trimIndent(),
            7,
        )
        assertEquals("seven-note", config.image("NoteImage", 0))
        assertEquals("pressed", config.image("KeyImage", 0, "D"))
        assertNull(config.image("NoteImage", 1))
    }

    @Test
    fun doesNotUseAnUnrelatedKeyCount() {
        val config = ManiaSkinConfig.parse("[Mania]\nKeys: 4\nNoteImage0: wrong", 7)
        assertNull(config.image("NoteImage", 0))
    }

    @Test
    fun usesSpecialCenterAndRepeatsFallbackPerStage() {
        assertEquals(listOf("1", "2", "2", "1"), (0 until 4).map { ManiaSkinConfig.fallbackColumnIndex(it, 4) })
        assertEquals(listOf("1", "2", "S", "2", "1"), (0 until 5).map { ManiaSkinConfig.fallbackColumnIndex(it, 5) })
        val stage = listOf("1", "2", "1", "S", "1", "2", "1")
        assertEquals(stage + stage, (0 until 14).map { ManiaSkinConfig.fallbackColumnIndex(it, 14) })
    }

    @Test
    fun oversizedTexturesAreSampledWithinDimensionAndMemoryLimits() {
        assertEquals(1, ManiaSkin.imageSampleSize(150, 150))
        assertEquals(16, ManiaSkin.imageSampleSize(128, 40_000))
        assertEquals(2, ManiaSkin.imageSampleSize(3000, 3000))
        assertEquals(524288, ManiaSkin.imageSampleSize(Int.MAX_VALUE, 1))
    }

    @Test
    fun readsStageVisibilityAndUsesPerStageConfiguration() {
        val config = ManiaSkinConfig.parse(
            "[General]\nAnimationFramerate: 30\n[Mania]\nKeys: 7\nJudgementLine: 0\nColumnLineWidth: 0,1,2,3,4,5,6,7\nNoteImage0: first\nStageBottom: custom",
            14,
        )
        assertEquals(false, config.showJudgementLine())
        assertEquals(0f, config.columnLineWidth(0)!!, 0f)
        assertEquals(7f, config.columnLineWidth(7)!!, 0f)
        assertEquals("first", config.image("NoteImage", 7))
        assertEquals("custom", config.value("StageBottom"))
        assertEquals(30, config.animationFps)
    }
}
