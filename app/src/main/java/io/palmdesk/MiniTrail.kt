package io.palmdesk

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

// Draw only inside the top-left indicator. Keep the newest point centered.
internal class MiniTrail {
    private val points = ArrayDeque<Offset>()
    private val revision = mutableIntStateOf(0)
    private var lastTime = 0L

    fun reset(point: Offset, time: Long) {
        points.clear()
        add(point,time)
    }
    fun add(point: Offset, time: Long) {
        if (time-lastTime > 100) points.clear()
        lastTime = time
        if (points.size == 16) points.removeFirst()
        points.addLast(point)
        revision.intValue++
    }
    fun draw(canvas: DrawScope,drag: Boolean) = with(canvas) {
        revision.intValue
        val head = points.lastOrNull() ?: return@with
        val ink = if (drag) Color.White else Color(0xff60cdff)
        var end = center
        for (i in points.lastIndex-1 downTo 0) {
            val start = center + (points[i]-head)*.42f
            drawLine(ink.copy(alpha = (i+1f)/points.size),start,end,2.dp.toPx(),StrokeCap.Round)
            end = start
        }
        if (drag) drawCircle(ink,6.dp.toPx(),style = Stroke(1.4.dp.toPx()))
        drawCircle(ink,3.dp.toPx())
    }
}
