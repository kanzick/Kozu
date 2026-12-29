package vn.kozu.game.mania.gamestage.render.perspective

import vn.kozu.game.mania.gamestage.render.RenderSnapshot
import vn.kozu.game.mania.gamestage.render.HitExplosion
import vn.kozu.game.mania.gamestage.render.HoldLight

internal data class PerspectiveEpoch(
    val sessionId: String,
    val layout: Long,
    val skin: Long,
    val clock: Long,
    val context: Long,
)

internal class PerspectiveFrameExchange(noteCapacity: Int, private val keys: Int) {
    internal class Frame(noteCapacity: Int, keys: Int) {
        val ids = IntArray(noteCapacity)
        val states = IntArray(noteCapacity)
        val holding = BooleanArray(noteCapacity)
        val broken = BooleanArray(noteCapacity)
        val starts = IntArray(keys + 1)
        val pressed = BooleanArray(keys)
        var count = 0
            private set
        var timeMs = 0.0
            private set
        var combo = 0
            private set
        var hitExplosions: List<HitExplosion> = emptyList()
            private set
        var holdLights: List<HoldLight> = emptyList()
            private set
        lateinit var epoch: PerspectiveEpoch
            private set
        var sequence = 0L
            private set
        var publishedAtNanos = 0L
            private set

        fun copyFrom(snapshot: RenderSnapshot, effects: List<HitExplosion>, epoch: PerspectiveEpoch, sequence: Long, now: Long) {
            require(snapshot.count in 0..ids.size && snapshot.starts.size == starts.size)
            require(snapshot.pressed.size == pressed.size && snapshot.starts.last() == snapshot.count)
            snapshot.ids.copyInto(ids, endIndex = snapshot.count)
            snapshot.states.copyInto(states, endIndex = snapshot.count)
            for (index in 0 until snapshot.count) holding[index] = snapshot.isHolding(index)
            snapshot.broken.copyInto(broken, endIndex = snapshot.count)
            snapshot.starts.copyInto(starts)
            snapshot.pressed.copyInto(pressed)
            count = snapshot.count
            timeMs = snapshot.timeMs
            combo = snapshot.combo
            hitExplosions = effects.toList()
            holdLights = snapshot.holdLights.toList()
            this.epoch = epoch
            this.sequence = sequence
            publishedAtNanos = now
        }

        fun copyFrom(frame: Frame) {
            require(frame.count <= ids.size && frame.starts.size == starts.size && frame.pressed.size == pressed.size)
            frame.ids.copyInto(ids, endIndex = frame.count)
            frame.states.copyInto(states, endIndex = frame.count)
            frame.holding.copyInto(holding, endIndex = frame.count)
            frame.broken.copyInto(broken, endIndex = frame.count)
            frame.starts.copyInto(starts)
            frame.pressed.copyInto(pressed)
            count = frame.count
            timeMs = frame.timeMs
            combo = frame.combo
            hitExplosions = frame.hitExplosions
            holdLights = frame.holdLights
            epoch = frame.epoch
            sequence = frame.sequence
            publishedAtNanos = frame.publishedAtNanos
        }
    }

    private enum class State { FREE, WRITING, READY, READING }
    private class Slot(noteCapacity: Int, keys: Int) {
        val frame = Frame(noteCapacity, keys)
        var state = State.FREE
    }

    private val lock = Any()
    private val slots = Array(3) { Slot(noteCapacity, keys) }
    private var nextSequence = 0L
    private var writerBusy = false
    private var readerBusy = false
    private var disposed = false
    private var skipped = 0L
    private var dropped = 0L

    init {
        require(noteCapacity >= 0 && keys > 0)
    }

    fun publish(snapshot: RenderSnapshot, epoch: PerspectiveEpoch, nowNanos: Long, effects: List<HitExplosion> = emptyList()): Boolean {
        val slot: Slot
        val sequence: Long
        synchronized(lock) {
            if (disposed) return false
            check(!writerBusy) { "Frame exchange permits only one producer" }
            var candidate: Slot? = null
            for (item in slots) {
                if (item.state == State.FREE) {
                    candidate = item
                    break
                }
                if (item.state == State.READY &&
                    (candidate == null || item.frame.sequence < candidate.frame.sequence)
                ) candidate = item
            }
            if (candidate == null) {
                skipped++
                return false
            }
            if (candidate.state == State.READY) dropped++
            check(nextSequence < Long.MAX_VALUE) { "Frame sequence exhausted" }
            sequence = ++nextSequence
            slot = candidate
            slot.state = State.WRITING
            writerBusy = true
        }
        var copied = false
        try {
            slot.frame.copyFrom(snapshot, effects, epoch, sequence, nowNanos)
            copied = true
        } finally {
            synchronized(lock) {
                slot.state = if (copied && !disposed) State.READY else State.FREE
                writerBusy = false
            }
        }
        return synchronized(lock) { !disposed }
    }

    fun consumeLatest(epoch: PerspectiveEpoch, consume: (Frame) -> Unit): Boolean {
        val slot: Slot
        synchronized(lock) {
            if (disposed) return false
            check(!readerBusy) { "Frame exchange permits only one consumer" }
            var newest: Slot? = null
            for (candidate in slots) {
                if (candidate.state == State.READY && candidate.frame.epoch == epoch &&
                    (newest == null || candidate.frame.sequence > newest.frame.sequence)
                ) newest = candidate
            }
            for (candidate in slots) {
                if (candidate.state == State.READY && candidate !== newest && candidate.frame.epoch == epoch) {
                    candidate.state = State.FREE
                    dropped++
                }
            }
            if (newest == null) return false
            newest.state = State.READING
            readerBusy = true
            slot = newest
        }
        try {
            consume(slot.frame)
        } finally {
            synchronized(lock) {
                slot.state = State.FREE
                readerBusy = false
            }
        }
        return true
    }

    fun counters(): Pair<Long, Long> = synchronized(lock) { skipped to dropped }

    fun dispose() {
        synchronized(lock) {
            disposed = true
            for (slot in slots) if (slot.state == State.READY) slot.state = State.FREE
        }
    }
}
