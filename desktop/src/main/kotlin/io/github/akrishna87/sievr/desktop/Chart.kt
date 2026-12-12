package io.github.akrishna87.sievr.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.unit.dp

class Series(val name: String, val color: Color, val values: List<Double?>)

/** A line chart over shared x labels (epoch days) with a hover read-out. Series are drawn on one common y scale. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun LineChart(days: List<Int>, series: List<Series>, modifier: Modifier = Modifier, format: (Double) -> String = { Fmt.number(it) }) {
    if (days.size < 2) { Text("Not enough price history.", color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    var hover by remember { mutableStateOf<Float?>(null) }
    val grid = MaterialTheme.colorScheme.outlineVariant
    val all = series.flatMap { it.values }.filterNotNull()
    if (all.isEmpty()) return
    val lo = all.min(); val hi = all.max()
    val pad = (hi - lo).takeIf { it > 0 }?.times(0.06) ?: 1.0
    val yMin = lo - pad; val yMax = hi + pad
    Column(modifier) {
        val idx = hover?.let { (it * (days.size - 1)).toInt().coerceIn(0, days.size - 1) }
        Text(
            if (idx == null) " " else Fmt.epochDay(days[idx]) + "   " + series.joinToString("   ") { s -> s.values.getOrNull(idx)?.let { "${s.name} ${format(it)}" } ?: "" },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Canvas(
            Modifier.fillMaxWidth().height(260.dp)
                .onPointerEvent(PointerEventType.Move) { e -> hover = e.changes.first().position.x / size.width }
                .onPointerEvent(PointerEventType.Exit) { hover = null },
        ) {
            val w = size.width; val h = size.height
            for (i in 0..4) {
                val y = h * i / 4
                drawLine(grid, Offset(0f, y), Offset(w, y), 1f)
            }
            fun x(i: Int) = w * i / (days.size - 1)
            fun y(v: Double) = (h * (1 - (v - yMin) / (yMax - yMin))).toFloat()
            series.forEach { s ->
                val path = Path()
                var started = false
                s.values.forEachIndexed { i, v ->
                    if (v == null) return@forEachIndexed
                    if (!started) { path.moveTo(x(i), y(v)); started = true } else path.lineTo(x(i), y(v))
                }
                drawPath(path, s.color, style = Stroke(width = 2.5f))
            }
            if (idx != null) {
                drawLine(grid, Offset(x(idx), 0f), Offset(x(idx), h), 1.5f)
                series.forEach { s -> s.values.getOrNull(idx)?.let { drawCircle(s.color, 5f, Offset(x(idx), y(it))) } }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(Fmt.epochDay(days.first(), "MMM yyyy"), style = MaterialTheme.typography.labelSmall)
            Text("${format(yMin + pad)} – ${format(yMax - pad)}", style = MaterialTheme.typography.labelSmall)
            Text(Fmt.epochDay(days.last(), "MMM yyyy"), style = MaterialTheme.typography.labelSmall)
        }
    }
}
