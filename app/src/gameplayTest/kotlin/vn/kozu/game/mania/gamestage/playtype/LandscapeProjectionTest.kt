package vn.kozu.game.mania.gamestage.playtype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.kozu.game.mania.gamestage.ui.PlayfieldLayout
import vn.kozu.game.mania.gamestage.ui.judgementKeyBounds

class LandscapeProjectionTest {
    @Test
    fun projectionKeepsJudgementWidthAndInvertsDepth() {
        val layout = PlayfieldLayout(1920f, 1080f, 4)
        val projection = LandscapeProjection(layout, 1920f)
        assertEquals(1920f * 0.84f, projection.baseWidth, 0.001f)
        assertEquals(projection.baseLeft, projection.boundaryAt(0, 1f), 0.001f)
        assertEquals(projection.baseLeft + projection.baseWidth, projection.boundaryAt(4, 1f), 0.001f)
        for (progress in listOf(0f, 0.1f, 0.5f, 1f, 1.2f)) {
            assertEquals(progress, projection.progressAtY(projection.yAt(progress)), 0.0001f)
        }
    }

    @Test
    fun preservesAcceleratedTiming() {
        val projection = LandscapeProjection(PlayfieldLayout(1920f, 1080f, 4), 1920f)
        assertEquals(0f, projection.acceleratedProgressAt(2000.0, 1000.0, 1000.0), 0.0001f)
        assertEquals(0.25f, projection.acceleratedProgressAt(1500.0, 1000.0, 1000.0), 0.0001f)
        assertEquals(1f, projection.acceleratedProgressAt(1000.0, 1000.0, 1000.0), 0.0001f)
    }

    @Test
    fun judgementKeysFollowEachLaneAcrossTheJudgementLine() {
        for (keys in listOf(4, 7)) {
            val layout = PlayfieldLayout(1920f, 1080f, keys)
            val projection = LandscapeProjection(layout, 1920f)
            val range = projection.keyYRange(1080f)
            assertEquals(layout.judgeY, (range.start + range.endInclusive) / 2f, 0.001f)
            assertEquals(layout.noteHeight, range.endInclusive - range.start, 0.001f)
            val top = projection.progressAtY(range.start)
            val bottom = projection.progressAtY(range.endInclusive)
            assertTrue(top < 1f && bottom > 1f)
            for (column in 0 until keys) {
                val topWidth = projection.boundaryAt(column + 1, top) - projection.boundaryAt(column, top)
                val bottomWidth = projection.boundaryAt(column + 1, bottom) - projection.boundaryAt(column, bottom)
                assertTrue(topWidth < bottomWidth)
                assertEquals(
                    projection.columnCenterAt(column, 1f),
                    (projection.boundaryAt(column, 1f) + projection.boundaryAt(column + 1, 1f)) / 2f,
                    0.001f,
                )
            }
        }
    }

    @Test
    fun portraitJudgementKeysAreCenteredOnTheLine() {
        val layout = PlayfieldLayout(1080f, 1920f, 4)
        val bounds = judgementKeyBounds(layout.columnX(1), layout.columnWidth, layout.judgeY, 1920f)
        assertEquals(layout.columnX(1) + layout.columnWidth / 2f, bounds.center.x, 0.001f)
        assertEquals(layout.judgeY, bounds.center.y, 0.001f)
        assertEquals(bounds.width, bounds.height, 0.001f)
    }

    @Test
    fun skinImageHeightPreservesAspectRatio() {
        assertEquals(80f, skinHeight(80f, 150, 150), 0.001f)
        assertEquals(160f, skinHeight(80f, 100, 200), 0.001f)
        assertEquals(40f, skinHeight(80f, 200, 100), 0.001f)
    }

    @Test
    fun holdBodyExtendsAtTailAndShortensAtHeadBeforeClipping() {
        val range = perspectiveHoldBodyRange(300f, 100f, 0f, 600f, 10f, 10f)
        assertEquals(90f, range.start, 0f)
        assertEquals(290f, range.endInclusive, 0f)
        val clipped = perspectiveHoldBodyRange(610f, 105f, 100f, 600f, 10f, 10f)
        assertEquals(100f, clipped.start, 0f)
        assertEquals(600f, clipped.endInclusive, 0f)
        assertTrue(perspectiveHoldBodyRange(80f, 70f, 100f, 600f, 10f, 10f).isEmpty())
    }
}
