package vn.kozu.game.mania.gamestage.render.perspective

import android.opengl.GLES30
import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.mods.GameMods
import vn.kozu.game.mania.skin.GlesSkinAtlas
import vn.kozu.game.mania.skin.PerspectiveSkinAssets

/**
 * Owns one context/layout generation. Construct, draw and release on the GL thread;
 * the caller retains the CPU skin assets until this scene is released.
 */
internal class PerspectiveScene(
    private val chart: ManiaChart,
    private val epoch: PerspectiveEpoch,
    projection: PerspectiveProjection,
    private val width: Int,
    private val height: Int,
    private val visibleDistance: Double,
    assets: PerspectiveSkinAssets,
    clipEnd: Double,
    laneInset: Double,
    pixelsPerSkinPixel: Double,
    lineWidthPx: Double,
    lineHeightPx: Double,
    commandCapacity: Int,
    batchCapacity: Int,
    maxBodyTiles: Int,
    maskByteLimit: Long,
    targetFramebuffer: Int = 0,
) {
    private val owner = Thread.currentThread()
    private val atlas = GlesSkinAtlas(epoch.skin)
    private val planner = PerspectivePlanner(chart, projection, clipEnd)
    private val commands = PerspectiveCommands(commandCapacity)
    private val batch: GlesSpriteBatch
    private val mask: GlesNoteLayer
    private val renderer: PerspectiveCommandRenderer
    private var released = false

    init {
        require(width > 0 && height > 0 && visibleDistance.isFinite() && visibleDistance > 0.0)
        require(assets.table.skinGeneration == epoch.skin) { "Skin generation does not match the scene epoch" }
        require(targetFramebuffer >= 0)
        val majorVersion = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAJOR_VERSION, majorVersion, 0)
        check(majorVersion[0] >= 3) { "OpenGL ES 3.0 is required" }
        var createdBatch: GlesSpriteBatch? = null
        var createdMask: GlesNoteLayer? = null
        try {
            val uploaded = atlas.prepare(assets.atlas)
            createdBatch = GlesSpriteBatch(batchCapacity)
            createdMask = GlesNoteLayer(width, height, maskByteLimit, targetFramebuffer)
            val field = PerspectiveFieldPass(
                projection, chart.keys, clipEnd, width, height, lineWidthPx, lineHeightPx,
                assets.table, uploaded.textureIds, createdBatch, pixelsPerSkinPixel, laneInset,
            )
            val notes = PerspectiveNotePass(
                projection, chart.keys, clipEnd, width, height, laneInset, assets.table,
                uploaded.textureIds, createdBatch, maxBodyTiles, pixelsPerSkinPixel,
            )
            renderer = PerspectiveCommandRenderer(chart, field, notes, createdBatch, createdMask)
            batch = createdBatch
            mask = createdMask
        } catch (error: Throwable) {
            createdMask?.release()
            createdBatch?.release()
            atlas.release()
            throw error
        }
    }

    val drawCalls: Int get() = renderer.drawCalls

    fun draw(frame: PerspectiveFrameExchange.Frame, mods: GameMods, targetFramebuffer: Int = 0) {
        check(Thread.currentThread() === owner && !released)
        require(frame.epoch == epoch) { "Frame epoch does not match the GL scene" }
        require(targetFramebuffer >= 0)
        planner.plan(frame, frame.timeMs, visibleDistance, commands)
        val inBreak = chart.breaks.any { frame.timeMs >= it.startMs && frame.timeMs <= it.endMs }
        val visibility = PerspectiveVisibility.create(mods, frame.combo, projectionJudgeY, height.toFloat(), inBreak)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, targetFramebuffer)
        GLES30.glViewport(0, 0, width, height)
        renderer.render(commands, frame.timeMs, visibility, targetFramebuffer)
    }

    private val projectionJudgeY = projection.judgeY.toFloat()

    fun release() {
        check(Thread.currentThread() === owner)
        if (released) return
        mask.release()
        batch.release()
        atlas.release()
        released = true
    }
}
