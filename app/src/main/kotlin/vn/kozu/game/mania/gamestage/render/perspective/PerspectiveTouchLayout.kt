package vn.kozu.game.mania.gamestage.render.perspective

import vn.kozu.game.mania.gamestage.ui.TouchInputRouter

internal class PerspectiveTouchLayout(
    projection: PerspectiveProjection,
    width: Int,
    height: Int,
    private val keys: Int,
) {
    val left = (projection.centerX - projection.nearWidth / 2.0).toFloat()
    val columnWidth = (projection.nearWidth / keys).toFloat()
    val top = maxOf(0.0, projection.judgeY - height * 0.22).toFloat()
    val bottom = height.toFloat()

    init {
        require(width > 0 && height > 0 && keys in 1..20)
        require(projection.centerX - projection.nearWidth / 2.0 >= 0.0)
        require(projection.centerX + projection.nearWidth / 2.0 <= width)
        require(projection.judgeY in 0.0..height.toDouble())
        require(left.isFinite() && columnWidth.isFinite() && columnWidth > 0f && top < bottom)
    }

    fun router(offsetX: Float = 0f, offsetY: Float = 0f): TouchInputRouter {
        require(offsetX.isFinite() && offsetY.isFinite())
        val x = left + offsetX
        val y0 = top + offsetY
        val y1 = bottom + offsetY
        require(x.isFinite() && y0.isFinite() && y1.isFinite() && y0 < y1)
        return TouchInputRouter(keys, x, columnWidth, y0, y1)
    }
}
