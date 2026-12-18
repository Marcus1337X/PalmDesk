package io.palmdesk

import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

object Glyph {
    private fun line(path: String) = ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f
    ).addPath(
        pathData = PathParser().parsePathString(path).toNodes(),
        stroke = SolidColor(Color.Black), strokeLineWidth = 1.65f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
    ).build()

    val Settings = line("M10 2h4l.7 2.7 2 .9 2.4-1.1 2.1 3.6-2.1 1.8v4.2l2.1 1.8-2.1 3.6-2.4-1.1-2 .9L14 22h-4l-.7-2.7-2-.9-2.4 1.1-2.1-3.6 2.1-1.8V9.9L2.8 8.1l2.1-3.6 2.4 1.1 2-.9Z M15.6 12a3.6 3.6 0 1 1-7.2 0 3.6 3.6 0 0 1 7.2 0")
    val DesktopWindows = line("M4 3.5h16q2 0 2 2v10q0 2-2 2H4q-2 0-2-2v-10q0-2 2-2zM12 18v3M7 21h10")
    val Add = line("M12 3v18M3 12h18")
    val Edit = line("M4 16 16.5 3.5a2.9 2.9 0 0 1 4 4L8 20l-5 1zM14 6l4 4")
    val ContentCopy = line("M8 8h13v13H8zM16 5V3H3v13h2")
    val Delete = line("M3 6h18M6 6l1 15h10l1-15M9 6V3h6v3m-5 4v7m4-7v7")
    val TouchApp = line("M2 5h20v14H2zM2 14h20m-10 0v5")
    val Keyboard = line("M2 5h20v14H2zM6 9h.3m3.5 0h.3m3.5 0h.3m3.5 0h.3M6 12h.3m3.5 0h.3m3.5 0h.3m3.5 0h.3M8 15h8")
    val GridView = line("M3 3h8v8H3zM13 3h8v8h-8zM3 13h8v8H3zM13 13h8v8h-8z")
    val Check = line("M4 12l5 5L20 6")
    val Clear = line("M6 6L18 18M18 6L6 18")
    val ExpandMore = line("M5 9l7 7 7-7")
    val Lock = line("M6 10H18Q20 10 20 12V19Q20 21 18 21H6Q4 21 4 19V12Q4 10 6 10M7 10V7a5 5 0 0 1 10 0V10M12 14V17")
    val SwapVert = line("M12 3v18M7 8l5-5 5 5M7 16l5 5 5-5")
    val Tune = line("M3 6h4m4 0h10M3 12h11m4 0h3M3 18h5m4 0h9M7 6a2 2 0 1 0 4 0a2 2 0 1 0-4 0M14 12a2 2 0 1 0 4 0a2 2 0 1 0-4 0M8 18a2 2 0 1 0 4 0a2 2 0 1 0-4 0")
    val Visibility = line("M2 12Q12 -2 22 12Q12 26 2 12ZM9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0")
    val VisibilityOff = line("M3 3L21 21M5 8L2 12Q8 21 16 18M9 6Q16 4 22 12L19 16M9 10a3 3 0 0 0 5 5")
    val VolumeUp = line("M3 9h4l6-5v16l-6-5H3zM16 9q3 3 0 6M19 6q6 6 0 12")
    val ZoomIn = line("M17 10a7 7 0 1 0-14 0a7 7 0 1 0 14 0M15 15l6 6M7 10h6M10 7v6")
}
