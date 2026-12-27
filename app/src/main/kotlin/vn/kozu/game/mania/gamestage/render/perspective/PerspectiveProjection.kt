package vn.kozu.game.mania.gamestage.render.perspective

import kotlin.math.exp
import kotlin.math.expm1
import kotlin.math.ln
import kotlin.math.ln1p

internal class PerspectiveProjection(
    val centerX: Double,
    val farY: Double,
    val judgeY: Double,
    val nearWidth: Double,
    val farRatio: Double,
    maxWidthScale: Double = 4.0,
) {
    init {
        require(centerX.isFinite() && farY.isFinite() && judgeY.isFinite())
        require(judgeY > farY && (judgeY - farY).isFinite())
        require(nearWidth.isFinite() && nearWidth > 0.0)
        require(farRatio.isFinite() && farRatio > 0.0 && farRatio < 1.0)
        require(maxWidthScale.isFinite() && maxWidthScale > 1.0)
    }

    val farWidth: Double = nearWidth * farRatio
    val maximumProgress: Double = (1.0 - farRatio / maxWidthScale) / (1.0 - farRatio)

    init {
        require(farWidth.isFinite() && farWidth > 0.0 && maximumProgress.isFinite())
    }

    fun denominator(progress: Double): Double {
        require(progress.isFinite() && progress >= 0.0 && progress <= maximumProgress)
        val result = (1.0 - progress) + farRatio * progress
        require(result.isFinite() && result > 0.0)
        return result
    }

    fun width(progress: Double): Double {
        val result = farWidth / denominator(progress)
        require(result.isFinite() && result > 0.0)
        return result
    }

    fun x(laneFraction: Double, progress: Double): Double {
        require(laneFraction.isFinite() && laneFraction in 0.0..1.0)
        val result = centerX + (laneFraction - 0.5) * width(progress)
        require(result.isFinite())
        return result
    }

    fun y(progress: Double): Double {
        val depth = screenDepth(progress)
        val result = farY + (judgeY - farY) * depth
        require(result.isFinite())
        return result
    }

    fun screenDepth(progress: Double): Double = farRatio * progress / denominator(progress)

    fun progressAtScreenDepth(depth: Double, clipEnd: Double): Double {
        require(depth.isFinite() && clipEnd in 1.0..maximumProgress)
        val endDepth = screenDepth(clipEnd)
        val endDenominator = denominator(clipEnd)
        val result = when {
            depth < 0.0 -> depth / farRatio
            depth > endDepth -> clipEnd + (depth - endDepth) * endDenominator * endDenominator / farRatio
            else -> depth / (farRatio + (1.0 - farRatio) * depth)
        }
        require(result.isFinite())
        return result
    }

    fun screenDepthAtExtendedProgress(progress: Double, clipEnd: Double): Double {
        require(progress.isFinite() && clipEnd in 1.0..maximumProgress)
        val result = when {
            progress < 0.0 -> progress * farRatio
            progress > clipEnd -> {
                val d = denominator(clipEnd)
                screenDepth(clipEnd) + (progress - clipEnd) * farRatio / (d * d)
            }
            else -> screenDepth(progress)
        }
        require(result.isFinite())
        return result
    }

    fun acceleratedDepth(scrollProgress: Double, clipEnd: Double): Double {
        require(scrollProgress.isFinite())
        val endDepth = screenDepth(clipEnd)
        val endProgress = inverseAcceleration(endDepth)
        val result = when {
            scrollProgress < 0.0 -> scrollProgress * accelerationSlope(0.0)
            scrollProgress > endProgress ->
                endDepth + (scrollProgress - endProgress) * accelerationSlope(endProgress)
            else -> expm1(APPROACH_EXPONENT * scrollProgress) / APPROACH_RANGE
        }
        require(result.isFinite())
        return result
    }

    fun scrollProgressAtDepth(depth: Double, clipEnd: Double): Double {
        require(depth.isFinite())
        val endDepth = screenDepth(clipEnd)
        val endProgress = inverseAcceleration(endDepth)
        val result = when {
            depth < 0.0 -> depth / accelerationSlope(0.0)
            depth > endDepth -> endProgress + (depth - endDepth) / accelerationSlope(endProgress)
            else -> inverseAcceleration(depth)
        }
        require(result.isFinite())
        return result
    }

    private fun inverseAcceleration(depth: Double): Double =
        ln1p(depth * APPROACH_RANGE) / APPROACH_EXPONENT

    private fun accelerationSlope(progress: Double): Double =
        APPROACH_EXPONENT * exp(APPROACH_EXPONENT * progress) / APPROACH_RANGE

    fun progressAtY(y: Double): Double {
        require(y.isFinite())
        val depth = (y - farY) / (judgeY - farY)
        require(depth.isFinite() && depth >= 0.0)
        val result = depth / (farRatio + (1.0 - farRatio) * depth)
        require(result.isFinite() && result <= maximumProgress)
        return result
    }

    fun planeSpanAtJudge(height: Double): Double {
        require(height.isFinite() && height > 0.0)
        // Convert pixels using the projection derivative at the judgment line.
        val result = height / (judgeY - farY) * farRatio
        require(result.isFinite() && result > 0.0)
        return result
    }

    fun capSpanAtJudge(height: Double, maximumHeight: Double, pivot: Double, viewportHeight: Int): Double {
        require(maximumHeight.isFinite() && maximumHeight > 0.0 && pivot in 0.0..1.0 && viewportHeight > 0)
        var limit = maximumHeight
        if (pivot > 0.0) limit = minOf(limit, (judgeY - farY) / pivot)
        if (pivot < 1.0 && judgeY < viewportHeight) {
            limit = minOf(limit, (viewportHeight - judgeY) / (1.0 - pivot))
        }
        val top = maxOf(farY, judgeY - limit * pivot)
        val maxY = y(maximumProgress)
        val bottom = minOf(maxY, judgeY + limit * (1.0 - pivot))
        val topSpan = if (pivot > 0.0) (1.0 - progressAtY(top)) / pivot else Double.POSITIVE_INFINITY
        val bottomProgress = if (bottom >= maxY) maximumProgress else progressAtY(bottom)
        val bottomSpan = if (pivot < 1.0) (bottomProgress - 1.0) / (1.0 - pivot) else Double.POSITIVE_INFINITY
        return minOf(planeSpanAtJudge(height), topSpan, bottomSpan)
    }

    fun capProgressAtOffset(anchor: Double, offsetPixels: Double, clipEnd: Double): Double {
        require(offsetPixels.isFinite())
        val depth = screenDepthAtExtendedProgress(anchor, clipEnd) + offsetPixels / (judgeY - farY)
        return progressAtScreenDepth(depth, clipEnd)
    }

    fun capTopAtJudge(span: Double, pivot: Double): Double = judgeY - y(1.0 - span * pivot)

    fun capBottomAtJudge(span: Double, pivot: Double): Double = y(1.0 + span * (1.0 - pivot)) - judgeY

    fun laneFractionAt(x: Double, progress: Double): Double {
        require(x.isFinite())
        val result = 0.5 + (x - centerX) / width(progress)
        require(result.isFinite())
        return result
    }

    companion object {
        private val APPROACH_EXPONENT = 45.0 * ln(1.06)
        private val APPROACH_RANGE = expm1(APPROACH_EXPONENT)

        fun forViewport(width: Int, height: Int, keys: Int): PerspectiveProjection {
            require(width > 0 && height > 0 && keys in 1..20)
            val nearWidth = width * 0.84
            val layoutWidth = if (width > height && keys in 4..6) {
                nearWidth
            } else {
                minOf(if (width > height) nearWidth else width.toDouble(), height * 0.22 * keys)
            }
            val judgeY = height * 0.82
            val referenceWidth = minOf(layoutWidth, 2.0 * judgeY / kotlin.math.sqrt(3.0))
            val farWidth = referenceWidth * 0.125
            val farY = judgeY - referenceWidth * kotlin.math.sqrt(3.0) * 0.4375
            val farRatio = farWidth / nearWidth
            val bottomDepth = (height - farY) / (judgeY - farY)
            val bottomWidthScale = farRatio + (1.0 - farRatio) * bottomDepth
            return PerspectiveProjection(
                width / 2.0, farY, judgeY, nearWidth, farRatio, maxOf(4.0, bottomWidthScale * 1.01),
            )
        }

        fun progress(eventDistance: Double, displayDistance: Double, visibleDistance: Double): Double {
            require(eventDistance.isFinite() && displayDistance.isFinite())
            require(visibleDistance.isFinite() && visibleDistance > 0.0)
            val result = 1.0 - (eventDistance - displayDistance) / visibleDistance
            require(result.isFinite())
            return result
        }
    }
}
