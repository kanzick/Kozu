package vn.kozu.game.mania.gamestage.render.perspective

internal class PerspectiveQuadGeometry(private val projection: PerspectiveProjection) {
    fun planeQuad(
        laneStart: Double,
        laneEnd: Double,
        progressStart: Double,
        progressEnd: Double,
        clipStart: Double,
        clipEnd: Double,
        textureLeft: Double,
        textureRight: Double,
        textureStart: Double,
        textureEnd: Double,
        viewportWidth: Int,
        viewportHeight: Int,
        positions: FloatArray,
        uv: FloatArray,
        allowOutsideLanes: Boolean = false,
    ): Boolean {
        require(laneStart.isFinite() && laneEnd.isFinite() && laneStart < laneEnd)
        require(allowOutsideLanes || (laneStart >= 0.0 && laneEnd <= 1.0))
        require(progressStart.isFinite() && progressEnd.isFinite() && progressStart < progressEnd)
        val span = progressEnd - progressStart
        require(span.isFinite())
        require(clipStart.isFinite() && clipEnd.isFinite() && clipStart >= 0.0 &&
            clipStart < clipEnd && clipEnd <= projection.maximumProgress)
        require(textureLeft.isFinite() && textureRight.isFinite() && textureStart.isFinite() && textureEnd.isFinite())
        require(viewportWidth > 0 && viewportHeight > 0 && positions.size >= 16 && uv.size >= 8)
        val start = maxOf(progressStart, clipStart)
        val end = minOf(progressEnd, clipEnd)
        if (start >= end) return false
        val uvSpan = textureEnd - textureStart
        require(uvSpan.isFinite())
        val startV = textureStart + uvSpan * ((start - progressStart) / span)
        val endV = textureStart + uvSpan * ((end - progressStart) / span)
        require(startV.isFinite() && endV.isFinite())
        for (index in 0..3) {
            val right = index == 1 || index == 2
            val near = index >= 2
            val progress = if (near) end else start
            val denominator = projection.denominator(progress)
            val lane = if (right) laneEnd else laneStart
            val x = if (allowOutsideLanes) projection.centerX + (lane - 0.5) * projection.width(progress)
                else projection.x(lane, progress)
            val y = projection.y(progress)
            val xClip = ((2.0 * x / viewportWidth - 1.0) * denominator).toFloat()
            val yClip = ((1.0 - 2.0 * y / viewportHeight) * denominator).toFloat()
            val w = denominator.toFloat()
            val u = (if (right) textureRight else textureLeft).toFloat()
            val v = (if (near) endV else startV).toFloat()
            require(xClip.isFinite() && yClip.isFinite() && w.isFinite() && w > 0f && u.isFinite() && v.isFinite())
            positions[index * 4] = xClip
            positions[index * 4 + 1] = yClip
            positions[index * 4 + 2] = 0f
            positions[index * 4 + 3] = w
            uv[index * 2] = u
            uv[index * 2 + 1] = v
        }
        return true
    }
}
