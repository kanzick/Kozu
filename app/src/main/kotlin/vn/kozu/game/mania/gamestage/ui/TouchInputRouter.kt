package vn.kozu.game.mania.gamestage.ui

internal class TouchInputRouter(
    private val keys: Int,
    private val left: Float,
    private val columnWidth: Float,
    private val top: Float,
    private val bottom: Float,
) {
    private val pointers = HashMap<Long, Int>()
    private val activePointersByColumn = IntArray(keys)
    val hasPointers: Boolean
        get() = pointers.isNotEmpty()

    data class Changes(
        val pressed: IntArray = intArrayOf(),
        val released: IntArray = intArrayOf(),
    )

    fun press(
        pointerId: Long,
        x: Float,
        y: Float,
    ): Changes? {
        if (pointerId in pointers || pointers.size >= MAX_SIMULTANEOUS_TOUCHES) return null

        val column = columnAt(x, y)
        pointers[pointerId] = column
        return Changes(
            pressed =
                if (column >= 0 && activePointersByColumn[column]++ == 0) intArrayOf(column)
                else intArrayOf(),
        )
    }

    fun move(
        pointerId: Long,
        x: Float,
        y: Float,
    ): Changes = moveAll(longArrayOf(pointerId), floatArrayOf(x), floatArrayOf(y))

    fun moveAll(pointerIds: LongArray, xs: FloatArray, ys: FloatArray): Changes {
        require(pointerIds.size == xs.size && xs.size == ys.size)
        val previousCounts = activePointersByColumn.copyOf()
        for (i in pointerIds.indices) {
            val previous = pointers[pointerIds[i]] ?: continue
            val current = columnAt(xs[i], ys[i])
            if (previous == current) continue
            if (previous >= 0) activePointersByColumn[previous]--
            if (current >= 0) activePointersByColumn[current]++
            pointers[pointerIds[i]] = current
        }
        return Changes(
            pressed = activePointersByColumn.indices.filter {
                previousCounts[it] == 0 && activePointersByColumn[it] > 0
            }.toIntArray(),
            released = activePointersByColumn.indices.filter {
                previousCounts[it] > 0 && activePointersByColumn[it] == 0
            }.toIntArray(),
        )
    }

    fun release(pointerId: Long): Changes {
        val column = pointers.remove(pointerId) ?: return Changes()
        return Changes(
            released =
                if (column >= 0 && --activePointersByColumn[column] == 0) intArrayOf(column)
                else intArrayOf(),
        )
    }

    fun releaseAll(): Changes {
        val released = BooleanArray(keys)
        pointers.keys.toList().forEach { pointerId ->
            release(pointerId).released.forEach { column -> released[column] = true }
        }
        return Changes(released = released.indices.filter { released[it] }.toIntArray())
    }

    private fun columnAt(x: Float, y: Float): Int {
        if (!x.isFinite() || !y.isFinite() || !left.isFinite() || !columnWidth.isFinite() ||
            !top.isFinite() || !bottom.isFinite() || columnWidth <= 0f || bottom <= top ||
            y < top || y >= bottom || x < left || x >= left + keys * columnWidth
        ) return -1
        return ((x - left) / columnWidth).toInt().coerceIn(0, keys - 1)
    }

    companion object {
        const val MAX_SIMULTANEOUS_TOUCHES = 32
    }
}
