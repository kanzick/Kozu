package vn.kozu.game.mania.gamestage.scoring

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import vn.kozu.game.mania.gamestage.mods.GameMods

data class GameResult(
    val score: Long,
    val accuracy: Double,
    val rank: String,
    val trueCombo: Int,
    val maxCombo: Int,
    val totalNotes: Int,
    val perfect: Int,
    val great: Int,
    val good: Int,
    val ok: Int,
    val meh: Int,
    val miss: Int,
    val mods: GameMods = GameMods(),
    val rawScore: Long = score,
    val sessionId: String = "",
    val chartFingerprint: String = "",
    val keyCount: Int = 0,
    val playType: String = "",
) {
    val accuracyPercent: Double
        get() = accuracy * 100.0
    val achievedMaxCombo: Int
        get() = trueCombo
    val possibleCombo: Int
        get() = maxCombo
}

class ScoreTracker(val totalNotes: Int) {
    private val counts = IntArray(Judgement.entries.size)
    private val maximumComboScore: Double
    private var baseScore = 0L
    private var comboScore = 0.0

    var combo: Int = 0
        private set

    var maxCombo: Int = 0
        private set

    var judged: Int = 0
        private set

    init {
        require(totalNotes > 0) { "totalNotes must be > 0" }
        maximumComboScore = (1..totalNotes).sumOf { 300.0 * comboWeight(it) }
    }

    fun count(judgement: Judgement): Int = counts[judgement.ordinal]

    fun apply(judgement: Judgement) {
        check(judged < totalNotes) { "More judgements than chart scoring objects" }
        counts[judgement.ordinal]++
        judged++
        baseScore += judgement.baseScore
        combo = if (judgement == Judgement.MISS) 0 else combo + 1
        maxCombo = max(maxCombo, combo)
        val comboValue = if (judgement == Judgement.PERFECT) 300 else judgement.baseScore
        comboScore += comboValue * comboWeight(combo)
    }

    fun breakCombo() {
        combo = 0
    }

    val accuracy: Double
        get() = if (judged == 0) 1.0 else baseScore.toDouble() / (305.0 * judged)

    val score: Long
        get() {
            val accuracy = accuracy
            val total =
                150_000.0 * comboScore / maximumComboScore +
                    850_000.0 * accuracy.pow(2.0 + 2.0 * accuracy) * judged / totalNotes
            return Math.rint(total).toLong()
        }

    val rank: String
        get() {
            val accuracy = accuracy
            val hasImperfect =
                count(Judgement.GOOD) +
                    count(Judgement.OK) +
                    count(Judgement.MEH) +
                    count(Judgement.MISS) > 0
            return when {
                accuracy == 1.0 -> "SS"
                accuracy >= 0.95 -> if (hasImperfect) "S" else "SS"
                accuracy >= 0.90 -> "A"
                accuracy >= 0.80 -> "B"
                accuracy >= 0.70 -> "C"
                else -> "D"
            }
        }

    fun result(): GameResult =
        GameResult(
            score = score,
            accuracy = accuracy,
            rank = rank,
            trueCombo = maxCombo,
            maxCombo = totalNotes,
            totalNotes = totalNotes,
            perfect = count(Judgement.PERFECT),
            great = count(Judgement.GREAT),
            good = count(Judgement.GOOD),
            ok = count(Judgement.OK),
            meh = count(Judgement.MEH),
            miss = count(Judgement.MISS),
        )

    private fun comboWeight(value: Int): Double =
        if (value <= 0) 0.5 else min(max(0.5, ln(value.toDouble()) / ln(4.0)), ln(400.0) / ln(4.0))
}
