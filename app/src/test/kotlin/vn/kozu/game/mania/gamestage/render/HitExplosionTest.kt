package vn.kozu.game.mania.gamestage.render

import android.graphics.Bitmap
import android.graphics.Color
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.kozu.game.mania.gamestage.chart.ChartNote
import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.chart.NoteSample
import vn.kozu.game.mania.gamestage.engine.JudgementEngine
import vn.kozu.game.mania.gamestage.engine.JudgementEvent
import vn.kozu.game.mania.gamestage.engine.JudgementPart
import vn.kozu.game.mania.gamestage.engine.JudgementReason
import vn.kozu.game.mania.gamestage.render.perspective.PerspectiveEpoch
import vn.kozu.game.mania.gamestage.render.perspective.PerspectiveFrameExchange
import vn.kozu.game.mania.gamestage.scoring.Judgement
import vn.kozu.game.mania.gamestage.scoring.ScoreTracker
import vn.kozu.game.mania.skin.ManiaSkin
import vn.kozu.game.mania.skin.PerspectiveSkinAssets
import vn.kozu.game.mania.skin.SkinResourceBudget

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class HitExplosionTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun missingImageProducesNoFramesInEitherRenderer() {
        val skin = ManiaSkin.load(temporaryFolder.root, 4)
        assertTrue(skin.hitExplosionFrames().isEmpty())
        assertTrue(skin.holdLightFrames().isEmpty())
        PerspectiveSkinAssets.prepare(skin, 4, budget()).use {
            assertTrue(it.hitExplosionFrames.isEmpty())
            assertTrue(it.holdLightFrames.isEmpty())
        }
    }

    @Test
    fun staticAndAnimatedImagesAreLoadedIntoThePerspectiveAtlas() {
        png("lightingN.png", Color.RED)
        val staticSkin = ManiaSkin.load(temporaryFolder.root, 4)
        assertEquals(1, staticSkin.hitExplosionFrames().size)
        PerspectiveSkinAssets.prepare(staticSkin, 4, budget()).use {
            assertEquals(1, it.hitExplosionFrames.size)
        }

        png("lightingN-0.png", Color.GREEN)
        png("lightingN-1.png", Color.BLUE)
        val animatedSkin = ManiaSkin.load(temporaryFolder.root, 4)
        assertEquals(listOf(Color.GREEN, Color.BLUE), animatedSkin.hitExplosionFrames().map { it.getPixel(0, 0) })
        PerspectiveSkinAssets.prepare(animatedSkin, 4, budget()).use {
            assertEquals(2, it.hitExplosionFrames.size)
        }
    }

    @Test
    fun animationCanStartAtFrameOne() {
        png("lightingN-1.png", Color.GREEN)
        png("lightingN-2.png", Color.BLUE)
        val skin = ManiaSkin.load(temporaryFolder.root, 4)
        assertEquals(listOf(Color.GREEN, Color.BLUE), skin.hitExplosionFrames().map { it.getPixel(0, 0) })
        PerspectiveSkinAssets.prepare(skin, 4, budget()).use {
            assertEquals(2, it.hitExplosionFrames.size)
        }
    }

    @Test
    fun holdLightingLoadsStaticAndAnimatedFrames() {
        png("lightingL.png", Color.RED)
        val staticSkin = ManiaSkin.load(temporaryFolder.root, 4)
        assertEquals(1, staticSkin.holdLightFrames().size)
        PerspectiveSkinAssets.prepare(staticSkin, 4, budget()).use {
            assertEquals(1, it.holdLightFrames.size)
        }
        png("lightingL-1.png", Color.GREEN)
        png("lightingL-2.png", Color.BLUE)
        val animatedSkin = ManiaSkin.load(temporaryFolder.root, 4)
        assertEquals(listOf(Color.GREEN, Color.BLUE), animatedSkin.holdLightFrames().map { it.getPixel(0, 0) })
        PerspectiveSkinAssets.prepare(animatedSkin, 4, budget()).use {
            assertEquals(2, it.holdLightFrames.size)
        }
    }

    @Test
    fun holdLightingFollowsHoldReleaseAndRehold() {
        val note = ChartNote(0, 0, 1000, 2000, NoteSample(0, 0, 0, 100, 0, null))
        val chart = ManiaChart(1, 5.0, 5.0, "", 0, 120.0, listOf(note))
        val listener = object : JudgementEngine.Listener {
            override fun onJudgement(note: ChartNote, judgement: Judgement, errorMs: Double) {}
            override fun onHit(note: ChartNote) {}
        }
        val engine = JudgementEngine(chart, ScoreTracker(chart.scoringParts), listener)
        val publisher = RenderSnapshotPublisher(chart)
        fun capture(time: Double) = publisher.capture(engine, time, 1000.0, 0)

        assertTrue(capture(990.0).holdLights.isEmpty())
        engine.press(0, 1000.0)
        val start = capture(1000.0).holdLights.single()
        assertEquals(0f, start.alpha(1000.0), 0.001f)
        val held = capture(1080.0).holdLights.single()
        assertEquals(1f, held.alpha(1080.0), 0.001f)
        assertEquals(1, held.frameIndex(1085.0, 2))
        assertEquals(0, held.frameIndex(1170.0, 2))
        engine.release(0, 1200.0)
        assertEquals(1f, capture(1200.0).holdLights.single().alpha(1200.0), 0.001f)
        assertEquals(0.5f, capture(1260.0).holdLights.single().alpha(1260.0), 0.001f)
        engine.press(0, 1260.0)
        val resumed = capture(1260.0).holdLights.single()
        assertEquals(0.5f, resumed.alpha(1260.0), 0.001f)
        assertEquals(0, resumed.frameIndex(1260.0, 2))
        assertEquals(1f, capture(1340.0).holdLights.single().alpha(1340.0), 0.001f)
        engine.release(0, 2000.0)
        val fading = capture(2000.0)
        assertEquals(1f, fading.holdLights.single().alpha(2000.0), 0.001f)
        val frame = PerspectiveFrameExchange.Frame(1, 1)
        frame.copyFrom(fading, emptyList(), PerspectiveEpoch("game", 1, 1, 1, 1), 1, 1)
        assertEquals(fading.holdLights, frame.holdLights)
        assertTrue(capture(2120.0).holdLights.isEmpty())
    }

    @Test
    fun holdLightingTracksColumnsIndependently() {
        val sample = NoteSample(0, 0, 0, 100, 0, null)
        val notes = listOf(ChartNote(0, 0, 1000, 2000, sample), ChartNote(1, 1, 1000, 2000, sample))
        val chart = ManiaChart(2, 5.0, 5.0, "", 0, 120.0, notes)
        val listener = object : JudgementEngine.Listener {
            override fun onJudgement(note: ChartNote, judgement: Judgement, errorMs: Double) {}
            override fun onHit(note: ChartNote) {}
        }
        val engine = JudgementEngine(chart, ScoreTracker(chart.scoringParts), listener)
        val publisher = RenderSnapshotPublisher(chart)
        engine.press(0, 1000.0)
        engine.press(1, 1000.0)
        publisher.capture(engine, 1000.0, 1000.0, 0)
        engine.release(0, 1100.0)
        val released = publisher.capture(engine, 1100.0, 1000.0, 0).holdLights.associateBy { it.column }
        assertEquals(false, released.getValue(0).holding)
        assertEquals(true, released.getValue(1).holding)
        val remaining = publisher.capture(engine, 1220.0, 1000.0, 0).holdLights
        assertEquals(listOf(1), remaining.map { it.column })
    }

    @Test
    fun frameAndFadeFollowLegacyTiming() {
        assertEquals(0f, HitExplosionAnimation.alpha(0.0), 0.001f)
        assertEquals(1f, HitExplosionAnimation.alpha(80.0), 0.001f)
        assertEquals(0f, HitExplosionAnimation.alpha(200.0), 0.001f)
        assertEquals(0, HitExplosionAnimation.frameIndex(84.0, 2))
        assertEquals(1, HitExplosionAnimation.frameIndex(85.0, 2))
        assertEquals(1, HitExplosionAnimation.frameIndex(199.0, 2))
    }

    @Test
    fun successfulNotesCreateEffectsButMissesAndBrokenBodiesDoNot() {
        val note = ChartNote(0, 2, 100, 200, NoteSample(0, 0, 0, 100, 0, null))
        fun event(part: JudgementPart, result: Judgement?) =
            JudgementEvent(note, part, result, 0.0, 100.0, 0, JudgementReason.INPUT)

        assertEquals(HitExplosion(2, 105.0), HitExplosion.fromJudgement(event(JudgementPart.TAP, Judgement.GREAT), 105.0))
        assertEquals(HitExplosion(2, 105.0), HitExplosion.fromJudgement(event(JudgementPart.TAIL, Judgement.GREAT), 105.0))
        assertNull(HitExplosion.fromJudgement(event(JudgementPart.TAP, Judgement.MISS), 105.0))
        assertNull(HitExplosion.fromJudgement(event(JudgementPart.BODY, null), 105.0))
    }

    @Test
    fun frameExchangeRetainsMultipleHitsWhenSourceChanges() {
        val snapshot = RenderSnapshot(0, 2)
        val effects = mutableListOf(HitExplosion(0, 10.0), HitExplosion(1, 15.0))
        val frame = PerspectiveFrameExchange.Frame(0, 2)
        frame.copyFrom(snapshot, effects, PerspectiveEpoch("game", 1, 1, 1, 1), 1, 1)
        effects.clear()
        val copy = PerspectiveFrameExchange.Frame(0, 2)
        copy.copyFrom(frame)
        assertEquals(listOf(HitExplosion(0, 10.0), HitExplosion(1, 15.0)), copy.hitExplosions)
    }

    private fun png(name: String, color: Int) {
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        File(temporaryFolder.root, name).outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        bitmap.recycle()
    }

    private fun budget() = SkinResourceBudget(
        decodedPixelLimit = 4096,
        decodedByteLimit = 16384,
        gpuAtlasByteLimit = 16384,
        maxAnimationFrames = 512,
        maxAtlasDimension = 64,
    )
}
