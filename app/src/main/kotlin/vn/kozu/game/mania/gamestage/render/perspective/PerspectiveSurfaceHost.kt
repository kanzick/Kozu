package vn.kozu.game.mania.gamestage.render.perspective

import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.atomic.AtomicLong
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay
import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.engine.JudgementEngine
import vn.kozu.game.mania.gamestage.mods.GameMods
import vn.kozu.game.mania.gamestage.render.HitExplosion
import vn.kozu.game.mania.skin.PerspectiveSkinAssets

/** Owns assets after construction; callbacks and public methods run on the main thread. */
internal class PerspectiveSurfaceHost(
    context: Context,
    sessionId: String,
    chart: ManiaChart,
    mods: GameMods,
    visibleDistance: Double,
    density: Double,
    clockGeneration: Long,
    previousContextGeneration: Long,
    private val assets: PerspectiveSkinAssets,
    commandCapacity: Int,
    batchCapacity: Int,
    maxBodyTiles: Int,
    maskByteLimit: Long,
    private val onUnavailable: () -> Unit,
    private val onReady: (PerspectiveSurfaceReady) -> Unit,
    private val onFailure: (String) -> Unit,
) : AutoCloseable {
    private val main = Handler(Looper.getMainLooper())
    private val bridge = PerspectiveFrameBridge(sessionId, chart)
    private val contextGeneration = AtomicLong(previousContextGeneration)
    private var requestedClockGeneration = clockGeneration
    private var closed = false
    private var paused = false
    private var assetsClosed = false

    init {
        checkMain()
    }

    private val renderer = PerspectiveSurfaceRenderer(
        sessionId, chart, mods, visibleDistance, density, clockGeneration, previousContextGeneration,
        assets, bridge.exchange, commandCapacity, batchCapacity, maxBodyTiles, maskByteLimit,
        onInvalidated = { generation ->
            contextGeneration.updateAndGet { maxOf(it, generation) }
            if (bridge.invalidate(generation) == PerspectiveFrameBridge.Invalidation.ACTIVE) {
                main.post {
                    if (!closed) onUnavailable()
                }
            }
        },
        onReady = { ready ->
            val ticket = bridge.offer(ready)
            if (ticket != null) {
                main.post {
                    if (!closed && !paused && bridge.activate(ticket)) onReady(ready)
                }
            }
        },
        onFailure = { message ->
            main.post {
                if (!closed) onFailure(message)
            }
        },
    )

    val view: GLSurfaceView = object : GLSurfaceView(context) {
        override fun onAttachedToWindow() {
            check(!closed)
            super.onAttachedToWindow()
        }

        override fun onDetachedFromWindow() {
            invalidateOnMain()
            super.onDetachedFromWindow()
            renderer.forgetContextAfterThreadExit(requestedClockGeneration)
            if (closed) closeAssets()
        }
    }.apply {
        setEGLContextClientVersion(3)
        setEGLConfigChooser { egl, display ->
            installGlFailureHandler()
            val attributes = intArrayOf(
                EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 0, EGL10.EGL_STENCIL_SIZE, 0,
                EGL10.EGL_RENDERABLE_TYPE, 0x40, EGL10.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            if (!egl.eglChooseConfig(display, attributes, configs, 1, count) || count[0] == 0 || configs[0] == null) {
                throw IllegalStateException("No compatible GLES 3 EGL configuration")
            }
            configs[0]!!
        }
        setEGLContextFactory(object : GLSurfaceView.EGLContextFactory {
            override fun createContext(egl: EGL10, display: EGLDisplay, config: EGLConfig): EGLContext {
                val result = egl.eglCreateContext(
                    display, config, EGL10.EGL_NO_CONTEXT, intArrayOf(0x3098, 3, EGL10.EGL_NONE),
                )
                if (result == null || result == EGL10.EGL_NO_CONTEXT) throw IllegalStateException("Cannot create GLES 3 context")
                return result
            }

            override fun destroyContext(egl: EGL10, display: EGLDisplay, context: EGLContext) {
                if (!egl.eglDestroyContext(display, context)) throw IllegalStateException("Cannot release GLES context")
            }
        })
        holder.setFormat(PixelFormat.TRANSLUCENT)
        setZOrderOnTop(true)
        preserveEGLContextOnPause = false
        setRenderer(renderer)
        renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
    }

    fun current(): PerspectiveSurfaceReady? {
        checkMain()
        return bridge.current()
    }

    fun contextGeneration(): Long = contextGeneration.get()

    fun publish(engine: JudgementEngine, timeMs: Double, travelMs: Double, combo: Int, nowNanos: Long, effects: List<HitExplosion> = emptyList()): Boolean {
        checkMain()
        return !closed && !paused && bridge.publish(engine, timeMs, travelMs, combo, nowNanos, effects)
    }

    fun changeClockGeneration(generation: Long) {
        checkMain()
        check(!closed)
        check(view.isAttachedToWindow)
        require(generation > requestedClockGeneration)
        requestedClockGeneration = generation
        invalidateOnMain()
        check(!closed)
        view.queueEvent { renderer.changeClockGeneration(generation) }
    }

    fun onPause() {
        checkMain()
        if (closed || paused) return
        paused = true
        invalidateOnMain()
        if (closed) return
        view.queueEvent { renderer.suspendScene() }
        view.onPause()
    }

    fun onResume() {
        checkMain()
        if (closed || !paused) return
        paused = false
        view.onResume()
    }

    override fun close() {
        checkMain()
        if (closed) return
        closed = true
        bridge.close()
        if (view.isAttachedToWindow) {
            view.queueEvent {
                try {
                    renderer.release()
                } finally {
                    main.post { closeAssets() }
                }
            }
        } else {
            closeAssets()
        }
        onUnavailable()
    }

    private fun invalidateOnMain() {
        checkMain()
        if (bridge.invalidate(contextGeneration.get()) == PerspectiveFrameBridge.Invalidation.ACTIVE && !closed) {
            onUnavailable()
        }
    }

    private fun closeAssets() {
        checkMain()
        if (!assetsClosed) {
            assetsClosed = true
            assets.close()
        }
    }

    private fun checkMain() {
        check(Looper.myLooper() === Looper.getMainLooper())
    }

    private fun installGlFailureHandler() {
        val thread = Thread.currentThread()
        val previous = checkNotNull(thread.uncaughtExceptionHandler)
        thread.uncaughtExceptionHandler = Thread.UncaughtExceptionHandler { failedThread, error ->
            if (error is RuntimeException) {
                Log.e("PerspectiveSurfaceHost", "GL thread failed", error)
                bridge.invalidate(contextGeneration.get())
                main.post { if (!closed) onFailure(error.message ?: error.javaClass.simpleName) }
            } else {
                previous.uncaughtException(failedThread, error)
            }
        }
    }
}
