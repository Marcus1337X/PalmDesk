package io.palmdesk

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TAP_SLOP_DP = 2f
private const val RIGHT_TAP_WINDOW = 250L

internal enum class PadAction { Left, Right, Lock, Release }

internal class PadGesture(private val scope: CoroutineScope, private val send: (PadAction) -> Unit) {
    private var button: PadAction? = null
    private var pendingRight: Job? = null
    private var secondRight = false
    private var moving = false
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

    // Apply the tap threshold only once. Keep sub-pixel motion during a stroke.
    fun move(distanceDp: Float): Boolean {
        if (distanceDp <= 0f) return false
        if (moving) return true
        if (distanceDp <= TAP_SLOP_DP) return false
        moving = true
        return true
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
