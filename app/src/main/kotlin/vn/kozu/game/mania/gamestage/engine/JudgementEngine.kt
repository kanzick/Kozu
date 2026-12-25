package vn.kozu.game.mania.gamestage.engine

import java.util.PriorityQueue
import vn.kozu.game.mania.gamestage.chart.ChartNote
import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.scoring.HitWindows
import vn.kozu.game.mania.gamestage.scoring.Judgement
import vn.kozu.game.mania.gamestage.scoring.ScoreTracker

enum class HoldPhase {
    PENDING_HEAD,
    HEAD_MISSED,
    ACTIVE_HELD,
    ACTIVE_RELEASED_BROKEN,
    TAIL_RESOLVED,
    INTERRUPTED,
    DONE,
}

enum class JudgementPart { TAP, HEAD, TAIL, BODY }

enum class JudgementReason { INPUT, TIMEOUT, NOTE_LOCK, HOLD_BREAK }

data class JudgementEvent(
    val note: ChartNote,
    val part: JudgementPart,
    val judgement: Judgement?,
    val offsetMs: Double?,
    val eventTimeMs: Double,
    val comboDelta: Int,
    val reason: JudgementReason,
)

class JudgementEngine(
    private val chart: ManiaChart,
    private val tracker: ScoreTracker,
    private val listener: Listener,
    val windows: HitWindows = HitWindows(chart.overallDifficulty),
) {
    interface Listener {
        fun onJudgement(note: ChartNote, judgement: Judgement, errorMs: Double)

        fun onHit(note: ChartNote)

        fun onComboBreak(note: ChartNote) {}

        fun onJudgementEvent(event: JudgementEvent) {
            if (event.part == JudgementPart.BODY) onComboBreak(event.note)
            else onJudgement(event.note, requireNotNull(event.judgement), event.offsetMs ?: Double.NaN)
        }

        fun shouldContinue(): Boolean = true
    }

    private data class Deadline(val time: Double, val noteId: Int, val tail: Boolean)

    private val notes = chart.notes
    private val headJudged = BooleanArray(notes.size)
    private val headHit = BooleanArray(notes.size)
    private val tailJudged = BooleanArray(notes.size)
    private val bodyBroken = BooleanArray(notes.size)
    private val holdPhases = Array<HoldPhase?>(notes.size) {
        if (notes[it].isHold) HoldPhase.PENDING_HEAD else null
    }
    private val pointer = IntArray(chart.keys)
    private val deadlines =
        PriorityQueue(
            compareBy<Deadline> { it.time }
                .thenBy { it.tail }
                .thenBy { notes[it.noteId].column }
                .thenBy { it.noteId },
        )

    val state = IntArray(notes.size)
    val broken = BooleanArray(notes.size)
    val hit = BooleanArray(notes.size)
    val keyDown = BooleanArray(chart.keys)

    var resolved = 0
        private set

    val isFinished: Boolean
        get() = resolved == notes.size

    internal val acceptingInput: Boolean
        get() = listener.shouldContinue()

    fun holdPhase(noteId: Int): HoldPhase? = holdPhases[noteId]

    init {
        for (note in notes) {
            deadlines.add(Deadline(note.timeMs + windows.meh, note.id, false))
            if (note.isHold)
                deadlines.add(
                    Deadline(note.endTimeMs + windows.meh * RELEASE_LENIENCE, note.id, true),
                )
        }
    }

    fun press(column: Int, timeMs: Double) {
        if (column !in keyDown.indices || keyDown[column]) return
        advance(timeMs)
        if (!acceptingInput) return
        keyDown[column] = true
        val ids = chart.columns[column]

        var candidate = -1
        for (i in pointer[column] until ids.size) {
            val id = ids[i]
            val note = notes[id]
            if (note.timeMs - timeMs > windows.miss) break
            if (state[id] == STATE_DONE) continue
            if (candidate == -1 || note.timeMs <= timeMs) {
                candidate = id
            } else {
                break
            }
        }
        if (candidate == -1) return

        val note = notes[candidate]
        if (note.isHold && headJudged[candidate]) {
            if (
                timeMs <= note.endTimeMs + windows.meh &&
                    (holdPhases[candidate] == HoldPhase.HEAD_MISSED ||
                        holdPhases[candidate] == HoldPhase.ACTIVE_RELEASED_BROKEN)
            ) {
                holdPhases[candidate] = HoldPhase.ACTIVE_HELD
                state[candidate] = STATE_HOLDING
            }
            return
        }
        val error = timeMs - note.timeMs
        val judgement = windows.classify(error) ?: return

        for (i in pointer[column] until ids.size) {
            val id = ids[i]
            val previous = notes[id]
            if (previous.timeMs >= note.timeMs) break
            if (state[id] == STATE_DONE) continue
            if (previous.endTimeMs >= note.timeMs) break
            missCompletely(previous, timeMs)
            if (!acceptingInput) return
        }
        if (note.isHold) {
            holdPhases[candidate] = HoldPhase.ACTIVE_HELD
            state[candidate] = STATE_HOLDING
        }
        judgeHead(note, judgement, timeMs, JudgementReason.INPUT)
        if (judgement != Judgement.MISS && acceptingInput) listener.onHit(note)
    }

    fun release(column: Int, timeMs: Double) {
        if (column !in keyDown.indices || !keyDown[column]) return
        advance(timeMs)
        if (!acceptingInput) return
        keyDown[column] = false
        val ids = chart.columns[column]
        for (i in pointer[column] until ids.size) {
            val note = notes[ids[i]]
            if (holdPhases[note.id] != HoldPhase.ACTIVE_HELD || tailJudged[note.id]) continue
            holdPhases[note.id] = HoldPhase.ACTIVE_RELEASED_BROKEN
            state[note.id] = STATE_PENDING
            val error = timeMs - note.endTimeMs
            val result = windows.classify(error / RELEASE_LENIENCE)
            if (result == null) {
                breakBody(note, timeMs)
                continue
            }
            val capped =
                if (result != Judgement.MISS && (!headHit[note.id] || bodyBroken[note.id]))
                    Judgement.MEH
                else result
            judgeTail(note, capped, timeMs, JudgementReason.INPUT)
            if (!acceptingInput) return
            if (result == Judgement.MISS) breakBody(note, timeMs)
        }
    }

    fun advance(timeMs: Double) {
        while (true) {
            if (!acceptingInput) break
            val next = deadlines.peek() ?: break
            if (next.time >= timeMs) break
            val deadline = deadlines.remove()
            val note = notes[deadline.noteId]
            if (!deadline.tail && !headJudged[note.id]) {
                judgeHead(note, Judgement.MISS, deadline.time, JudgementReason.TIMEOUT)
            } else if (deadline.tail && !tailJudged[note.id]) {
                judgeTail(note, Judgement.MISS, deadline.time, JudgementReason.TIMEOUT)
                if (acceptingInput) breakBody(note, deadline.time)
            }
        }
    }

    fun finish() = advance(Double.POSITIVE_INFINITY)

    fun resetInput(): Boolean {
        var requiresRestart = false
        for (i in holdPhases.indices) {
            if (holdPhases[i] == HoldPhase.ACTIVE_HELD && !tailJudged[i]) {
                requiresRestart = true
                holdPhases[i] = HoldPhase.INTERRUPTED
                state[i] = STATE_PENDING
            }
        }
        keyDown.fill(false)
        return requiresRestart
    }

    private fun judgeHead(
        note: ChartNote,
        judgement: Judgement,
        timeMs: Double,
        reason: JudgementReason,
    ) {
        if (headJudged[note.id]) return
        headJudged[note.id] = true
        headHit[note.id] = judgement != Judgement.MISS
        hit[note.id] = headHit[note.id]
        if (note.isHold && !headHit[note.id]) {
            broken[note.id] = true
            if (holdPhases[note.id] != HoldPhase.ACTIVE_HELD) {
                holdPhases[note.id] = HoldPhase.HEAD_MISSED
            }
        }
        val oldCombo = tracker.combo
        tracker.apply(judgement)
        listener.onJudgementEvent(
            JudgementEvent(
                note, if (note.isHold) JudgementPart.HEAD else JudgementPart.TAP,
                judgement, if (reason == JudgementReason.INPUT) timeMs - note.timeMs else null,
                timeMs, tracker.combo - oldCombo, reason,
            ),
        )
        if (!note.isHold) finishNote(note)
    }

    private fun judgeTail(
        note: ChartNote,
        judgement: Judgement,
        timeMs: Double,
        reason: JudgementReason,
    ) {
        if (tailJudged[note.id]) return
        tailJudged[note.id] = true
        holdPhases[note.id] = HoldPhase.TAIL_RESOLVED
        val oldCombo = tracker.combo
        tracker.apply(judgement)
        listener.onJudgementEvent(
            JudgementEvent(
                note, JudgementPart.TAIL, judgement,
                if (reason == JudgementReason.INPUT) timeMs - note.endTimeMs else null,
                timeMs, tracker.combo - oldCombo, reason,
            ),
        )
        finishNote(note)
    }

    private fun breakBody(note: ChartNote, timeMs: Double) {
        if (bodyBroken[note.id]) return
        bodyBroken[note.id] = true
        broken[note.id] = true
        val oldCombo = tracker.combo
        tracker.breakCombo()
        listener.onJudgementEvent(
            JudgementEvent(
                note, JudgementPart.BODY, null, null, timeMs,
                tracker.combo - oldCombo, JudgementReason.HOLD_BREAK,
            ),
        )
    }

    private fun missCompletely(note: ChartNote, timeMs: Double) {
        if (!headJudged[note.id]) judgeHead(note, Judgement.MISS, timeMs, JudgementReason.NOTE_LOCK)
        if (!acceptingInput) return
        if (note.isHold && !tailJudged[note.id]) {
            judgeTail(note, Judgement.MISS, timeMs, JudgementReason.NOTE_LOCK)
            if (acceptingInput) breakBody(note, timeMs)
        }
    }

    private fun finishNote(note: ChartNote) {
        if (state[note.id] == STATE_DONE) return
        state[note.id] = STATE_DONE
        if (note.isHold) holdPhases[note.id] = HoldPhase.DONE
        resolved++
        val ids = chart.columns[note.column]
        while (pointer[note.column] < ids.size && state[ids[pointer[note.column]]] == STATE_DONE) {
            pointer[note.column]++
        }
    }

    companion object {
        const val STATE_PENDING = 0
        const val STATE_HOLDING = 1
        const val STATE_DONE = 2
        const val RELEASE_LENIENCE = 1.5
    }
}
