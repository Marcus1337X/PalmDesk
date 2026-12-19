package io.palmdesk

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val DRAG_DELAY = 2000L
private const val HOLD_SLOP_DP = 6f

private const val RIGHT_TAP_WINDOW = 250L

internal enum class PadAction { Left, Right, Drag, Lock, Release }

internal class PadGesture(private val scope: CoroutineScope, private val send: (PadAction) -> Unit) {
    private var button: PadAction? = null
    private var hold: Job? = null
    private var pendingRight: Job? = null
    private var secondRight = false
    private var moving = false
    var locked = false
        private set
    var dragging = false
        private set

    fun down(x: Float, width: Int) {
        button = if (x < width/2f) PadAction.Left else PadAction.Right
        moving = false
        if (locked) return
        secondRight = button == PadAction.Right && pendingRight != null
        if (secondRight) clearPendingRight() else flushRight()
        hold = scope.launch {
            delay(DRAG_DELAY)
            dragging = true
            send(PadAction.Drag)
        }
    }

    private fun clearPendingRight() {
        pendingRight?.cancel()
        pendingRight = null
    }

    fun flushRight() {
        if (pendingRight == null) return
        clearPendingRight()
        send(PadAction.Right)
    }

    // Measure displacement from finger-down, not cumulative travel while trembling.
    fun move(distanceDp: Float): Boolean {
        if (distanceDp <= 0f) return false
        if (moving || dragging) return true
        if (distanceDp <= HOLD_SLOP_DP) return false
        moving = true
        hold?.cancel()
        return true
    }

    fun up() {
        val tap = button ?: return
        button = null
        hold?.cancel()
        when {
            dragging -> release()
            moving -> return
            locked -> release()
            tap == PadAction.Left -> send(tap)
            secondRight -> {
                locked = true
                send(PadAction.Lock)
            }
            else -> pendingRight = scope.launch {
                delay(RIGHT_TAP_WINDOW)
                pendingRight = null
                send(PadAction.Right)
            }
        }
    }

    private fun release() {
        dragging = false
        locked = false
        send(PadAction.Release)
    }

    fun cancel() {
        button = null
        hold?.cancel()
        clearPendingRight()
        if (dragging || locked) release()
    }
}
