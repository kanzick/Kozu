package vn.kozu.game.mania.gamestage.engine

import java.util.PriorityQueue

internal class InputScheduler(private val engine: JudgementEngine) {
    private data class Event(
        val column: Int,
        val timeMs: Double,
        val pressed: Boolean,
        val sequence: Long,
    )

    private val events = PriorityQueue(compareBy<Event> { it.timeMs }.thenBy { it.sequence })
    private var sequence = 0L
    private var watermark = Double.NEGATIVE_INFINITY
    private var acceptAtWatermark = false

    fun enqueue(column: Int, timeMs: Double, pressed: Boolean): Boolean {
        if (column !in engine.keyDown.indices || !timeMs.isFinite() ||
            timeMs < watermark || (timeMs == watermark && !acceptAtWatermark) ||
            events.size >= MAX_PENDING_EVENTS
        ) return false
        events.add(Event(column, timeMs, pressed, sequence++))
        return true
    }

    fun advance(timeMs: Double) {
        require(timeMs.isFinite())
        if (timeMs <= watermark) return
        while (events.peek()?.timeMs?.let { it <= timeMs } == true) {
            val event = events.remove()
            if (event.pressed) engine.press(event.column, event.timeMs)
            else engine.release(event.column, event.timeMs)
            if (!engine.acceptingInput) {
                events.clear()
                return
            }
        }
        engine.advance(timeMs)
        watermark = timeMs
        acceptAtWatermark = false
    }

    fun reset(timeMs: Double): Boolean {
        advance(timeMs)
        val discardedPendingInput = events.isNotEmpty()
        events.clear()
        acceptAtWatermark = true
        return engine.resetInput() || discardedPendingInput
    }

    private companion object {
        const val MAX_PENDING_EVENTS = 8192
    }
}
