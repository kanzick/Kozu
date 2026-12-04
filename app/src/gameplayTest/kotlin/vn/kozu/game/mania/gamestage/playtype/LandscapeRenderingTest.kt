package vn.kozu.game.mania.gamestage.playtype

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.kozu.game.mania.gamestage.chart.ChartNote
import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.chart.NoteSample
import vn.kozu.game.mania.gamestage.engine.JudgementEngine
import vn.kozu.game.mania.gamestage.mods.GameMod
import vn.kozu.game.mania.gamestage.mods.GameMods
import vn.kozu.game.mania.gamestage.scoring.Judgement
import vn.kozu.game.mania.gamestage.scoring.ScoreTracker
import vn.kozu.game.mania.gamestage.ui.PlayfieldLayout
import vn.kozu.game.mania.skin.ManiaSkin
import vn.kozu.game.mania.skin.ManiaSkinConfig
import vn.kozu.game.mania.skin.SkinColumn

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LandscapeRenderingTest {
    @Test
    fun holdBodyConnectsVisibleCapWithTransparentPadding() {
        val note = ChartNote(0, 0, 150, 350, NoteSample(1, 1, 0, 100, 0, null))
        val chart = ManiaChart(4, 5.0, 5.0, "", 0, 120.0, listOf(note))
        val engine = JudgementEngine(chart, ScoreTracker(2), object : JudgementEngine.Listener {
            override fun onJudgement(note: ChartNote, judgement: Judgement, errorMs: Double) {}
            override fun onHit(note: ChartNote) {}
        })
        val noteImage = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply {
            for (y in 4 until 12) for (x in 4 until 36) setPixel(x, y, android.graphics.Color.RED)
        }
        val skin = ManiaSkin(
            List(4) { SkinColumn(noteImage, null, null, null, null, null) },
            ManiaSkinConfig.parse("", 4), null, null, emptyMap(), emptyMap(), emptyMap(),
            mapOf(noteImage to ManiaSkin.noteAppearance(noteImage)),
        )
        val layout = PlayfieldLayout(1920f, 1080f, chart.keys)
        val projection = LandscapeProjection(layout, 1920f)
        val output = ImageBitmap(1920, 1080)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(output), Size(1920f, 1080f)) {
            drawPerspectivePlayfield(
                chart, engine, layout, 0.0, 1000.0, IntArray(chart.keys),
                Color.Red, Color.Red, Color.Transparent, Color.Black, 1f, skin,
            )
        }
        val tailProgress = projection.acceleratedProgressAt(350.0, 0.0, 1000.0)
        val headProgress = projection.acceleratedProgressAt(150.0, 0.0, 1000.0)
        val tailCenter = projection.noteCenterY(tailProgress, 0.2f, true)
        val headCenter = projection.noteCenterY(headProgress, 0.2f, true)
        val bitmap = output.asAndroidBitmap()
        for (y in (tailCenter.toInt() + 2) until (headCenter.toInt() - 2)) {
            val x = projection.columnCenterAt(0, projection.progressAtY(y.toFloat())).toInt()
            assertTrue("gap in hold at y=$y", android.graphics.Color.red(bitmap.getPixel(x, y)) > 100)
        }
    }

    @Test
    fun noteCenterMatchesPerspectiveTextureTransform() {
        val projection = LandscapeProjection(PlayfieldLayout(1920f, 1080f, 4), 1920f)
        val progress = 0.7f
        val bottom = projection.yAt(progress)
        val top = maxOf(projection.topY, bottom - projection.noteHeight(progress))
        val topProgress = projection.progressAtY(top)
        val bottomProgress = projection.progressAtY(bottom)
        val source = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
        val target = floatArrayOf(
            projection.boundaryAt(0, topProgress), top, projection.boundaryAt(1, topProgress), top,
            projection.boundaryAt(1, bottomProgress), bottom, projection.boundaryAt(0, bottomProgress), bottom,
        )
        val matrix = android.graphics.Matrix()
        assertTrue(matrix.setPolyToPoly(source, 0, target, 0, 4))
        for (fraction in listOf(0.2f, 0.5f, 0.8f)) {
            val point = floatArrayOf(0.5f, fraction)
            matrix.mapPoints(point)
            assertEquals(point[1], projection.noteCenterY(progress, fraction, true), 0.01f)
        }
    }

    @Test
    fun holdBodyFollowsAcceleratedEndpointsAndPinsHeadWhileHolding() {
        val note = ChartNote(0, 0, 900, 1200, NoteSample(1, 1, 0, 100, 0, null))
        val chart = ManiaChart(4, 5.0, 5.0, "", 0, 120.0, listOf(note))
        val engine = JudgementEngine(chart, ScoreTracker(2), object : JudgementEngine.Listener {
            override fun onJudgement(note: ChartNote, judgement: Judgement, errorMs: Double) {}
            override fun onHit(note: ChartNote) {}
        })
        val transparentNote = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        val skin = ManiaSkin(
            List(4) { SkinColumn(transparentNote, null, null, null, null, null) },
            ManiaSkinConfig.parse("", 4), null, null, emptyMap(), emptyMap(), emptyMap(),
            mapOf(transparentNote to ManiaSkin.noteAppearance(transparentNote)),
        )
        val layout = PlayfieldLayout(1920f, 1080f, chart.keys)
        val projection = LandscapeProjection(layout, 1920f)

        fun verify(now: Double, expectedHeadProgress: Float, expectedTailProgress: Float) {
            val image = ImageBitmap(1920, 1080)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(1920f, 1080f)) {
                drawPerspectivePlayfield(
                    chart, engine, layout, now, 1000.0, IntArray(chart.keys),
                    Color.Red, Color.Red, Color.Transparent, Color.Black, 1f, skin,
                )
            }
            val bitmap = image.asAndroidBitmap()
            val tailY = projection.yAt(expectedTailProgress)
            val top = maxOf(projection.topY, minOf(tailY - 10f, projection.noteCenterY(expectedTailProgress, 0.5f, true)))
            val headY = projection.yAt(expectedHeadProgress)
            val bottom = maxOf(headY - 10f, projection.noteCenterY(expectedHeadProgress, 0.5f, true))
            fun red(y: Float): Int {
                val x = projection.columnCenterAt(0, projection.progressAtY(y))
                return android.graphics.Color.red(bitmap.getPixel(x.toInt(), y.toInt()))
            }
            assertTrue("body should begin at accelerated tail: $now", red(top + 3f) > 200 && red(top - 3f) < 100)
            assertTrue("body should end at accelerated head: $now", red(bottom - 3f) > 200 && red(bottom + 3f) < 100)
        }

        verify(200.0, 0.09f, 0f)
        verify(600.0, 0.49f, 0.16f)
        verify(800.0, 0.81f, 0.36f)
        engine.press(0, 880.0)
        verify(880.0, 1f, 0.4624f)
        verify(1000.0, 1f, 0.64f)
    }

    @Test
    fun holdBodyMatchesTapColorAndVisibleWidthInAllPlayfields() {
        val note = ChartNote(0, 0, 150, 650, NoteSample(1, 1, 0, 100, 0, null))
        val chart = ManiaChart(4, 5.0, 5.0, "", 0, 120.0, listOf(note))
        val engine = JudgementEngine(chart, ScoreTracker(2), object : JudgementEngine.Listener {
            override fun onJudgement(note: ChartNote, judgement: Judgement, errorMs: Double) {}
            override fun onHit(note: ChartNote) {}
        })
        fun solid(color: Int) = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        val tap = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888).apply {
            for (y in 4 until 16) for (x in 4 until 16) setPixel(x, y, android.graphics.Color.RED)
        }
        val holdTexture = solid(android.graphics.Color.GREEN)
        val skin = ManiaSkin(
            List(4) { SkinColumn(tap, holdTexture, holdTexture, holdTexture, null, null) },
            ManiaSkinConfig.parse("", 4), null, null, emptyMap(), emptyMap(), emptyMap(),
            mapOf(tap to ManiaSkin.noteAppearance(tap)),
        )
        val layout = PlayfieldLayout(800f, 600f, chart.keys)
        val projection = LandscapeProjection(layout, 800f)
        for (type in 0..2) {
            val image = ImageBitmap(800, 600)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(800f, 600f)) {
                when (type) {
                    0 -> drawPortraitPlayfield(chart, engine, layout, 0.0, 1000.0, IntArray(4), Color.Blue, Color.Blue, Color.Transparent, Color.Black, 1f, skin)
                    1 -> drawLandscapeVerticalScrolling(chart, engine, layout, 0.0, 1000.0, IntArray(4), Color.Blue, Color.Blue, Color.Transparent, Color.Black, 1f, skin)
                    else -> drawPerspectivePlayfield(chart, engine, layout, 0.0, 1000.0, IntArray(4), Color.Blue, Color.Blue, Color.Transparent, Color.Black, 1f, skin)
                }
            }
            val bitmap = image.asAndroidBitmap()
            val headProgress = projection.acceleratedProgressAt(150.0, 0.0, 1000.0)
            val tailProgress = projection.acceleratedProgressAt(650.0, 0.0, 1000.0)
            val headY = if (type == 2) projection.yAt(headProgress) - projection.noteHeight(headProgress) / 2f else layout.judgeY * 0.85f
            val tailY = if (type == 2) projection.yAt(tailProgress) - projection.noteHeight(tailProgress) / 2f else layout.judgeY * 0.35f
            fun pixelAt(y: Float): Int {
                val x = if (type == 2) projection.columnCenterAt(0, projection.progressAtY(y)) else layout.columnX(0) + layout.columnWidth / 2f
                return bitmap.getPixel(x.toInt(), y.toInt())
            }
            for (cap in listOf(headY, tailY)) {
                val pixel = pixelAt(cap)
                assertTrue("type $type cap must use tap image", android.graphics.Color.red(pixel) > 200 && android.graphics.Color.green(pixel) < 20)
            }
            val bodyY = (headY + tailY) / 2f
            val body = pixelAt(bodyY)
            assertTrue("type $type body must match tap color", android.graphics.Color.red(body) > 200 && android.graphics.Color.blue(body) < 20)
            fun bodyX(fraction: Float) = if (type == 2) {
                val progress = projection.progressAtY(bodyY)
                val left = projection.boundaryAt(0, progress)
                left + (projection.boundaryAt(1, progress) - left) * (0.08f + 0.84f * fraction)
            } else {
                layout.columnX(0) + layout.columnWidth * (0.06f + 0.88f * fraction)
            }
            assertTrue("type $type body reaches visible note edge", android.graphics.Color.red(bitmap.getPixel(bodyX(0.25f).toInt(), bodyY.toInt())) > 200)
            assertTrue("type $type body excludes transparent padding", android.graphics.Color.red(bitmap.getPixel(bodyX(0.1f).toInt(), bodyY.toInt())) < 20)
        }
    }

    @Test
    fun hiddenAndFlashlightHideAllNotesButKeepJudgementLine() {
        val note = ChartNote(0, 0, 500, 700, NoteSample(1, 1, 0, 100, 0, null))
        val chart = ManiaChart(4, 5.0, 5.0, "", 0, 120.0, listOf(note))
        val engine = JudgementEngine(chart, ScoreTracker(2), object : JudgementEngine.Listener {
            override fun onJudgement(note: ChartNote, judgement: Judgement, errorMs: Double) {}
            override fun onHit(note: ChartNote) {}
        })
        val mods = GameMods().toggle(GameMod.HD).toggle(GameMod.FL)
        val layout = PlayfieldLayout(800f, 600f, chart.keys)
        for (type in 0..2) {
            val image = ImageBitmap(800, 600)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(800f, 600f)) {
                when (type) {
                    0 -> drawPortraitPlayfield(chart, engine, layout, 0.0, 1000.0, IntArray(4), Color.Red, Color.Red, Color.Green, Color.Black, 2f, null, mods = mods)
                    1 -> drawLandscapeVerticalScrolling(chart, engine, layout, 0.0, 1000.0, IntArray(4), Color.Red, Color.Red, Color.Green, Color.Black, 2f, null, mods)
                    else -> drawPerspectivePlayfield(chart, engine, layout, 0.0, 1000.0, IntArray(4), Color.Red, Color.Red, Color.Green, Color.Black, 2f, null, mods)
                }
            }
            val bitmap = image.asAndroidBitmap()
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            assertEquals(0, pixels.count { android.graphics.Color.red(it) > 40 })
            assertTrue(pixels.any { android.graphics.Color.green(it) > 40 })
        }
    }

    @Test
    fun verticalScrollingDrawsRoundNotes() {
        val note = ChartNote(0, 0, 500, 500, NoteSample(1, 1, 0, 100, 0, null))
        val chart = ManiaChart(4, 5.0, 5.0, "", 0, 120.0, listOf(note))
        val engine = JudgementEngine(chart, ScoreTracker(1), object : JudgementEngine.Listener {
            override fun onJudgement(note: ChartNote, judgement: Judgement, errorMs: Double) {}
            override fun onHit(note: ChartNote) {}
        })
        val layout = PlayfieldLayout(1920f, 1080f, chart.keys)
        val image = ImageBitmap(1920, 1080)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(1920f, 1080f)) {
            drawLandscapeVerticalScrolling(
                chart, engine, layout, 0.0, 1000.0, IntArray(chart.keys),
                Color.Red, Color.Blue, Color.Transparent, Color.Black, 1f, null,
            )
        }
        val bitmap = image.asAndroidBitmap()
        val centerX = (layout.columnX(0) + layout.columnWidth / 2f).toInt()
        val centerY = (layout.judgeY / 2f).toInt()
        val pixels = { x: Int, y: Int -> bitmap.getPixel(x, y) and 0x00ff0000 != 0 }
        val horizontal = (0 until bitmap.width).count { pixels(it, centerY) }
        val vertical = (0 until bitmap.height).count { pixels(centerX, it) }
        assertTrue(horizontal > 0)
        assertEquals(horizontal.toFloat(), vertical.toFloat(), 2f)
    }

    @Test
    fun judgementKeysRenderInPerspective() {
        val chart = ManiaChart(4, 5.0, 5.0, "", 0, 120.0, emptyList())
        val engine = JudgementEngine(chart, ScoreTracker(1), object : JudgementEngine.Listener {
            override fun onJudgement(note: ChartNote, judgement: Judgement, errorMs: Double) {}
            override fun onHit(note: ChartNote) {}
        })
        val key = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
        key.eraseColor(android.graphics.Color.RED)
        val skin = ManiaSkin(
            List(4) { SkinColumn(null, null, null, null, key, key) },
            ManiaSkinConfig.parse("", 4), null, null, emptyMap(), emptyMap(),
            mapOf(key to Rect(0, 0, key.width, key.height)),
            emptyMap(),
        )
        val layout = PlayfieldLayout(1920f, 1080f, chart.keys)
        val projection = LandscapeProjection(layout, 1920f)
        val range = projection.keyYRange(1080f)
        val image = ImageBitmap(1920, 1080)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(1920f, 1080f)) {
            drawPerspectivePlayfield(
                chart, engine, layout, 0.0, 1000.0, IntArray(chart.keys),
                Color.Red, Color.Blue, Color.Transparent, Color.Black, 1f, skin,
            )
        }
        val bitmap = image.asAndroidBitmap()
        val topY = (range.start + (range.endInclusive - range.start) * 0.2f).toInt()
        val bottomY = (range.start + (range.endInclusive - range.start) * 0.8f).toInt()
        fun redWidth(y: Int) = (0 until bitmap.width).count { bitmap.getPixel(it, y) and 0x00ff0000 != 0 }
        assertTrue(redWidth(topY) > 0)
        assertTrue(redWidth(bottomY) > redWidth(topY))
        assertEquals(0, redWidth((range.start - 2f).toInt()))
        assertEquals(0, redWidth((range.endInclusive + 2f).toInt()))
    }
}
