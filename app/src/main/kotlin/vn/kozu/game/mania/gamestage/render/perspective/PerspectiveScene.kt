package vn.kozu.game.mania.gamestage.render.perspective

import android.opengl.GLES30
import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.mods.GameMods
import vn.kozu.game.mania.gamestage.render.HitExplosionAnimation
import vn.kozu.game.mania.skin.GlesSkinAtlas
import vn.kozu.game.mania.skin.PerspectiveSkinAssets
import vn.kozu.game.mania.skin.SkinBlendMode
import vn.kozu.game.mania.skin.SkinAtlasRegion

/**
 * Owns one context/layout generation. Construct, draw and release on the GL thread;
 * the caller retains the CPU skin assets until this scene is released.
 */
internal class PerspectiveScene(
    private val chart: ManiaChart,
    private val epoch: PerspectiveEpoch,
    private val projection: PerspectiveProjection,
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
    private val textures: IntArray
    private val explosionFrames = assets.hitExplosionFrames
    private val holdFrames = assets.holdLightFrames
    private val explosionPositions = FloatArray(16)
    private val explosionUvs = FloatArray(8)
    private var explosionDrawCalls = 0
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
            textures = uploaded.textureIds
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

    val drawCalls: Int get() = renderer.drawCalls + explosionDrawCalls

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
        explosionDrawCalls = 0
        if ((explosionFrames.isNotEmpty() && frame.hitExplosions.isNotEmpty()) ||
            (holdFrames.isNotEmpty() && frame.holdLights.isNotEmpty())
        ) {
            batch.begin()
            try {
                batch.setBlend(SkinBlendMode.ADDITIVE)
                if (holdFrames.isNotEmpty()) {
                    for (effect in frame.holdLights) {
                        val alpha = effect.alpha(frame.timeMs)
                        if (alpha <= 0f) continue
                        val image = holdFrames[effect.frameIndex(frame.timeMs, holdFrames.size)]
                        submitLight(image, effect.column, alpha)
                    }
                }
                if (explosionFrames.isNotEmpty()) {
                    for (effect in frame.hitExplosions) {
                        val elapsed = frame.timeMs - effect.startMs
                        val alpha = HitExplosionAnimation.alpha(elapsed)
                        if (alpha <= 0f) continue
                        val image = explosionFrames[HitExplosionAnimation.frameIndex(elapsed, explosionFrames.size)]
                        submitLight(image, effect.column, alpha)
                    }
                }
                batch.end()
                explosionDrawCalls = batch.drawCalls
            } catch (error: Throwable) {
                batch.abort()
                throw error
            }
        }
    }

    private fun submitLight(image: SkinAtlasRegion, column: Int, alpha: Float) {
        val spriteWidth = projection.nearWidth / chart.keys * 2.0
        val spriteHeight = spriteWidth * image.height / image.width
        val centerX = projection.x((column + 0.5) / chart.keys, 1.0)
        val x0 = (2.0 * (centerX - spriteWidth / 2.0) / width - 1.0).toFloat()
        val x1 = (2.0 * (centerX + spriteWidth / 2.0) / width - 1.0).toFloat()
        val y0 = (1.0 - 2.0 * (projection.judgeY - spriteHeight / 2.0) / height).toFloat()
        val y1 = (1.0 - 2.0 * (projection.judgeY + spriteHeight / 2.0) / height).toFloat()
        val positions = explosionPositions
        positions[0] = x0; positions[1] = y0; positions[2] = 0f; positions[3] = 1f
        positions[4] = x1; positions[5] = y0; positions[6] = 0f; positions[7] = 1f
        positions[8] = x1; positions[9] = y1; positions[10] = 0f; positions[11] = 1f
        positions[12] = x0; positions[13] = y1; positions[14] = 0f; positions[15] = 1f
        val uv = image.uv
        val uvs = explosionUvs
        uvs[0] = uv.left; uvs[1] = uv.top
        uvs[2] = uv.right; uvs[3] = uv.top
        uvs[4] = uv.right; uvs[5] = uv.bottom
        uvs[6] = uv.left; uvs[7] = uv.bottom
        batch.quad(textures[image.pageIndex], positions, uvs, 1f, 1f, 1f, alpha)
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
