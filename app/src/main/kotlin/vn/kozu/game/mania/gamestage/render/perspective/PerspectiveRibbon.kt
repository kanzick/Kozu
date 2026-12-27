package vn.kozu.game.mania.gamestage.render.perspective

import kotlin.math.floor

/**
 * Splits only the visible interval, while anchoring texture repetition to the
 * original tail. Returned UV fractions are local to the atlas region.
 */
internal object PerspectiveRibbon {
    inline fun tiles(
        originalStart: Double,
        visibleStart: Double,
        visibleEnd: Double,
        tileLength: Double,
        maxTiles: Int,
        emit: (Double, Double, Double, Double) -> Unit,
    ) {
        require(originalStart.isFinite() && visibleStart.isFinite() && visibleEnd.isFinite())
        require(visibleStart >= originalStart && visibleStart < visibleEnd)
        require(tileLength.isFinite() && tileLength > 0.0 && maxTiles > 0)
        val offset = visibleStart - originalStart
        val visibleLength = visibleEnd - visibleStart
        require(offset.isFinite() && visibleLength.isFinite())
        val cycles = floor(offset / tileLength)
        require(cycles.isFinite() && cycles < 4503599627370496.0) { "Ribbon tile phase exceeds precision limit" }
        var phase = offset - cycles * tileLength
        if (phase < 0.0) phase = 0.0
        if (phase >= tileLength) phase = 0.0
        val initialPhase = phase
        var position = visibleStart
        var count = 0
        while (position < visibleEnd) {
            val end = minOf(position + tileLength - phase, visibleEnd)
            check(end > position) { "Ribbon tile is smaller than floating point precision" }
            count++
            require(count <= maxTiles) { "Visible ribbon exceeds tile capacity" }
            position = end
            phase = 0.0
        }
        position = visibleStart
        phase = initialPhase
        while (position < visibleEnd) {
            val remaining = tileLength - phase
            val end = minOf(position + remaining, visibleEnd)
            check(end > position) { "Ribbon tile is smaller than floating point precision" }
            emit(position, end, (phase / tileLength).coerceIn(0.0, 1.0), ((phase + end - position) / tileLength).coerceIn(0.0, 1.0))
            position = end
            phase = 0.0
        }
    }

    inline fun slices(
        start: Double,
        end: Double,
        leftWidth: Double,
        rightWidth: Double,
        leftUvEnd: Double,
        rightUvStart: Double,
        emit: (Double, Double, Double, Double) -> Unit,
    ) {
        require(start.isFinite() && end.isFinite() && start < end)
        require(leftWidth.isFinite() && rightWidth.isFinite() && leftWidth >= 0.0 && rightWidth >= 0.0)
        require(leftUvEnd in 0.0..1.0 && rightUvStart in leftUvEnd..1.0)
        require((leftWidth == 0.0) == (leftUvEnd == 0.0))
        require((rightWidth == 0.0) == (rightUvStart == 1.0))
        val width = end - start
        val borders = leftWidth + rightWidth
        require(width.isFinite() && borders.isFinite())
        val scale = if (borders > width) width / borders else 1.0
        val leftEnd = minOf(end, start + leftWidth * scale)
        val rightStart = maxOf(leftEnd, minOf(end, end - rightWidth * scale))
        if (leftEnd > start && leftUvEnd > 0.0) emit(start, leftEnd, 0.0, leftUvEnd)
        if (rightStart > leftEnd) emit(leftEnd, rightStart, leftUvEnd, rightUvStart)
        if (end > rightStart && rightUvStart < 1.0) emit(rightStart, end, rightUvStart, 1.0)
    }
}
