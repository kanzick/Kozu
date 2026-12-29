package vn.kozu.game.mania.gamestage.render.perspective

import vn.kozu.game.mania.gamestage.chart.ManiaChart
import vn.kozu.game.mania.gamestage.engine.JudgementEngine
import vn.kozu.game.mania.gamestage.render.HitExplosion
import vn.kozu.game.mania.gamestage.render.RenderSnapshotPublisher
import vn.kozu.game.mania.gamestage.render.RenderVisibilityWindow

internal data class PerspectiveSurfaceReady(
    val epoch: PerspectiveEpoch,
    val projection: PerspectiveProjection,
    val visibility: RenderVisibilityWindow,
    val touch: PerspectiveTouchLayout,
    val width: Int,
    val height: Int,
)

internal class PerspectiveFrameBridge(
    private val sessionId: String,
    chart: ManiaChart,
) {
    enum class Invalidation { STALE, INACTIVE, ACTIVE }

    internal class Ticket internal constructor(
        internal val revision: Long,
        val ready: PerspectiveSurfaceReady,
    )

    private val owner = Thread.currentThread()
    private val lock = Any()
    private val publisher = RenderSnapshotPublisher(chart)
    val exchange = PerspectiveFrameExchange(chart.notes.size, chart.keys)
    private var contextGeneration = -1L
    private var revision = 0L
    private var offered: Ticket? = null
    private var active: Ticket? = null
    private var closed = false

    init {
        require(sessionId.isNotBlank())
    }

    fun invalidate(context: Long): Invalidation = synchronized(lock) {
        require(context >= 0)
        if (closed || context < contextGeneration) return Invalidation.STALE
        check(revision < Long.MAX_VALUE)
        contextGeneration = context
        revision++
        offered = null
        val result = if (active == null) Invalidation.INACTIVE else Invalidation.ACTIVE
        active = null
        result
    }

    fun offer(ready: PerspectiveSurfaceReady): Ticket? = synchronized(lock) {
        if (closed || active != null || ready.epoch.sessionId != sessionId || ready.epoch.context != contextGeneration) return null
        Ticket(revision, ready).also { offered = it }
    }

    fun activate(ticket: Ticket): Boolean {
        check(Thread.currentThread() === owner)
        return synchronized(lock) {
            if (closed || offered !== ticket || ticket.revision != revision) return false
            active = ticket
            offered = null
            true
        }
    }

    fun current(): PerspectiveSurfaceReady? = synchronized(lock) { active?.ready }

    fun publish(engine: JudgementEngine, timeMs: Double, travelMs: Double, combo: Int, nowNanos: Long, effects: List<HitExplosion> = emptyList()): Boolean {
        check(Thread.currentThread() === owner)
        val ticket = synchronized(lock) { active } ?: return false
        val snapshot = publisher.capture(engine, timeMs, travelMs, combo, ticket.ready.visibility)
        if (synchronized(lock) { active !== ticket }) return false
        if (!exchange.publish(snapshot, ticket.ready.epoch, nowNanos, effects)) return false
        return synchronized(lock) { active === ticket }
    }

    fun close() {
        check(Thread.currentThread() === owner)
        synchronized(lock) {
            if (closed) return
            closed = true
            active = null
            offered = null
        }
        exchange.dispose()
    }
}
