package vn.kozu.game.mania.gamestage.render.perspective

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.mods.GameMods
import vn.kozu.game.mania.skin.PerspectiveSkinAssets

/** Callbacks run on the GL thread and must not block it. */
internal class PerspectiveSurfaceRenderer(
    private val sessionId: String,
    private val chart: ManiaChart,
    private val mods: GameMods,
    private val visibleDistance: Double,
    private val density: Double,
    private var clockGeneration: Long,
    previousContextGeneration: Long,
    private val assets: PerspectiveSkinAssets,
    private val exchange: PerspectiveFrameExchange,
    private val commandCapacity: Int,
    private val batchCapacity: Int,
    private val maxBodyTiles: Int,
    private val maskByteLimit: Long,
    private val onInvalidated: (Long) -> Unit,
    private val onReady: (PerspectiveSurfaceReady) -> Unit,
    private val onFailure: (String) -> Unit,
) : GLSurfaceView.Renderer {
    private var contextGeneration = previousContextGeneration
    private var layoutGeneration = 0L
    private var current: PerspectiveSurfaceReady? = null
    private var scene: PerspectiveScene? = null
    private val retained = PerspectiveFrameExchange.Frame(chart.notes.size, chart.keys)
    private var hasFrame = false
    private var failed = false
    private var disposed = false
    private var owner: Thread? = null

    init {
        require(sessionId.isNotBlank() && visibleDistance.isFinite() && visibleDistance > 0.0)
        require(density.isFinite() && density > 0.0)
        require(clockGeneration >= 0)
        require(previousContextGeneration >= 0)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        check(!disposed)
        owner = Thread.currentThread()
        current = null
        scene = null
        hasFrame = false
        failed = false
        check(contextGeneration < Long.MAX_VALUE)
        contextGeneration++
        layoutGeneration = 0
        onInvalidated(contextGeneration)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        check(Thread.currentThread() === owner)
        if (disposed || failed) return
        onInvalidated(contextGeneration)
        current = null
        hasFrame = false
        try {
            scene?.release()
            scene = null
            require(width > 0 && height > 0)
            check(layoutGeneration < Long.MAX_VALUE)
            layoutGeneration++
            val projection = PerspectiveProjection.forViewport(width, height, chart.keys)
            val clipEnd = minOf(projection.maximumProgress, projection.progressAtY(height.toDouble()))
            val epoch = PerspectiveEpoch(sessionId, layoutGeneration, assets.table.skinGeneration, clockGeneration, contextGeneration)
            val visibility = PerspectiveVisibilityBounds.prepare(
                projection, height, chart.keys, clipEnd, NOTE_LANE_INSET, density,
                visibleDistance, 0.0, 0.0, assets.table,
            )
            val nextScene = PerspectiveScene(
                chart, epoch, projection, width, height, visibleDistance, assets, clipEnd,
                NOTE_LANE_INSET, density, density, 4.0 * density, commandCapacity, batchCapacity,
                maxBodyTiles, maskByteLimit,
            )
            scene = nextScene
            val touch = PerspectiveTouchLayout(projection, width, height, chart.keys)
            val ready = PerspectiveSurfaceReady(epoch, projection, visibility, touch, width, height)
            current = ready
            onReady(ready)
        } catch (error: RuntimeException) {
            fail(error)
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        check(Thread.currentThread() === owner)
        val ready = current ?: return
        val activeScene = scene ?: return
        if (disposed || failed) return
        try {
            if (exchange.consumeLatest(ready.epoch) { retained.copyFrom(it) }) hasFrame = true
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, ready.width, ready.height)
            GLES30.glClearColor(0f, 0f, 0f, 0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            if (hasFrame) activeScene.draw(retained, mods)
        } catch (error: RuntimeException) {
            fail(error)
        }
    }

    fun changeClockGeneration(generation: Long) {
        check(owner == null || Thread.currentThread() === owner)
        check(!disposed)
        require(generation > clockGeneration)
        clockGeneration = generation
        current?.let { onSurfaceChanged(null, it.width, it.height) }
    }

    fun suspendScene() {
        check(owner == null || Thread.currentThread() === owner)
        if (disposed) return
        onInvalidated(contextGeneration)
        current = null
        try {
            scene?.release()
        } catch (error: RuntimeException) {
            fail(error)
        } finally {
            scene = null
            hasFrame = false
        }
    }

    fun forgetContextAfterThreadExit(latestClockGeneration: Long) {
        require(latestClockGeneration >= clockGeneration)
        clockGeneration = latestClockGeneration
        current = null
        scene = null
        hasFrame = false
        owner = null
    }

    fun release() {
        check(owner == null || Thread.currentThread() === owner)
        if (disposed) return
        onInvalidated(contextGeneration)
        current = null
        try {
            scene?.release()
        } catch (error: RuntimeException) {
            fail(error)
        } finally {
            scene = null
            hasFrame = false
            disposed = true
        }
    }

    private fun fail(error: RuntimeException) {
        current = null
        hasFrame = false
        failed = true
        onInvalidated(contextGeneration)
        onFailure(error.message ?: error.javaClass.simpleName)
    }

    private companion object {
        const val NOTE_LANE_INSET = 0.08
    }
}
