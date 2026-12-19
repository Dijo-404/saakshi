package saakshi.rider.earnings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import saakshi.rider.R
import saakshi.rider.ui.tokens

@Composable
fun Chart(bars: List<Bar>) {
    val top = bars.maxBy { it.netPaise }
    val max = top.netPaise.coerceAtLeast(0)
    val demo = bars.any { it.demo }
    val negative = bars.any { it.netPaise < 0 }
    val label = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val notes = listOfNotNull(
        if (demo) stringResource(R.string.earnings_chart_demo) else null,
        if (negative) stringResource(R.string.earnings_chart_negative) else null,
    )
    val description = (listOf(stringResource(R.string.earnings_chart_desc, bars.size, rupees(max), DAY.format(top.monday))) + notes)
        .joinToString(" ")
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.earnings_chart_title), style = MaterialTheme.typography.titleMedium)
            val t = tokens
            Canvas(Modifier.fillMaxWidth().height(176.dp).semantics { contentDescription = description }) {
                val gap = 4.dp.toPx()
                val line = 1.dp.toPx()
                val slot = size.width / bars.size
                val width = slot * 0.55f
                // Each week is a prism seen from above and to the right: solid front, open top, hatched side.
                val deep = minOf(slot * 0.3f, 10.dp.toPx())
                val rise = deep * 0.6f
                val axis = measurer.measure(rupees(max), label)
                val chartTop = axis.size.height + gap + rise
                val base = size.height - axis.size.height - gap
                drawText(axis, topLeft = Offset.Zero)
                drawLine(t.hairline, Offset(deep, chartTop - rise), Offset(size.width, chartTop - rise), line)
                drawLine(t.hairline, Offset(deep, base - rise), Offset(size.width, base - rise), line)
                drawLine(t.rule, Offset(0f, base), Offset(size.width - deep, base), line)
                bars.forEachIndexed { i, bar ->
                    val left = i * slot + slot * 0.1f
                    val right = left + width
                    // Floats only for drawing; the data stays in paise.
                    val height = if (max == 0L) 0f else (base - chartTop) * bar.netPaise.coerceAtLeast(0) / max.toFloat()
                    if (height > 0f) {
                        val top = base - height
                        val fill = if (bar.demo) t.highlight else t.success
                        val side = Path().apply {
                            moveTo(right, top)
                            lineTo(right + deep, top - rise)
                            lineTo(right + deep, base - rise)
                            lineTo(right, base)
                            close()
                        }
                        val lid = Path().apply {
                            moveTo(left, top)
                            lineTo(left + deep, top - rise)
                            lineTo(right + deep, top - rise)
                            lineTo(right, top)
                            close()
                        }
                        drawPath(side, t.canvas)
                        clipPath(side) {
                            var y = top - rise
                            while (y < base) {
                                drawLine(fill, Offset(right, y), Offset(right + deep, y - rise), line)
                                y += 3.dp.toPx()
                            }
                        }
                        drawPath(side, t.rule, style = Stroke(line))
                        drawPath(lid, t.canvas)
                        drawPath(lid, t.rule, style = Stroke(line))
                        drawRect(fill, Offset(left, top), Size(width, height))
                        if (bar.demo) {
                            clipRect(left, top, right, base) {
                                var x = left - height
                                while (x < right) {
                                    drawLine(Color.Black, Offset(x, base), Offset(x + height, top), line)
                                    x += 6.dp.toPx()
                                }
                            }
                        }
                        drawRect(t.rule, Offset(left, top), Size(width, height), style = Stroke(line))
                    }
                    if (bar.netPaise < 0) {
                        drawLine(t.error, Offset(left, base + 1.5.dp.toPx()), Offset(right, base + 1.5.dp.toPx()), 3.dp.toPx())
                    }
                    if (i % 4 == 0) {
                        val text = measurer.measure(DAY.format(bar.monday), label)
                        val x = (left + width / 2 - text.size.width / 2).coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f))
                        drawText(text, topLeft = Offset(x, base + gap))
                    }
                }
            }
            notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
