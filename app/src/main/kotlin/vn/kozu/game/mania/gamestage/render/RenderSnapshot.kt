package vn.kozu.game.mania.gamestage.render

import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.engine.JudgementEngine

internal data class RenderVisibilityWindow(
    val pastDistance: Double,
    val futureDistance: Double,
    val lookBehindMs: Double,
    val lookAheadMs: Double,
) {
    init {
        require(pastDistance.isFinite() && pastDistance >= 0.0 && futureDistance.isFinite() && futureDistance >= 0.0)
        require(lookBehindMs.isFinite() && lookBehindMs >= 0.0 && lookAheadMs.isFinite() && lookAheadMs >= 0.0)
    }
}

internal class RenderSnapshot internal constructor(noteCount: Int, keys: Int) {
    internal val ids = IntArray(noteCount)
    internal val states = IntArray(noteCount)
    internal val broken = BooleanArray(noteCount)
    internal val starts = IntArray(keys + 1)
    internal val pressed = BooleanArray(keys)
    internal var count = 0
    var timeMs: Double = 0.0
        internal set
    var combo: Int = 0
        internal set
    internal var holdLights: List<HoldLight> = emptyList()

    fun start(column: Int): Int = starts[column]
    fun end(column: Int): Int = starts[column + 1]
    fun noteId(index: Int): Int = ids[index]
    fun state(index: Int): Int = states[index]
    internal fun isHolding(index: Int): Boolean = states[index] == JudgementEngine.STATE_HOLDING
    fun isBroken(index: Int): Boolean = broken[index]
    fun isPressed(column: Int): Boolean = pressed[column]
}

internal class RenderSnapshotPublisher(private val chart: ManiaChart) {
    private class LaneIndex(chart: ManiaChart, val ids: IntArray) {
        val base = generateSequence(1) { it * 2 }.first { it >= ids.size }
        val maxEnd = IntArray(base * 2) { Int.MIN_VALUE }

        init {
            for (i in 1 until ids.size) {
                require(chart.notes[ids[i - 1]].timeMs <= chart.notes[ids[i]].timeMs) {
                    "Render lane notes must be ordered by time"
                }
            }
            for (i in ids.indices) maxEnd[base + i] = chart.notes[ids[i]].endTimeMs
            for (i in base - 1 downTo 1) maxEnd[i] = maxOf(maxEnd[i * 2], maxEnd[i * 2 + 1])
        }
    }

    private val lanes = Array(chart.keys) { LaneIndex(chart, chart.columns[it]) }
    private val buffers = Array(2) { RenderSnapshot(chart.notes.size, chart.keys) }
    private val holdLights = HoldLightTracker()
    private var next = 0

    fun capture(
        engine: JudgementEngine,
        timeMs: Double,
        travelMs: Double,
        combo: Int,
        visibility: RenderVisibilityWindow? = null,
    ): RenderSnapshot {
        require(timeMs.isFinite() && travelMs.isFinite() && travelMs > 0.0)
        val result = buffers[next]
        next = 1 - next
        result.count = 0
        result.timeMs = timeMs
        result.combo = combo
        val timeline = chart.scrollTimeline
        var minTime = minOf(
            timeline.timeAtDistance(timeMs, -maxOf(4.0 * travelMs, 1000.0)),
            timeMs - HOLD_STATE_SAFETY_MS,
        )
        var maxTime = timeline.timeAtDistance(timeMs, travelMs + 50.0)
        if (visibility != null) {
            val earliestDisplay = timeMs - visibility.lookBehindMs
            val latestDisplay = timeMs + visibility.lookAheadMs
            require(earliestDisplay.isFinite() && latestDisplay.isFinite())
            minTime = minOf(minTime, timeline.timeAtDistance(earliestDisplay, -visibility.pastDistance))
            maxTime = maxOf(maxTime, timeline.timeAtDistance(latestDisplay, visibility.futureDistance))
            require(minTime.isFinite() && maxTime.isFinite()) { "Visibility window exceeds the scroll timeline" }
        }
        for (column in lanes.indices) {
            result.starts[column] = result.count
            result.pressed[column] = engine.keyDown[column]
            val lane = lanes[column]
            collect(lane, 1, 0, lane.base, minTime, maxTime, engine, result)
        }
        result.starts[chart.keys] = result.count
        result.holdLights = holdLights.update(result, timeMs)
        return result
    }

    private fun collect(
        lane: LaneIndex,
        node: Int,
        start: Int,
        end: Int,
        minTime: Double,
        maxTime: Double,
        engine: JudgementEngine,
        snapshot: RenderSnapshot,
    ) {
        if (start >= lane.ids.size || lane.maxEnd[node] < minTime) return
        if (chart.notes[lane.ids[start]].timeMs > maxTime) return
        if (end - start == 1) {
            val id = lane.ids[start]
            val state = engine.state[id]
            if (state != JudgementEngine.STATE_DONE) {
                val slot = snapshot.count++
                snapshot.ids[slot] = id
                snapshot.states[slot] = state
                snapshot.broken[slot] = engine.broken[id]
            }
            return
        }
        val middle = (start + end) ushr 1
        collect(lane, node * 2, start, middle, minTime, maxTime, engine, snapshot)
        collect(lane, node * 2 + 1, middle, end, minTime, maxTime, engine, snapshot)
    }

    private companion object {
        // Covers visual/judgement offset differences and late hold resolution, even at high SV.
        const val HOLD_STATE_SAFETY_MS = 2000.0
    }
}
