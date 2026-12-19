package io.palmdesk

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val LOW_BANDWIDTH_KBPS = 2000

// Keep one trailing position during congestion. send() always reads the latest local cursor.
internal class PointerPacer(
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val send: () -> Unit
) {
    private var pending: Job? = null
    private var nextMove = 0L
    private var limitedUntil = 0L
    val limited get() = now() < limitedUntil

    fun sample(baseMs: Int, averageMs: Int, kbps: Int) {
        // RDP reports zero for omitted fields. Expire old reports if the peer goes quiet.
        val congested = averageMs >= 180 || (baseMs > 0 && averageMs >= baseMs && averageMs - baseMs >= 80) ||
            kbps in 1..LOW_BANDWIDTH_KBPS
        limitedUntil = if (congested) now() + 15_000 else 0L
        if (!congested) flush()
    }

    fun move() {
        val time = now()
        if (time >= limitedUntil || time >= nextMove) {
            pending?.cancel()
            transmit()
        } else if (pending == null) {
            pending = scope.launch {
                delay(nextMove - time)
                transmit()
            }
        }
    }

    private fun transmit() {
        pending = null
        nextMove = if (limited) now() + 32 else 0L
        send()
    }

    // Buttons, wheel and keyboard must never overtake the last pointer position.
    fun flush() {
        pending?.cancel()
        if (pending != null) transmit()
        nextMove = 0L
    }

    fun reset() {
        pending?.cancel()
        pending = null
        nextMove = 0L
        limitedUntil = 0L
    }
}
