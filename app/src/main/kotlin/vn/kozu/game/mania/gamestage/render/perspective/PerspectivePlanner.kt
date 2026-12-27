package vn.kozu.game.mania.gamestage.render.perspective

import vn.kozu.game.mania.gamestage.chart.ManiaChart

internal enum class PerspectiveComponent {
    FIELD,
    LANE,
    PRESSED_LANE,
    SEPARATOR,
    BARLINE,
    STAGE_BOTTOM,
    RECEPTOR,
    HOLD_BODY,
    HOLD_HEAD,
    HOLD_TAIL,
    TAP,
    JUDGE_LINE,
    STAGE_HINT,
}

/**
 * Semantic plane commands. Caps are unclipped anchors; their skin-dependent extents
 * must be clipped before projection by the geometry stage.
 */
internal class PerspectiveCommands(private val capacity: Int) {
    private val components = arrayOfNulls<PerspectiveComponent>(capacity)
    private val lanes = IntArray(capacity)
    private val noteIds = IntArray(capacity)
    private val start = DoubleArray(capacity)
    private val end = DoubleArray(capacity)
    private val sourceStart = DoubleArray(capacity)
    private val sourceEnd = DoubleArray(capacity)
    private val originalStart = DoubleArray(capacity)
    private val originalEnd = DoubleArray(capacity)
    private val broken = BooleanArray(capacity)
    private val held = BooleanArray(capacity)
    private val order = IntArray(capacity)
    private val scratch = IntArray(capacity)
    var count: Int = 0
        private set

    init {
        require(capacity > 0)
    }

    fun component(index: Int): PerspectiveComponent = components[slot(index)]!!
    fun lane(index: Int): Int = lanes[slot(index)]
    fun noteId(index: Int): Int = noteIds[slot(index)]
    fun startProgress(index: Int): Double = start[slot(index)]
    fun endProgress(index: Int): Double = end[slot(index)]
    fun sourceStart(index: Int): Double = sourceStart[slot(index)]
    fun sourceEnd(index: Int): Double = sourceEnd[slot(index)]
    fun originalStart(index: Int): Double = originalStart[slot(index)]
    fun originalEnd(index: Int): Double = originalEnd[slot(index)]
    fun isBroken(index: Int): Boolean = broken[slot(index)]
    fun isHeld(index: Int): Boolean = held[slot(index)]

    private fun slot(index: Int): Int {
        require(index in 0 until count)
        return order[index]
    }

    internal fun clear() { count = 0 }

    internal fun add(
        component: PerspectiveComponent,
        lane: Int,
        noteId: Int,
        start: Double,
        end: Double = start,
        sourceStart: Double = 0.0,
        sourceEnd: Double = 1.0,
        broken: Boolean = false,
        held: Boolean = false,
        originalStart: Double = start,
        originalEnd: Double = end,
    ) {
        check(count < capacity) { "Perspective command capacity exceeded ($capacity)" }
        val i = count++
        components[i] = component
        lanes[i] = lane
        noteIds[i] = noteId
        this.start[i] = start
        this.end[i] = end
        this.sourceStart[i] = sourceStart
        this.sourceEnd[i] = sourceEnd
        this.broken[i] = broken
        this.held[i] = held
        this.originalStart[i] = originalStart
        this.originalEnd[i] = originalEnd
        order[i] = i
    }

    internal fun sort() {
        var width = 1
        while (width < count) {
            var left = 0
            while (left < count) {
                val middle = minOf(left + width, count)
                val right = minOf(middle + width, count)
                var a = left
                var b = middle
                for (i in left until right) {
                    scratch[i] =
                        if (a < middle && (b >= right || compare(order[a], order[b]) <= 0)) order[a++]
                        else order[b++]
                }
                left = right
            }
            scratch.copyInto(order, endIndex = count)
            if (width > count / 2) break
            width *= 2
        }
    }

    private fun compare(a: Int, b: Int): Int {
        val layer = layer(components[a]!!).compareTo(layer(components[b]!!))
        if (layer != 0) return layer
        val depth = start[a].compareTo(start[b])
        if (depth != 0) return depth
        val note = noteIds[a].compareTo(noteIds[b])
        if (note != 0) return note
        val component = components[a]!!.ordinal.compareTo(components[b]!!.ordinal)
        if (component != 0) return component
        return lanes[a].compareTo(lanes[b])
    }

    private fun layer(component: PerspectiveComponent): Int = when (component) {
        PerspectiveComponent.FIELD -> 0
        PerspectiveComponent.LANE -> 1
        PerspectiveComponent.PRESSED_LANE -> 2
        PerspectiveComponent.SEPARATOR, PerspectiveComponent.BARLINE -> 3
        PerspectiveComponent.STAGE_BOTTOM -> 4
        PerspectiveComponent.RECEPTOR -> 4
        PerspectiveComponent.HOLD_BODY -> 5
        PerspectiveComponent.HOLD_HEAD, PerspectiveComponent.HOLD_TAIL, PerspectiveComponent.TAP -> 6
        PerspectiveComponent.JUDGE_LINE -> 7
        PerspectiveComponent.STAGE_HINT -> 8
    }
}

internal class PerspectivePlanner(
    private val chart: ManiaChart,
    private val projection: PerspectiveProjection,
    private val clipEnd: Double,
) {
    private val screenClipEnd = projection.screenDepth(clipEnd)
    private val scrollClipEnd = projection.scrollProgressAtDepth(screenClipEnd, clipEnd)
    init {
        require(clipEnd.isFinite() && clipEnd in 1.0..projection.maximumProgress)
    }

    fun plan(
        frame: PerspectiveFrameExchange.Frame,
        displayTimeMs: Double,
        visibleDistance: Double,
        commands: PerspectiveCommands,
    ) {
        commands.clear()
        var complete = false
        try {
            require(displayTimeMs.isFinite() && visibleDistance.isFinite() && visibleDistance > 0.0)
            require(frame.pressed.size == chart.keys && frame.starts.size == chart.keys + 1)
            require(frame.starts[0] == 0 && frame.starts.last() == frame.count)
            commands.add(PerspectiveComponent.FIELD, -1, -1, 0.0, clipEnd)
            for (lane in 0 until chart.keys) {
                require(frame.starts[lane] in 0..frame.count && frame.starts[lane] <= frame.starts[lane + 1])
                commands.add(PerspectiveComponent.LANE, lane, -1, 0.0, clipEnd)
                if (frame.pressed[lane]) {
                    commands.add(PerspectiveComponent.PRESSED_LANE, lane, -1, 0.0, clipEnd)
                }
                commands.add(PerspectiveComponent.RECEPTOR, lane, -1, 1.0, held = frame.pressed[lane])
            }
            for (boundary in 0..chart.keys) {
                commands.add(PerspectiveComponent.SEPARATOR, boundary, -1, 0.0, clipEnd)
            }
            commands.add(PerspectiveComponent.STAGE_BOTTOM, -1, -1, 1.0)
            val timeline = chart.scrollTimeline
            val firstBarTime = timeline.timeAtDistance(displayTimeMs, (1.0 - scrollClipEnd) * visibleDistance)
            val lastBarTime = timeline.timeAtDistance(displayTimeMs, visibleDistance)
            var bar = chart.barlineAtOrAfter(firstBarTime)
            while (bar < chart.barlineCount && chart.barlineTime(bar) <= lastBarTime) {
                val progress = progress(displayTimeMs, chart.barlineTime(bar), visibleDistance)
                if (progress in 0.0..clipEnd) {
                    commands.add(PerspectiveComponent.BARLINE, -1, bar, progress)
                }
                bar++
            }
            for (lane in 0 until chart.keys) {
                for (index in frame.starts[lane] until frame.starts[lane + 1]) {
                    val id = frame.ids[index]
                    require(id in chart.notes.indices && chart.notes[id].column == lane)
                    val note = chart.notes[id]
                    val headDepth = depth(displayTimeMs, note.timeMs.toDouble(), visibleDistance)
                    val head = projection.progressAtScreenDepth(headDepth, clipEnd)
                    if (!note.isHold) {
                        commands.add(PerspectiveComponent.TAP, lane, id, head)
                        continue
                    }
                    val tailDepth = depth(displayTimeMs, note.endTimeMs.toDouble(), visibleDistance)
                    val tail = projection.progressAtScreenDepth(tailDepth, clipEnd)
                    val holding = frame.holding[index]
                    val broken = frame.broken[index]
                    val visualHeadDepth = if (displayTimeMs >= note.timeMs) 1.0 else headDepth
                    val visualHead = if (visualHeadDepth == headDepth) head else 1.0
                    if (tail < visualHead) {
                        val fromDepth = maxOf(tailDepth, 0.0)
                        val toDepth = minOf(visualHeadDepth, screenClipEnd)
                        if (fromDepth < toDepth) {
                            commands.add(
                                PerspectiveComponent.HOLD_BODY, lane, id,
                                projection.progressAtScreenDepth(fromDepth, clipEnd),
                                projection.progressAtScreenDepth(toDepth, clipEnd),
                                broken = broken, held = holding,
                                originalStart = tailDepth, originalEnd = headDepth,
                            )
                        }
                    }
                    commands.add(PerspectiveComponent.HOLD_HEAD, lane, id, visualHead, broken = broken, held = holding)
                    commands.add(PerspectiveComponent.HOLD_TAIL, lane, id, tail, broken = broken, held = holding)
                }
            }
            commands.add(PerspectiveComponent.JUDGE_LINE, -1, -1, 1.0)
            commands.add(PerspectiveComponent.STAGE_HINT, -1, -1, 1.0)
            commands.sort()
            complete = true
        } finally {
            if (!complete) commands.clear()
        }
    }

    private fun progress(displayMs: Double, eventMs: Double, visibleDistance: Double): Double {
        return projection.progressAtScreenDepth(depth(displayMs, eventMs, visibleDistance), clipEnd)
    }

    private fun depth(displayMs: Double, eventMs: Double, visibleDistance: Double): Double =
        projection.acceleratedDepth(
            PerspectiveProjection.progress(
                chart.scrollTimeline.distanceBetween(displayMs, eventMs), 0.0, visibleDistance,
            ),
            clipEnd,
        )
}
