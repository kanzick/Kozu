package vn.kozu.game.mania.gamestage.scoring

import kotlin.math.abs
import kotlin.math.floor

enum class Judgement(val label: String, val baseScore: Int) {
    PERFECT("MAX", 305),
    GREAT("300", 300),
    GOOD("200", 200),
    OK("100", 100),
    MEH("50", 50),
    MISS("MISS", 0),
}

class HitWindows(overallDifficulty: Double, private val speedMultiplier: Double = 1.0) {
    init {
        require(overallDifficulty.isFinite())
        require(speedMultiplier.isFinite() && speedMultiplier > 0.0)
    }

    private val od = overallDifficulty.coerceIn(0.0, 10.0)

    val perfect = window(22.4, 19.4, 13.9)
    val great = window(64.0, 49.0, 34.0)
    val good = window(97.0, 82.0, 67.0)
    val ok = window(127.0, 112.0, 97.0)
    val meh = window(151.0, 136.0, 121.0)
    val miss = window(188.0, 173.0, 158.0)

    fun classify(errorMs: Double): Judgement? =
        when (abs(errorMs)) {
            in 0.0..perfect -> Judgement.PERFECT
            in 0.0..great -> Judgement.GREAT
            in 0.0..good -> Judgement.GOOD
            in 0.0..ok -> Judgement.OK
            in 0.0..meh -> Judgement.MEH
            in 0.0..miss -> Judgement.MISS
            else -> null
        }

    private fun window(low: Double, middle: Double, high: Double): Double {
        val value =
            if (od <= 5.0) low + (middle - low) * od / 5.0
            else middle + (high - middle) * (od - 5.0) / 5.0
        return floor(value * speedMultiplier) + 0.5
    }
}
