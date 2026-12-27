package vn.kozu.game.mania.gamestage.playtype

internal class HoldInterval {
    var start: Float = 0f
        private set
    var end: Float = 0f
        private set
    var sourceStart: Float = 0f
        private set
    var sourceEnd: Float = 0f
        private set

    fun clip(from: Float, to: Float, visibleFrom: Float, visibleTo: Float): Boolean {
        if (to <= from || visibleTo <= visibleFrom) return false
        start = maxOf(from, visibleFrom)
        end = minOf(to, visibleTo)
        if (end <= start) return false
        sourceStart = (start - from) / (to - from)
        sourceEnd = (end - from) / (to - from)
        return true
    }
}

internal fun pinHoldHead(holding: Boolean, broken: Boolean, head: Float, judge: Float): Boolean =
    holding && !broken && head >= judge

internal fun holdBodySource(
    fraction: Float,
    bodyLength: Float,
    imageWidth: Int,
    imageHeight: Int,
    noteWidth: Float,
    stretch: Boolean,
): Float =
    if (stretch) fraction * imageHeight
    else fraction * bodyLength * imageWidth / noteWidth
