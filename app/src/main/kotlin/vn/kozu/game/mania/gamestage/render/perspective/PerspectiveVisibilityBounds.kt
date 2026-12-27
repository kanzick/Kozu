package vn.kozu.game.mania.gamestage.render.perspective

import vn.kozu.game.mania.gamestage.render.RenderVisibilityWindow
import vn.kozu.game.mania.skin.SkinComponent
import vn.kozu.game.mania.skin.SkinSizingPolicy
import vn.kozu.game.mania.skin.PERSPECTIVE_RECEPTOR_HEIGHT_FRACTION

internal object PerspectiveVisibilityBounds {
    fun prepare(
        projection: PerspectiveProjection,
        viewportHeight: Int,
        keys: Int,
        clipEnd: Double,
        laneInset: Double,
        pixelsPerSkinPixel: Double,
        visibleDistance: Double,
        lookBehindMs: Double,
        lookAheadMs: Double,
        skin: PerspectiveSkinTable,
    ): RenderVisibilityWindow {
        require(viewportHeight > 0 && keys in 1..20 && clipEnd in 1.0..projection.maximumProgress)
        require(laneInset.isFinite() && laneInset >= 0.0 && laneInset < 0.5)
        require(pixelsPerSkinPixel.isFinite() && pixelsPerSkinPixel > 0.0)
        require(visibleDistance.isFinite() && visibleDistance > 0.0)
        val spanY = projection.judgeY - projection.farY
        val laneWidth = (1.0 - 2.0 * laneInset) / keys
        var minAnchor = 0.0
        var maxAnchor = clipEnd
        val components = arrayOf(SkinComponent.TAP, SkinComponent.HOLD_HEAD, SkinComponent.HOLD_TAIL)
        fun inverse(y: Double, offset: Double): Double {
            val base = y - projection.farY
            val denominator = projection.farRatio * spanY + (1.0 - projection.farRatio) * base
            require(denominator.isFinite() && denominator > 0.0) {
                "Skin sprite extends beyond the finite perspective visibility horizon"
            }
            return ((base - offset) / denominator).also { require(it.isFinite()) }
        }
        for (component in components) for (lane in 0 until keys) {
            for (state in PerspectiveSpriteState.entries) {
                val sprite = skin.sprite(component, lane, state)
                for (i in 0 until sprite.frameCount) {
                    val frame = sprite.frameAt(i)
                    val aspect = frame.pixelHeight.toDouble() / frame.pixelWidth
                    when (sprite.sizing) {
                        SkinSizingPolicy.PLANE -> {
                            val height = laneWidth * projection.nearWidth * aspect
                            val span = projection.capSpanAtJudge(
                                height, projection.nearWidth / keys * PERSPECTIVE_RECEPTOR_HEIGHT_FRACTION,
                                sprite.pivotY.toDouble(), viewportHeight,
                            )
                            val top = projection.capTopAtJudge(span, sprite.pivotY.toDouble())
                            val bottom = projection.capBottomAtJudge(span, sprite.pivotY.toDouble())
                            minAnchor = minOf(minAnchor, projection.capProgressAtOffset(0.0, -bottom, clipEnd))
                            val maxScale = maxOf(1.0, projection.width(clipEnd) / projection.nearWidth)
                            maxAnchor = maxOf(maxAnchor, projection.capProgressAtOffset(clipEnd, top * maxScale, clipEnd))
                        }
                        SkinSizingPolicy.SCREEN -> {
                            val height = frame.pixelHeight * pixelsPerSkinPixel
                            require(height.isFinite())
                            minAnchor = minOf(minAnchor, inverse(-height * (1.0 - sprite.pivotY), 0.0))
                            maxAnchor = maxOf(maxAnchor, inverse(viewportHeight + height * sprite.pivotY, 0.0))
                        }
                        SkinSizingPolicy.BILLBOARD -> {
                            val heightNumerator = laneWidth * projection.farWidth * aspect
                            val topOffset = -heightNumerator * sprite.pivotY
                            val bottomOffset = heightNumerator * (1.0 - sprite.pivotY)
                            require(projection.farRatio * spanY + (1.0 - projection.farRatio) * topOffset > 0.0) {
                                "Billboard skin has no finite near visibility bound"
                            }
                            minAnchor = minOf(minAnchor, inverse(0.0, bottomOffset))
                            maxAnchor = maxOf(maxAnchor, inverse(viewportHeight.toDouble(), topOffset))
                        }
                    }
                }
            }
        }
        val minDepth = projection.scrollProgressAtDepth(projection.screenDepthAtExtendedProgress(minAnchor, clipEnd), clipEnd)
        val maxDepth = projection.scrollProgressAtDepth(projection.screenDepthAtExtendedProgress(maxAnchor, clipEnd), clipEnd)
        return RenderVisibilityWindow(
            pastDistance = maxOf(0.0, maxDepth - 1.0) * visibleDistance,
            futureDistance = maxOf(0.0, 1.0 - minDepth) * visibleDistance,
            lookBehindMs = lookBehindMs,
            lookAheadMs = lookAheadMs,
        )
    }
}
