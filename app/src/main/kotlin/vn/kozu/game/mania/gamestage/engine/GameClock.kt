package vn.kozu.game.mania.gamestage.engine

import kotlin.math.abs

class AudioAnchor(
    val mediaTimeMs: Double,
    val systemNano: Long,
    val rate: Double = 1.0,
    val precise: Boolean = true,
) {
    fun mediaTimeAt(nano: Long): Double = mediaTimeMs + (nano - systemNano) / 1_000_000.0 * rate
}

class GameClock(
    private val rate: Double = 1.0,
    private val nanoSource: () -> Long = System::nanoTime,
) {
    private data class Segment(
        val nano: Long,
        val timeMs: Double,
        val rate: Double,
        val correctionMs: Double,
        val waiting: Boolean,
    ) {
        fun rawAt(at: Long): Double {
            val elapsedMs = (at - nano) / 1_000_000.0
            return timeMs + elapsedMs * rate +
                correctionMs * (elapsedMs / SLEW_DURATION_MS).coerceIn(0.0, 1.0)
        }

        fun timeAt(at: Long): Double {
            val value = rawAt(at)
            return if (waiting) value.coerceAtMost(0.0) else value
        }
    }

    init {
        require(rate.isFinite() && rate > 0.0)
    }

    private val segments = ArrayList<Segment>()
    private var pruned = false
    private var started = false
    private var paused = false
    private var audioLocked = false
    private var audioMode = true
    private var audioStartRequested = false
    private var resumeAwaitingAnchor = false
    private var epochNano = 0L

    val isAudioLocked: Boolean
        get() = audioLocked

    val isWaitingForAudio: Boolean
        get() = started && !paused && audioMode &&
            (resumeAwaitingAnchor || (!audioLocked && segments.last().rawAt(nanoSource()) > 0.0))

    fun start(startTimeMs: Double, withAudio: Boolean = true) {
        require(startTimeMs.isFinite())
        val nano = nanoSource()
        segments.clear()
        pruned = false
        started = true
        paused = false
        audioMode = withAudio
        audioLocked = false
        audioStartRequested = false
        resumeAwaitingAnchor = false
        epochNano = nano
        addSegment(Segment(nano, startTimeMs, rate, 0.0, withAudio))
    }

    fun timeAt(nano: Long): Double {
        if (!started) return 0.0
        if (pruned && nano < segments.first().nano) return Double.NaN
        var low = 0
        var high = segments.lastIndex
        while (low < high) {
            val middle = (low + high + 1) ushr 1
            if (segments[middle].nano <= nano) low = middle else high = middle - 1
        }
        return segments[low].timeAt(nano)
    }

    fun now(): Double = timeAt(nanoSource())

    fun shouldStartAudio(leadMs: Double = 0.0): Boolean {
        require(leadMs.isFinite() && leadMs >= 0.0)
        if (!started || paused || !audioMode || audioStartRequested) return false
        if (segments.last().rawAt(nanoSource()) < -leadMs) return false
        audioStartRequested = true
        return true
    }

    fun giveUpOnAudio() {
        if (!started || audioLocked) return
        val nano = nanoSource()
        val current = timeAt(nano)
        audioMode = false
        addSegment(Segment(nano, current, if (paused) 0.0 else rate, 0.0, false))
    }

    fun audioCompleted() {
        if (!started || !audioMode) return
        val nano = nanoSource()
        val current = timeAt(nano)
        audioMode = false
        resumeAwaitingAnchor = false
        addSegment(Segment(nano, current, if (paused) 0.0 else rate, 0.0, false))
    }

    fun pause() {
        if (!started || paused) return
        val nano = nanoSource()
        val current = timeAt(nano)
        paused = true
        addSegment(Segment(nano, current, 0.0, 0.0, false))
    }

    fun resume() = resume(waitForAudio = false)

    fun resume(waitForAudio: Boolean) {
        if (!started || !paused) return
        val nano = nanoSource()
        val current = timeAt(nano)
        paused = false
        epochNano = nano
        resumeAwaitingAnchor = waitForAudio && audioMode
        addSegment(
            Segment(nano, current, if (resumeAwaitingAnchor) 0.0 else rate, 0.0, audioMode && !audioLocked && !resumeAwaitingAnchor),
        )
    }

    fun onAudioAnchor(anchor: AudioAnchor): Boolean {
        if (!started || paused || !audioMode) return false
        val nano = nanoSource()
        if (!anchor.mediaTimeMs.isFinite() || anchor.mediaTimeMs < 0.0 ||
            !anchor.rate.isFinite() || anchor.rate <= 0.0 ||
            abs(anchor.rate - rate) > rate * MAX_RATE_ERROR ||
            anchor.systemNano < epochNano ||
            anchor.systemNano > nano + MAX_FUTURE_NANO ||
            nano - anchor.systemNano > MAX_ANCHOR_AGE_NANO
        ) return false
        val desired = anchor.mediaTimeAt(nano)
        if (!desired.isFinite()) return false
        val current = timeAt(nano)
        if (resumeAwaitingAnchor) {
            if (abs(desired - current) > MAX_RESUME_DRIFT_MS) return false
            resumeAwaitingAnchor = false
            audioLocked = true
            addSegment(Segment(nano, current, rate, 0.0, false))
            return true
        }
        if (!audioLocked) {
            audioLocked = true
            addSegment(Segment(nano, maxOf(current, desired), rate, 0.0, false))
            return true
        }
        val gain = if (anchor.precise) GAIN_PRECISE else GAIN_COARSE
        val limit = if (anchor.precise) MAX_STEP_PRECISE_MS else MAX_STEP_COARSE_MS
        val correction = ((desired - current) * gain).coerceIn(-limit, limit)
        addSegment(Segment(nano, current, rate, correction, false))
        return true
    }

    private fun addSegment(segment: Segment) {
        if (segments.isNotEmpty() && segment.nano == segments.last().nano) {
            segments[segments.lastIndex] = segment
        } else {
            require(segments.isEmpty() || segment.nano > segments.last().nano)
            segments.add(segment)
        }
        if (segments.size > MAX_SEGMENTS) {
            segments.removeAt(0)
            pruned = true
        }
    }

    companion object {
        private const val GAIN_PRECISE = 0.15
        private const val GAIN_COARSE = 0.03
        private const val MAX_STEP_PRECISE_MS = 1.5
        private const val MAX_STEP_COARSE_MS = 0.7
        private const val SLEW_DURATION_MS = 100.0
        private const val MAX_RATE_ERROR = 0.25
        private const val MAX_RESUME_DRIFT_MS = 250.0
        private const val MAX_ANCHOR_AGE_NANO = 1_000_000_000L
        private const val MAX_FUTURE_NANO = 20_000_000L
        private const val MAX_SEGMENTS = 256
    }
}
