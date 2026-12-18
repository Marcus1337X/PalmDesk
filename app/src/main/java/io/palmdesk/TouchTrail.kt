package io.palmdesk

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Local touch feedback. Only the drawing layer observes the frame clock. */
internal class TouchTrail(private val scope: CoroutineScope) {
    private data class Point(val position: Offset, val time: Long)
    private val points = ArrayDeque<Point>()
    private var frame by mutableLongStateOf(0L)
    private val lifetime = 180L

    fun add(position: Offset, start: Boolean = false) {
        val idle = points.isEmpty()
        if (start) points.clear()
        if (points.lastOrNull()?.position == position) return
        points.addLast(Point(position, SystemClock.uptimeMillis()))
        if (idle) scope.launch {
            while (points.isNotEmpty()) {
                withFrameMillis {
                    frame = SystemClock.uptimeMillis()
                    while (points.isNotEmpty() && frame - points.first().time >= lifetime) {
                        points.removeFirst()
                    }
                }
            }
        }
    }

    fun draw(canvas: DrawScope, color: Color) = with(canvas) {
        val now = frame
        val head = points.lastOrNull() ?: return@with
        val length = 64.dp.toPx()
        var remaining = length
        var previous = head.position
        for (i in points.lastIndex - 1 downTo 0) {
            val point = points[i]
            val delta = point.position - previous
            val distance = delta.getDistance()
            val end = if (distance > remaining) previous + delta * (remaining / distance) else point.position
            val strength = (1f - (now - point.time) / lifetime.toFloat()).coerceIn(0f,1f) * remaining / length
            drawLine(color.copy(alpha = .40f * strength), previous, end,
                (1f + 5f * strength).dp.toPx(), StrokeCap.Round)
            remaining -= distance
            if (remaining <= 0f) break
            previous = end
        }
        val alpha = (1f - (now - head.time) / lifetime.toFloat()).coerceIn(0f,1f)
        drawCircle(color.copy(alpha = .16f * alpha), 9.dp.toPx(), head.position)
        drawCircle(color.copy(alpha = .54f * alpha), 4.dp.toPx(), head.position)
    }
}
