package vn.kozu.game.mania.gamestage.engine

import java.util.PriorityQueue
import vn.kozu.game.mania.gamestage.chart.ChartNote
import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.scoring.HitWindows
import vn.kozu.game.mania.gamestage.scoring.Judgement
import vn.kozu.game.mania.gamestage.scoring.ScoreTracker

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
    }

    private data class Deadline(val time: Double, val noteId: Int, val tail: Boolean)

    private val notes = chart.notes
    private val headJudged = BooleanArray(notes.size)
    private val headHit = BooleanArray(notes.size)
    private val tailJudged = BooleanArray(notes.size)
    private val bodyBroken = BooleanArray(notes.size)
    private val holding = BooleanArray(notes.size)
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
            if (timeMs <= note.endTimeMs + windows.meh) {
                holding[candidate] = true
                state[candidate] = STATE_HOLDING
            }
            return
        }
        val error = timeMs - note.timeMs
        val judgement = windows.classify(error) ?: return

        for (id in ids) {
            val previous = notes[id]
            if (previous.timeMs >= note.timeMs) break
            if (state[id] == STATE_DONE) continue
            if (previous.endTimeMs >= note.timeMs) break
            missCompletely(previous)
        }
        if (note.isHold) {
            holding[candidate] = true
            state[candidate] = STATE_HOLDING
        }
        judgeHead(note, judgement, error)
        if (judgement != Judgement.MISS) listener.onHit(note)
    }

    fun release(column: Int, timeMs: Double) {
        if (column !in keyDown.indices || !keyDown[column]) return
        advance(timeMs)
        keyDown[column] = false
        val ids = chart.columns[column]
        for (i in pointer[column] until ids.size) {
            val note = notes[ids[i]]
            if (!holding[note.id] || tailJudged[note.id]) continue
            holding[note.id] = false
            state[note.id] = STATE_PENDING
            val error = timeMs - note.endTimeMs
            val result = windows.classify(error / RELEASE_LENIENCE)
            if (result == null) {
                breakBody(note)
                continue
            }
            val capped =
                if (result != Judgement.MISS && (!headHit[note.id] || bodyBroken[note.id]))
                    Judgement.MEH
                else result
            judgeTail(note, capped, error)
            if (result == Judgement.MISS) breakBody(note)
        }
    }

    fun advance(timeMs: Double) {
        while (true) {
            val next = deadlines.peek() ?: break
            if (next.time >= timeMs) break
            val deadline = deadlines.remove()
            val note = notes[deadline.noteId]
            if (!deadline.tail && !headJudged[note.id]) {
                judgeHead(note, Judgement.MISS, deadline.time - note.timeMs)
            } else if (deadline.tail && !tailJudged[note.id]) {
                judgeTail(note, Judgement.MISS, deadline.time - note.endTimeMs)
                breakBody(note)
            }
        }
    }

    fun finish() = advance(Double.POSITIVE_INFINITY)

    private fun judgeHead(note: ChartNote, judgement: Judgement, error: Double) {
        if (headJudged[note.id]) return
        headJudged[note.id] = true
        headHit[note.id] = judgement != Judgement.MISS
        hit[note.id] = headHit[note.id]
        if (note.isHold && !headHit[note.id]) broken[note.id] = true
        tracker.apply(judgement)
        listener.onJudgement(note, judgement, error)
        if (!note.isHold) finishNote(note)
    }

    private fun judgeTail(note: ChartNote, judgement: Judgement, error: Double) {
        if (tailJudged[note.id]) return
        tailJudged[note.id] = true
        holding[note.id] = false
        tracker.apply(judgement)
        listener.onJudgement(note, judgement, error)
        finishNote(note)
    }

    private fun breakBody(note: ChartNote) {
        if (bodyBroken[note.id]) return
        bodyBroken[note.id] = true
        broken[note.id] = true
        tracker.breakCombo()
        listener.onComboBreak(note)
    }

    private fun missCompletely(note: ChartNote) {
        if (!headJudged[note.id]) judgeHead(note, Judgement.MISS, 0.0)
        if (note.isHold && !tailJudged[note.id]) {
            judgeTail(note, Judgement.MISS, 0.0)
            breakBody(note)
        }
    }

    private fun finishNote(note: ChartNote) {
        if (state[note.id] == STATE_DONE) return
        state[note.id] = STATE_DONE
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
