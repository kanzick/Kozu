package vn.kozu.game.mania.gamestage.scoring

import kotlin.math.max
import vn.kozu.game.mania.gamestage.chart.ManiaChart

class ManiaHealth(private val hpDrain: Double, val recoveryMultiplier: Double) {
    init {
        require(hpDrain.isFinite() && hpDrain in 0.0..10.0)
        require(recoveryMultiplier.isFinite() && recoveryMultiplier > 0.0)
    }

    var value: Double = 1.0
        private set

    fun apply(judgement: Judgement, holdPart: Boolean): Double {
        val amount =
            when (judgement) {
                Judgement.MISS -> -(hpDrain + 1.0) * if (holdPart) 0.00375 else 0.0075
                Judgement.MEH -> -(hpDrain + 1.0) * 0.0016
                Judgement.OK -> 0.0
                Judgement.GOOD -> (0.004 - hpDrain * 0.0004) * recoveryMultiplier
                Judgement.GREAT -> (0.005 - hpDrain * 0.0005) * recoveryMultiplier
                Judgement.PERFECT -> (0.0055 - hpDrain * 0.0005) * recoveryMultiplier
            }
        value = (value + amount).coerceIn(0.0, 1.0)
        return value
    }

    companion object {
        fun recoveryMultiplier(chart: ManiaChart, checkCancelled: () -> Unit = {}): Double {
            val hp = chart.hpDrain
            fun range(low: Double, middle: Double, high: Double): Double =
                if (hp <= 5.0) low + (middle - low) * hp / 5.0
                else middle + (high - middle) * (hp - 5.0) / 5.0

            val minimum = range(0.975, 0.8, 0.3)
            val minimumEnd = range(0.99, 0.9, 0.4)
            val requiredRecovery = range(0.04, 0.02, 0.0)
            val perfect = 0.0055 - hp * 0.0005
            val events = IntArray(chart.scoringParts)
            var eventIndex = 0
            for (note in chart.notes) {
                events[eventIndex++] = note.timeMs
                if (note.isHold) events[eventIndex++] = note.endTimeMs
            }
            events.sort()
            val breaks = ArrayList<Pair<Int, Int>>()
            for (period in chart.breaks.sortedBy { it.startMs }) {
                val previous = breaks.lastOrNull()
                if (previous != null && period.startMs <= previous.second) {
                    breaks[breaks.lastIndex] = previous.first to maxOf(previous.second, period.endMs)
                } else {
                    breaks.add(period.startMs to period.endMs)
                }
            }
            var drop = 0.00025
            var multiplier = 1.0
            repeat(MAX_SIMULATION_PASSES) {
                checkCancelled()
                var capped = 1.0
                var uncapped = 1.0
                var lastTime = events.first().toDouble()
                var breakIndex = 0
                var failed = false
                for ((index, event) in events.withIndex()) {
                    if (index % 4096 == 0) checkCancelled()
                    val time = event.toDouble()
                    while (breakIndex < breaks.size && breaks[breakIndex].second <= lastTime) {
                        breakIndex++
                    }
                    var activeTime = time - lastTime
                    var coveredUntil = lastTime
                    var i = breakIndex
                    while (i < breaks.size && breaks[i].first < time) {
                        val begin = max(coveredUntil, breaks[i].first.toDouble())
                        val end = minOf(time, breaks[i].second.toDouble())
                        if (end > begin) {
                            activeTime -= end - begin
                            coveredUntil = end
                        }
                        i++
                    }
                    val gap = drop * activeTime.coerceAtLeast(0.0)
                    capped = max(0.0, capped - gap)
                    uncapped = max(0.0, uncapped - gap)
                    lastTime = time
                    if (capped <= minimum) {
                        drop *= 0.8
                        failed = true
                        break
                    }
                    val gain = perfect * multiplier
                    capped = minOf(1.0, capped + gain)
                    uncapped += gain
                }
                if (!failed && capped < minimumEnd) {
                    drop *= 0.8
                    multiplier *= 1.1
                    failed = true
                }
                if (!failed && (uncapped - 1.0) / chart.notes.size < requiredRecovery) {
                    drop *= 0.8
                    multiplier *= 1.1
                    failed = true
                }
                if (!failed) return multiplier
            }
            error("Could not calculate Mania health recovery")
        }

        private const val MAX_SIMULATION_PASSES = 128
    }
}
