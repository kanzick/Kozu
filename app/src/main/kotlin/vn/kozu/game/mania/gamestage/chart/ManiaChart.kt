package vn.kozu.game.mania.gamestage.chart

import kotlin.math.ceil
import kotlin.math.round

class NoteSample(
    val normalSet: Int,
    val additionSet: Int,
    val index: Int,
    val volume: Int,
    val hitSound: Int,
    val customFile: String?,
) {
    fun sampleNames(): List<String> {
        val out = ArrayList<String>(3)
        val suffix = if (index > 1) index.toString() else ""
        val custom = customFile?.takeIf { it.isNotBlank() }
        if (hitSound == 0 || (hitSound and 1) != 0) {
            out += custom ?: "${setName(normalSet)}-hitnormal$suffix"
        } else if (custom != null) {
            out += custom
        }
        if ((hitSound and 2) != 0) out += "${setName(additionSet)}-hitwhistle$suffix"
        if ((hitSound and 4) != 0) out += "${setName(additionSet)}-hitfinish$suffix"
        if ((hitSound and 8) != 0) out += "${setName(additionSet)}-hitclap$suffix"
        return out
    }

    private fun setName(set: Int) =
        when (set) {
            2 -> "soft"
            3 -> "drum"
            else -> "normal"
        }
}

class ChartNote(
    val id: Int,
    val column: Int,
    val timeMs: Int,
    val endTimeMs: Int,
    val sample: NoteSample,
) {
    val isHold: Boolean
        get() = endTimeMs > timeMs
}

data class ChartBreak(val startMs: Int, val endMs: Int)

data class ChartTimingPoint(
    val time: Double,
    val beatLength: Double,
    val meter: Int,
    val sampleSet: Int,
    val sampleIndex: Int,
    val volume: Int,
    val uninherited: Boolean,
    val effects: Int,
)

class ScrollTimeline @JvmOverloads constructor(
    points: List<ChartTimingPoint>,
    lastObjectTime: Double = Double.POSITIVE_INFINITY,
) {
    private val groups = points.filter { it.time <= lastObjectTime }.groupBy { it.time }
    private val times = DoubleArray(groups.size)
    private val distances = DoubleArray(groups.size)
    private val velocities = DoubleArray(groups.size)

    init {
        val reds = points.filter { it.uninherited }.distinctBy { it.time }
        val durations = linkedMapOf<Double, Double>()
        reds.forEachIndexed { index, point ->
            val length = point.beatLength.coerceIn(6.0, 60000.0)
            val key = round(length * 1000.0) / 1000.0
            val start = if (index == 0) 0.0 else point.time
            val end = reds.getOrNull(index + 1)?.time ?: lastObjectTime
            val duration = if (point.time > lastObjectTime || !end.isFinite()) 0.0 else end - start
            durations[key] = (durations[key] ?: 0.0) + duration
        }
        val base = if (reds.isEmpty()) 1000.0 else {
            val common = durations.maxByOrNull { it.value }?.key ?: 1000.0
            common.coerceIn(
                reds.minOf { it.beatLength.coerceIn(6.0, 60000.0) },
                reds.maxOf { it.beatLength.coerceIn(6.0, 60000.0) },
            )
        }
        var beatLength = 1000.0
        var effect = 1.0
        var velocity = 1.0
        var distance = 0.0
        var previousTime = 0.0
        groups.entries.forEachIndexed { index, (time, sameTime) ->
            require(time.isFinite() && sameTime.all { it.beatLength.isFinite() })
            require(index == 0 || time >= previousTime)
            if (index > 0) distance += (time - previousTime) * velocity
            val red = sameTime.firstOrNull { it.uninherited }
            if (red != null) beatLength = red.beatLength.coerceIn(6.0, 60000.0)
            val green = sameTime.lastOrNull { !it.uninherited }
            effect = when {
                green != null -> {
                    require(green.beatLength < 0.0)
                    (-100.0 / green.beatLength).coerceIn(0.01, 10.0)
                }
                red != null -> 1.0
                else -> effect
            }
            velocity = effect * base / beatLength
            times[index] = time
            distances[index] = distance
            velocities[index] = velocity
            previousTime = time
        }
    }

    fun distanceBetween(fromMs: Double, toMs: Double): Double = position(toMs) - position(fromMs)

    fun timeAtDistance(fromMs: Double, distance: Double): Double {
        val target = position(fromMs) + distance
        if (times.isEmpty()) return target
        var low = 0
        var high = distances.lastIndex
        var index = -1
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (distances[middle] <= target) {
                index = middle
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return if (index < 0) times[0] + target / velocities[0]
        else times[index] + (target - distances[index]) / velocities[index]
    }

    private fun position(time: Double): Double {
        var low = 0
        var high = times.lastIndex
        var index = -1
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (times[middle] <= time) {
                index = middle
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return if (index < 0) {
            if (times.isEmpty()) time else (time - times[0]) * velocities[0]
        } else {
            distances[index] + (time - times[index]) * velocities[index]
        }
    }
}

class ManiaChart(
    val keys: Int,
    val overallDifficulty: Double,
    val hpDrain: Double,
    val audioFilename: String,
    val audioLeadInMs: Int,
    val bpm: Double,
    notes: List<ChartNote>,
    val breaks: List<ChartBreak> = emptyList(),
    timingPoints: List<ChartTimingPoint> = emptyList(),
    val fingerprint: String = "",
) {
    val notes: List<ChartNote> = notes.toList()
    val timingPoints: List<ChartTimingPoint> = timingPoints.toList()
    val scrollTimeline: ScrollTimeline
    val columns: Array<IntArray>

    val lastEventTimeMs: Int

    val holdCount: Int
    val scoringParts: Int
    private val barlines: DoubleArray
    val barlineCount: Int
        get() = barlines.size

    fun barlineTime(index: Int): Double = barlines[index]

    fun barlineAtOrAfter(timeMs: Double): Int {
        var low = 0
        var high = barlines.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (barlines[middle] < timeMs) low = middle + 1 else high = middle
        }
        return low
    }

    val totalNotes: Int
        get() = notes.size

    init {
        val lists = Array(keys) { ArrayList<Int>() }
        var last = 0
        var holds = 0
        for (n in notes) {
            lists[n.column].add(n.id)
            if (n.endTimeMs > last) last = n.endTimeMs
            if (n.isHold) holds++
        }
        columns = Array(keys) { lists[it].toIntArray() }
        lastEventTimeMs = last
        scrollTimeline = ScrollTimeline(this.timingPoints, last.toDouble())
        holdCount = holds
        scoringParts = Math.addExact(notes.size, holds)
        val start = minOf(-2000.0 - audioLeadInMs.coerceAtLeast(0), notes.minOfOrNull { it.timeMs.toDouble() } ?: 0.0)
        val redPoints = this.timingPoints.filter { it.uninherited }
        val bars = ArrayList<Double>()
        for (i in redPoints.indices) {
            val point = redPoints[i]
            val interval = point.beatLength * point.meter
            if (!interval.isFinite() || interval <= 0.0)
                throw ChartParseException("Invalid barline interval")
            val end = redPoints.getOrNull(i + 1)?.time ?: Double.POSITIVE_INFINITY
            var measure = ceil((start - point.time) / interval).coerceAtLeast(0.0)
            var time = point.time + measure * interval
            while (time <= last && time < end) {
                if (bars.size >= MAX_BARLINES) throw ChartParseException("Too many timing barlines")
                bars.add(time)
                measure += 1.0
                val next = point.time + measure * interval
                if (next <= time) throw ChartParseException("Invalid barline spacing")
                time = next
            }
        }
        barlines = bars.toDoubleArray()
    }

    private companion object {
        const val MAX_BARLINES = 100_000
    }
}
