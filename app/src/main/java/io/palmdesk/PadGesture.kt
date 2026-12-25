package io.palmdesk

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MOVE_START_DP = 1.25f
private const val RESUME_START_DP = .5f
private const val TAP_SLOP_DP = 2f
private const val RIGHT_TAP_WINDOW = 250L

// At 1×, one screen pixel of finger movement covers 1.3 displayed pixels.
internal fun pointerGain(speedTenths: Int, displayScale: Float): Float =
    1.3f * (speedTenths / 10f) / displayScale

internal enum class PadAction { Left, Right, Lock, Release }

internal class PadGesture(private val scope: CoroutineScope, private val send: (PadAction) -> Unit) {
    private var button: PadAction? = null
    private var pendingRight: Job? = null
    private var secondRight = false
    var moving = false
        private set
    var locked = false
        private set

    fun down(x: Float, width: Int) {
        button = if (x < width/2f) PadAction.Left else PadAction.Right
        moving = false
        if (locked) return
        secondRight = button == PadAction.Right && pendingRight != null
        if (secondRight) clearPendingRight() else flushRight()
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

    // Only a quick reposition after a completed swipe gets a smaller start radius.
    // Remove the tap radius once, along the movement vector, including diagonals.
    fun moveFraction(distanceDp: Float, lifting: Boolean = false, resuming: Boolean = false): Float {
        if (distanceDp <= 0f) return 0f
        if (moving) return 1f
        val threshold = when {
            lifting -> TAP_SLOP_DP
            resuming -> RESUME_START_DP
            else -> MOVE_START_DP
        }
        if (distanceDp <= threshold) return 0f
        moving = true
        return (distanceDp-threshold)/distanceDp
    }

    fun up() {
        val tap = button ?: return
        button = null
        when {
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
        locked = false
        send(PadAction.Release)
    }

    fun cancel() {
        button = null
        clearPendingRight()
        if (locked) release()
    }
}
