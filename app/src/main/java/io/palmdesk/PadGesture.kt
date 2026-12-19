package io.palmdesk

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val DRAG_DELAY = 2000L
private const val HOLD_SLOP_DP = 6f
internal const val DOUBLE_TAP_WINDOW = 200L

internal enum class PadAction { Left, Right, Drag, Release }

// A first tap cannot send a left click until the second-tap window closes.
internal class PadGesture(private val scope: CoroutineScope, private val send: (PadAction) -> Unit) {
    private var pending: Job? = null
    private var hold: Job? = null
    private var second = false
    private var firstUp = 0L
    private var moving = false
    var dragging = false
        private set

    fun down(time: Long) {
        moving = false
        second = pending != null && time-firstUp in 0L..DOUBLE_TAP_WINDOW
        if (pending != null) {
            pending?.cancel()
            pending = null
            if (!second) send(PadAction.Left)
        }
        hold = scope.launch {
            delay(DRAG_DELAY)
            dragging = true
            send(PadAction.Drag)
        }
    }

    // Measure displacement from finger-down, not cumulative travel while trembling.
    fun move(distanceDp: Float): Boolean {
        if (distanceDp <= 0f) return false
        if (moving || dragging) return true
        if (distanceDp <= HOLD_SLOP_DP) return false
        moving = true
        hold?.cancel()
        if (second) send(PadAction.Left)
        return true
    }

    fun up(time: Long) {
        hold?.cancel()
        when {
            dragging -> release()
            moving -> return
            second -> send(PadAction.Right)
            else -> {
                firstUp = time
                pending = scope.launch {
                    delay(DOUBLE_TAP_WINDOW)
                    pending = null
                    send(PadAction.Left)
                }
            }
        }
    }

    private fun release() {
        dragging = false
        send(PadAction.Release)
    }

    fun cancel() {
        pending?.cancel()
        pending = null
        hold?.cancel()
        if (dragging) release()
    }
}
