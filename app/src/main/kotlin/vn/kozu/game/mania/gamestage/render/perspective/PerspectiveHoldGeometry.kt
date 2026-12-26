package vn.kozu.game.mania.gamestage.render.perspective

import vn.kozu.game.mania.skin.SkinBodyMode
import vn.kozu.game.mania.skin.SkinUvRect

internal class PerspectiveHoldGeometry(private val projection: PerspectiveProjection) {
    private val quad = PerspectiveQuadGeometry(projection)
    private val positions = FloatArray(16)
    private val uv = FloatArray(8)

    /**
     * Arrays passed to emit are reused and must be consumed immediately.
     * The tile origin is the original, unclipped tail.
     */
    fun body(
        laneStart: Double,
        laneEnd: Double,
        tail: Double,
        head: Double,
        clipEnd: Double,
        region: SkinUvRect,
        mode: SkinBodyMode,
        tileLength: Double,
        maxTiles: Int,
        viewportWidth: Int,
        viewportHeight: Int,
        emit: (FloatArray, FloatArray) -> Unit,
    ) {
        bodyUv(
            laneStart, laneEnd, tail, head, clipEnd,
            region.left.toDouble(), region.right.toDouble(), region.top.toDouble(), region.bottom.toDouble(),
            mode, tileLength, maxTiles, viewportWidth, viewportHeight, false, emit,
        )
    }

    fun bodyUv(
        laneStart: Double,
        laneEnd: Double,
        tail: Double,
        head: Double,
        clipEnd: Double,
        textureLeft: Double,
        textureRight: Double,
        textureTop: Double,
        textureBottom: Double,
        mode: SkinBodyMode,
        tileLength: Double,
        maxTiles: Int,
        viewportWidth: Int,
        viewportHeight: Int,
        allowOutsideLanes: Boolean,
        emit: (FloatArray, FloatArray) -> Unit,
    ) {
        require(tail.isFinite() && head.isFinite() && tail < head)
        require(laneStart.isFinite() && laneEnd.isFinite() && laneStart < laneEnd)
        require(allowOutsideLanes || (laneStart >= 0.0 && laneEnd <= 1.0))
        require(clipEnd.isFinite() && clipEnd > 0.0 && clipEnd <= projection.maximumProgress)
        require(textureLeft.isFinite() && textureRight.isFinite() && textureLeft in 0.0..1.0 && textureRight in textureLeft..1.0)
        require(textureTop.isFinite() && textureBottom.isFinite() && textureTop in 0.0..1.0 &&
            textureBottom in 0.0..1.0 && textureTop != textureBottom)
        require(viewportWidth > 0 && viewportHeight > 0)
        if (mode == SkinBodyMode.TILE) require(tileLength.isFinite() && tileLength > 0.0 && maxTiles > 0)
        val from = maxOf(tail, 0.0)
        val to = minOf(head, clipEnd)
        if (from >= to) return
        when (mode) {
            SkinBodyMode.STRETCH -> {
                if (quad.planeQuad(
                    laneStart, laneEnd, tail, head, 0.0, clipEnd,
                    textureLeft, textureRight, textureTop, textureBottom,
                    viewportWidth, viewportHeight, positions, uv, allowOutsideLanes,
                )) emit(positions, uv)
            }
            SkinBodyMode.TILE -> {
                PerspectiveRibbon.tiles(tail, from, to, tileLength, maxTiles) { start, end, v0, v1 ->
                    val top = textureTop + (textureBottom - textureTop) * v0
                    val bottom = textureTop + (textureBottom - textureTop) * v1
                    if (quad.planeQuad(
                        laneStart, laneEnd, start, end, 0.0, clipEnd,
                        textureLeft, textureRight, top, bottom,
                        viewportWidth, viewportHeight, positions, uv, allowOutsideLanes,
                    )) emit(positions, uv)
                }
            }
        }
    }
}
