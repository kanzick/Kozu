package vn.kozu.game.mania.gamestage.render

import vn.kozu.game.mania.gamestage.engine.JudgementEvent
import vn.kozu.game.mania.gamestage.engine.JudgementPart
import vn.kozu.game.mania.gamestage.scoring.Judgement

internal data class HitExplosion(val column: Int, val startMs: Double) {
    companion object {
        fun fromJudgement(event: JudgementEvent, timeMs: Double): HitExplosion? =
            if (event.part != JudgementPart.BODY && event.judgement != null && event.judgement != Judgement.MISS)
                HitExplosion(event.note.column, timeMs)
            else null
    }
}

internal object HitExplosionAnimation {
    const val DURATION_MS = 200.0

    fun alpha(elapsedMs: Double): Float =
        when {
            elapsedMs < 0.0 || elapsedMs >= DURATION_MS -> 0f
            elapsedMs < 80.0 -> (elapsedMs / 80.0).toFloat()
            else -> ((DURATION_MS - elapsedMs) / 120.0).toFloat()
        }

    fun frameIndex(elapsedMs: Double, frameCount: Int): Int {
        require(frameCount > 0)
        val frameLength = maxOf(1000.0 / 60.0, 170.0 / frameCount)
        return (elapsedMs.coerceAtLeast(0.0) / frameLength).toInt().coerceAtMost(frameCount - 1)
    }
}
