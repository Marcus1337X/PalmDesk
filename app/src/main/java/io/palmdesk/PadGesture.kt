package io.palmdesk

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MOVE_START_DP = 1.25f
private const val TAP_SLOP_DP = 2f
private const val FINE_GAIN = .60f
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

    // First sample is measured from touch-down, then each delta is incremental.
    // Remove the tap radius once, along the movement vector, including diagonals.
    fun moveFraction(distanceDp: Float, lifting: Boolean = false): Float {
        if (distanceDp <= 0f) return 0f
        if (moving) return 1f
        val threshold = if (lifting) TAP_SLOP_DP else MOVE_START_DP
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

// Keep small corrections linear. Filter only the gain, never the pointer position.
internal class PadAcceleration {
    private var speed = 0f
    private var travel = 0f

    // Integral of a linear ramp from 0 at 3 dp to 1 at 9 dp. Averaging
    // over the whole sample keeps short strokes consistent across frame rates.
    private fun acceleratedDistance(dp: Float): Float = when {
        dp <= 3f -> 0f
        dp >= 9f -> dp-6f
        else -> (dp-3f)*(dp-3f)/12f
    }

    fun gain(distanceDp: Float, elapsedMs: Long, reversed: Boolean, lifting: Boolean): Float {
        if (distanceDp <= 0f || lifting) return FINE_GAIN
        if (reversed || elapsedMs >= 80) {
            travel = 0f
            speed = 0f
            return FINE_GAIN
        }
        val dt = elapsedMs.coerceAtLeast(1).toFloat()
        val sample = (distanceDp / dt).coerceAtMost(1.8f)
        speed = when {
            elapsedMs <= 0 -> speed
            travel == 0f || sample < speed -> sample
            else -> speed + (sample-speed)*dt/(dt+12f)
        }
        val before = travel
        travel += distanceDp
        val excess = (speed-.22f).coerceAtLeast(0f)
        if (excess == 0f) return FINE_GAIN
        val fraction = if (before >= 9f) 1f else
            (acceleratedDistance(travel)-acceleratedDistance(before))/distanceDp
        val ramp = (excess/.25f).coerceAtMost(1f)
        return FINE_GAIN + (3.5f-FINE_GAIN)*(excess/1.58f)*ramp*(2f-ramp)*fraction
    }
}
