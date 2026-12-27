package vn.kozu.game.mania.gamestage.ui

import android.view.MotionEvent

internal class MotionEventRouter(private val router: TouchInputRouter) {
    val hasPointers: Boolean
        get() = router.hasPointers

    fun reset() {
        router.releaseAll()
    }

    fun dispatch(
        event: MotionEvent,
        onInput: (column: Int, pressed: Boolean, uptimeMs: Long) -> Unit,
        onCancel: () -> Unit,
    ): Boolean {
        fun apply(changes: TouchInputRouter.Changes, time: Long) {
            changes.released.forEach { onInput(it, false, time) }
            changes.pressed.forEach { onInput(it, true, time) }
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                val changes =
                    router.press(event.getPointerId(index).toLong(), event.getX(index), event.getY(index))
                        ?: return false
                apply(changes, event.eventTime)
            }
            MotionEvent.ACTION_MOVE -> {
                val ids = LongArray(event.pointerCount) { event.getPointerId(it).toLong() }
                for (sample in 0..event.historySize) {
                    val historical = sample < event.historySize
                    val changes =
                        router.moveAll(
                            ids,
                            FloatArray(event.pointerCount) {
                                if (historical) event.getHistoricalX(it, sample) else event.getX(it)
                            },
                            FloatArray(event.pointerCount) {
                                if (historical) event.getHistoricalY(it, sample) else event.getY(it)
                            },
                        )
                    val time = if (historical) event.getHistoricalEventTime(sample) else event.eventTime
                    apply(changes, time)
                }
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
                apply(router.release(event.getPointerId(event.actionIndex).toLong()), event.eventTime)
            }
            MotionEvent.ACTION_CANCEL -> {
                reset()
                onCancel()
            }
        }
        return true
    }
}
