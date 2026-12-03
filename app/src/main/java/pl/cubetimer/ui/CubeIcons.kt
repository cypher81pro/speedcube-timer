package pl.cubetimer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Proste ikony liniowe rysowane w kodzie (siatka 24×24), w stylu Cubic Timera. */
enum class CubeIcon { STOPWATCH, LIST, CHART, SHAPES, HOURGLASS, ADD_TIME }

@Composable
fun CubeIconView(icon: CubeIcon, tint: Color, size: Dp = 26.dp) {
    Canvas(Modifier.size(size)) {
        val u = this.size.width / 24f
        val stroke = Stroke(width = 2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(tint, p(x1, y1), p(x2, y2), strokeWidth = 2f * u, cap = StrokeCap.Round)
        when (icon) {
            CubeIcon.STOPWATCH -> {
                drawCircle(tint, 8f * u, p(12f, 13.5f), style = stroke)
                line(12f, 13.5f, 12f, 9f)
                line(10f, 2.5f, 14f, 2.5f)
                line(12f, 2.5f, 12f, 5.5f)
                line(18.5f, 6f, 20f, 4.5f)
            }
            CubeIcon.LIST -> {
                drawRoundRect(tint, p(3f, 3f), Size(18f * u, 18f * u), CornerRadius(2.5f * u), style = stroke)
                for (y in listOf(8f, 12f, 16f)) {
                    drawCircle(tint, 0.9f * u, p(7f, y))
                    line(10f, y, 17f, y)
                }
            }
            CubeIcon.CHART -> {
                val path = Path().apply {
                    moveTo(2.5f * u, 15f * u); lineTo(7f * u, 9.5f * u); lineTo(11f * u, 14f * u)
                    lineTo(16f * u, 7.5f * u); lineTo(21.5f * u, 11.5f * u)
                }
                drawPath(path, tint, style = stroke)
                for ((x, y) in listOf(2.5f to 15f, 7f to 9.5f, 11f to 14f, 16f to 7.5f, 21.5f to 11.5f)) {
                    drawCircle(tint, 1.6f * u, p(x, y))
                }
            }
            CubeIcon.SHAPES -> {
                val tri = Path().apply { moveTo(12f * u, 2.5f * u); lineTo(16f * u, 9.5f * u); lineTo(8f * u, 9.5f * u); close() }
                drawPath(tri, tint, style = stroke)
                drawRoundRect(tint, p(3f, 13f), Size(8f * u, 8f * u), CornerRadius(1f * u), style = stroke)
                drawCircle(tint, 4f * u, p(17f, 17f), style = stroke)
            }
            CubeIcon.HOURGLASS -> {
                line(6f, 2.5f, 18f, 2.5f)
                line(6f, 21.5f, 18f, 21.5f)
                val glass = Path().apply {
                    moveTo(7.5f * u, 2.5f * u); lineTo(7.5f * u, 7f * u); lineTo(12f * u, 12f * u)
                    lineTo(7.5f * u, 17f * u); lineTo(7.5f * u, 21.5f * u)
                    moveTo(16.5f * u, 2.5f * u); lineTo(16.5f * u, 7f * u); lineTo(12f * u, 12f * u)
                    lineTo(16.5f * u, 17f * u); lineTo(16.5f * u, 21.5f * u)
                }
                drawPath(glass, tint, style = stroke)
            }
            CubeIcon.ADD_TIME -> {
                drawCircle(tint, 8f * u, p(12f, 13f), style = stroke)
                line(12f, 9.5f, 12f, 16.5f)
                line(8.5f, 13f, 15.5f, 13f)
                line(3f, 5.5f, 6f, 2.5f)
                line(21f, 5.5f, 18f, 2.5f)
            }
        }
    }
}
