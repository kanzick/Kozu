package vn.kozu.game.mania.gamestage.render

internal data class HoldLight(
    val column: Int,
    val animationStartMs: Double,
    val fadeStartMs: Double,
    val fadeStartAlpha: Float,
    val holding: Boolean,
) {
    fun alpha(timeMs: Double): Float {
        val elapsed = (timeMs - fadeStartMs).coerceAtLeast(0.0)
        return if (holding) {
            (fadeStartAlpha + (1f - fadeStartAlpha) * (elapsed / 80.0).coerceAtMost(1.0)).toFloat()
        } else {
            (fadeStartAlpha * (1.0 - (elapsed / 120.0).coerceAtMost(1.0))).toFloat()
        }
    }

    fun frameIndex(timeMs: Double, frameCount: Int): Int {
        require(frameCount > 0)
        val duration = maxOf(1000.0 / 60.0, 170.0 / frameCount)
        val elapsed = (timeMs - animationStartMs).coerceAtLeast(0.0)
        return ((elapsed % (duration * frameCount)) / duration).toInt().coerceAtMost(frameCount - 1)
    }
}

internal class HoldLightTracker {
    private val lights = mutableMapOf<Int, HoldLight>()

    fun update(snapshot: RenderSnapshot, timeMs: Double): List<HoldLight> {
        val holding = mutableSetOf<Int>()
        for (column in 0 until snapshot.starts.size - 1) {
            for (index in snapshot.start(column) until snapshot.end(column)) {
                if (!snapshot.isHolding(index)) continue
                val id = snapshot.noteId(index)
                holding.add(id)
                val previous = lights[id]
                if (previous == null || !previous.holding) {
                    lights[id] = HoldLight(column, timeMs, timeMs, previous?.alpha(timeMs) ?: 0f, true)
                }
            }
        }
        val iterator = lights.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val light = entry.value
            if (light.holding && entry.key !in holding) {
                entry.setValue(light.copy(fadeStartMs = timeMs, fadeStartAlpha = light.alpha(timeMs), holding = false))
            } else if (!light.holding && light.alpha(timeMs) <= 0f) {
                iterator.remove()
            }
        }
        return lights.values.toList()
    }
}
