package vn.kozu.game.mania.gamestage.engine

import kotlin.math.max
import kotlin.math.roundToLong
import java.util.UUID
import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.mods.GameMod
import vn.kozu.game.mania.gamestage.mods.GameMods
import vn.kozu.game.mania.gamestage.scoring.GameResult
import vn.kozu.game.mania.gamestage.scoring.HitWindows
import vn.kozu.game.mania.gamestage.scoring.ScoreTracker
import vn.kozu.game.mania.gamestage.settings.GameSettings

class GameCore(
    val chart: ManiaChart,
    val settings: GameSettings,
    nanoSource: () -> Long = System::nanoTime,
    listener: JudgementEngine.Listener,
    val mods: GameMods = GameMods(),
) {
    val clock = GameClock(mods.rate, nanoSource)
    val tracker = ScoreTracker(chart.scoringParts)
    val engine =
        JudgementEngine(chart, tracker, listener, HitWindows(chart.overallDifficulty, mods.rate))
    private val inputScheduler = InputScheduler(engine)
    private val sessionId = UUID.randomUUID().toString()

    val travelMs: Double = NoteScroll.travelTimeMs(settings.speed) * mods.rate

    val prerollMs: Double = (max(chart.audioLeadInMs, 0) + BASE_PREROLL_MS).toDouble()

    private val nodeOffsetMs = settings.nodeOffsetMs.toDouble()
    private val visualOffsetMs = settings.visualOffsetMs.toDouble()
    private val judgmentOffsetMs = settings.judgmentOffsetMs.toDouble()

    fun begin(withAudio: Boolean = true) = clock.start(-prerollMs, withAudio)

    fun chartTimeNow(): Double = clock.now() - nodeOffsetMs - visualOffsetMs

    fun chartTimeAt(nano: Long): Double = clock.timeAt(nano) - nodeOffsetMs - visualOffsetMs

    fun judgmentTimeAt(nano: Long): Double = clock.timeAt(nano) - nodeOffsetMs - judgmentOffsetMs

    fun frame(): Double {
        val judgmentTime = clock.now() - nodeOffsetMs - judgmentOffsetMs
        inputScheduler.advance(judgmentTime - EVENT_GRACE_MS * mods.rate)
        return chartTimeNow()
    }

    fun press(
        column: Int,
        eventNano: Long,
    ): Boolean = inputScheduler.enqueue(column, judgmentTimeAt(eventNano), true)

    fun release(
        column: Int,
        eventNano: Long,
    ): Boolean = inputScheduler.enqueue(column, judgmentTimeAt(eventNano), false)

    fun resetInput(eventNano: Long): Boolean =
        inputScheduler.reset(judgmentTimeAt(eventNano))

    fun isFinished(chartTimeMs: Double = clock.now() - nodeOffsetMs - judgmentOffsetMs): Boolean {
        return engine.isFinished && chartTimeMs > chart.lastEventTimeMs + END_HOLD_MS
    }

    fun result(): GameResult {
        check(engine.isFinished) { "Cannot produce a completed result before all notes are judged" }
        val result = tracker.result()
        val rank =
            if (GameMod.HD in mods.enabled || GameMod.FL in mods.enabled) {
                when (result.rank) {
                    "SS" -> "SSH"
                    "S" -> "SH"
                    else -> result.rank
                }
            } else result.rank
        return result.copy(
            score = (result.score * mods.scoreMultiplier).roundToLong(),
            rank = rank,
            mods = mods,
            rawScore = result.score,
            sessionId = sessionId,
            chartFingerprint = chart.fingerprint,
            keyCount = chart.keys,
        )
    }

    companion object {
        const val BASE_PREROLL_MS = 2000
        const val EVENT_GRACE_MS = 50.0
        const val END_HOLD_MS = 800.0
    }
}
