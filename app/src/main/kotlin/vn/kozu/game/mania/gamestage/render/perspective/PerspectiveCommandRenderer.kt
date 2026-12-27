package vn.kozu.game.mania.gamestage.render.perspective

import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.skin.SkinBlendMode

internal class PerspectiveCommandRenderer(
    private val chart: ManiaChart,
    private val field: PerspectiveFieldPass,
    private val notes: PerspectiveNotePass,
    private val batch: GlesSpriteBatch,
    private val noteLayer: GlesNoteLayer? = null,
) {
    init {
        require(field.viewportWidth == notes.viewportWidth && field.viewportHeight == notes.viewportHeight)
        require(noteLayer == null || noteLayer.width == field.viewportWidth && noteLayer.height == field.viewportHeight)
    }

    var drawCalls = 0
        private set
    var capacityFlushes = 0
        private set
    var textureFlushes = 0
        private set
    var maskFlushes = 0
        private set
    var blendFlushes = 0
        private set
    var uvModeFlushes = 0
        private set
    var vertexCount = 0L
        private set
    var indexCount = 0L
        private set
    private val fullScreen = floatArrayOf(
        -1f, 1f, 0f, 1f, 1f, 1f, 0f, 1f,
        1f, -1f, 0f, 1f, -1f, -1f, 0f, 1f,
    )
    private val layerUv = floatArrayOf(0f, 1f, 1f, 1f, 1f, 0f, 0f, 0f)

    fun render(commands: PerspectiveCommands, displayTimeMs: Double, visibility: PerspectiveVisibility, targetFramebuffer: Int = 0) {
        require(displayTimeMs.isFinite() && targetFramebuffer >= 0 && visibility.viewportHeight == field.viewportHeight.toFloat())
        drawCalls = 0
        capacityFlushes = 0
        textureFlushes = 0
        maskFlushes = 0
        blendFlushes = 0
        uvModeFlushes = 0
        vertexCount = 0
        indexCount = 0
        val maskLayer = if (visibility.mode != PerspectiveVisibility.NONE) {
            requireNotNull(noteLayer) { "A note mask buffer is required for HD or FL" }.also {
                require(it.height.toFloat() == visibility.viewportHeight)
            }
        } else null
        val unmasked = maskLayer?.unmasked ?: visibility
        batch.begin()
        var drawing = true
        var layerActive = false
        try {
            for (index in 0 until commands.count) {
                val isNote = when (commands.component(index)) {
                    PerspectiveComponent.TAP, PerspectiveComponent.HOLD_HEAD,
                    PerspectiveComponent.HOLD_BODY, PerspectiveComponent.HOLD_TAIL -> true
                    else -> false
                }
                if (!isNote) {
                    if (layerActive) {
                        finishBatch()
                        drawing = false
                        requireNotNull(maskLayer).bindTarget(targetFramebuffer)
                        layerActive = false
                        batch.begin()
                        drawing = true
                        batch.setBlend(SkinBlendMode.NORMAL)
                        batch.setVisibility(visibility)
                        batch.quad(maskLayer.textureId, fullScreen, layerUv, 1f, 1f, 1f, 1f)
                    }
                    check(field.submit(commands, index, displayTimeMs))
                    continue
                }
                if (maskLayer != null && !layerActive) {
                    finishBatch()
                    drawing = false
                    maskLayer.begin()
                    layerActive = true
                    batch.begin()
                    drawing = true
                }
                val noteId = commands.noteId(index)
                require(noteId in chart.notes.indices)
                val elapsed = displayTimeMs - chart.notes[noteId].timeMs
                check(notes.submit(commands, index, displayTimeMs, elapsed, unmasked)) {
                    "Unsupported perspective command: ${commands.component(index)}"
                }
            }
            if (layerActive) {
                finishBatch()
                drawing = false
                requireNotNull(maskLayer).bindTarget(targetFramebuffer)
                layerActive = false
                batch.begin()
                drawing = true
                batch.setVisibility(visibility)
                batch.quad(maskLayer.textureId, fullScreen, layerUv, 1f, 1f, 1f, 1f)
            }
            finishBatch()
            drawing = false
        } finally {
            if (drawing) batch.abort()
            if (layerActive) requireNotNull(maskLayer).bindTarget(targetFramebuffer)
        }
    }

    private fun finishBatch() {
        batch.end()
        drawCalls += batch.drawCalls
        capacityFlushes += batch.capacityFlushes
        textureFlushes += batch.textureFlushes
        maskFlushes += batch.maskFlushes
        blendFlushes += batch.blendFlushes
        uvModeFlushes += batch.uvModeFlushes
        vertexCount += batch.vertexCount
        indexCount += batch.indexCount
    }
}
