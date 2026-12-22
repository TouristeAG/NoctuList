package com.eventmanager.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp

internal class StatsLine(
    val points: List<DataPoint>,
    val trend: List<DataPoint>,
    val color: Color,
    val trendColor: Color,
)

/** The line charts in the desktop look: the lines draw from left to right, and the hovered point is marked. */
@Composable
internal fun StatsLines(lines: List<StatsLine>, maxValue: Float, hovered: Int) {
    val scheme = MaterialTheme.colorScheme
    val draw = rememberStatsDraw(lines.map { line -> line.points.map { it.value } })
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
    Canvas(Modifier.fillMaxSize()) {
        val top = maxValue.coerceAtLeast(0.0001f)
        fun at(points: List<DataPoint>, i: Int) = Offset(
            x = i.toFloat() / (points.size - 1) * size.width,
            y = size.height - (points[i].value / top).coerceIn(0f, 1f) * size.height,
        )
        fun path(points: List<DataPoint>) = Path().apply {
            points.indices.forEach { i -> at(points, i).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
        }
        listOf(0f, 0.5f, 1f).forEach { f ->
            drawLine(scheme.outlineVariant.copy(alpha = 0.6f), Offset(0f, size.height * f), Offset(size.width, size.height * f), 1.dp.toPx())
        }
        val drawable = lines.filter { it.points.size >= 2 }
        // Room on every side so strokes on the edges are not cut in half.
        val bleed = 6.dp.toPx()
        clipRect(left = -bleed, top = -bleed, right = -bleed + (size.width + 2 * bleed) * draw(), bottom = size.height + bleed) {
            drawable.forEach { line ->
                val shape = path(line.points)
                if (drawable.size == 1) {
                    val area = Path().apply {
                        addPath(shape)
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(area, Brush.verticalGradient(listOf(line.color.copy(alpha = 0.22f), line.color.copy(alpha = 0.02f))))
                }
                if (line.trend.size >= 2) {
                    drawPath(path(line.trend), line.trendColor.copy(alpha = 0.55f), style = Stroke(1.5.dp.toPx(), pathEffect = dash))
                }
                drawPath(shape, line.color, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        val reference = drawable.firstOrNull()?.points ?: return@Canvas
        if (hovered in reference.indices) {
            val x = at(reference, hovered).x
            drawLine(scheme.outline.copy(alpha = 0.7f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
            drawable.filter { hovered in it.points.indices }.forEach { line ->
                val point = at(line.points, hovered)
                drawCircle(scheme.surface, 6.dp.toPx(), point)
                drawCircle(line.color, 4.dp.toPx(), point)
            }
        }
    }
}
