package vn.kozu.game.mania.gamestage.scoring

import kotlin.math.max
import kotlin.math.min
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
        fun recoveryMultiplier(chart: ManiaChart): Double {
            val hp = chart.hpDrain
            fun range(low: Double, middle: Double, high: Double): Double =
                if (hp <= 5.0) low + (middle - low) * hp / 5.0
                else middle + (high - middle) * (hp - 5.0) / 5.0

            val minimum = range(0.975, 0.8, 0.3)
            val minimumEnd = range(0.99, 0.9, 0.4)
            val requiredRecovery = range(0.04, 0.02, 0.0)
            val perfect = 0.0055 - hp * 0.0005
            var drop = 0.00025
            var multiplier = 1.0
            repeat(10_000) {
                var capped = 1.0
                var uncapped = 1.0
                var lastTime = chart.notes.first().timeMs.toDouble()
                var breakIndex = 0
                var failed = false
                for (note in chart.notes) {
                    while (
                        breakIndex < chart.breaks.size &&
                            chart.breaks[breakIndex].endMs <= note.timeMs
                    ) {
                        lastTime = note.timeMs.toDouble()
                        breakIndex++
                    }
                    val gap = drop * (note.timeMs - lastTime)
                    capped = max(0.0, capped - gap)
                    uncapped = max(0.0, uncapped - gap)
                    lastTime = note.endTimeMs.toDouble()
                    if (capped <= minimum) {
                        drop *= 0.96
                        failed = true
                        break
                    }
                    val duration = drop * (note.endTimeMs - note.timeMs)
                    val overkill = max(0.0, duration - capped)
                    capped = max(0.0, capped - duration)
                    uncapped = max(0.0, uncapped - duration)
                    val gain = perfect * multiplier
                    if (note.isHold) {
                        capped = min(1.0, capped + gain * 2)
                        uncapped += gain * 2
                    }
                    if (overkill > 0.0 && capped - overkill <= minimum) {
                        drop *= 0.96
                        failed = true
                        break
                    }
                    if (!note.isHold) {
                        capped = min(1.0, capped + gain)
                        uncapped += gain
                    }
                }
                if (!failed && capped < minimumEnd) {
                    drop *= 0.94
                    multiplier *= 1.01
                    failed = true
                }
                if (!failed && (uncapped - 1.0) / chart.notes.size < requiredRecovery) {
                    drop *= 0.96
                    multiplier *= 1.01
                    failed = true
                }
                if (!failed) return multiplier
            }
            error("Could not calculate Mania health recovery")
        }
    }
}
