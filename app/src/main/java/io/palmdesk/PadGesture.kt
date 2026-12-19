package io.palmdesk

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val DRAG_DELAY = 2000L
private const val HOLD_SLOP_DP = 6f

internal enum class PadAction { Left, Right, Drag, Release }

internal class PadGesture(private val scope: CoroutineScope, private val send: (PadAction) -> Unit) {
    private var button: PadAction? = null
    private var hold: Job? = null
    private var moving = false
    var dragging = false
        private set

    fun down(x: Float, width: Int) {
        button = if (x < width/2f) PadAction.Left else PadAction.Right
        moving = false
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
        return true
    }

    fun up() {
        val tap = button
        button = null
        hold?.cancel()
        if (dragging) release()
        else if (!moving && tap != null) send(tap)
    }

    private fun release() {
        dragging = false
        send(PadAction.Release)
    }

    fun cancel() {
        button = null
        hold?.cancel()
        if (dragging) release()
    }
}
