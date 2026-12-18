package saakshi.rider.earnings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import saakshi.rider.R

@Composable
fun Chart(bars: List<Bar>) {
    val top = bars.maxBy { it.netPaise }
    val max = top.netPaise.coerceAtLeast(0)
    val demo = bars.any { it.demo }
    val negative = bars.any { it.netPaise < 0 }
    val colors = MaterialTheme.colorScheme
    val label = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val notes = listOfNotNull(
        if (demo) stringResource(R.string.earnings_chart_demo) else null,
        if (negative) stringResource(R.string.earnings_chart_negative) else null,
    )
    val description = (listOf(stringResource(R.string.earnings_chart_desc, bars.size, rupees(max), DAY.format(top.monday))) + notes)
        .joinToString(" ")
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.earnings_chart_title), style = MaterialTheme.typography.titleMedium)
            Canvas(Modifier.fillMaxWidth().height(160.dp).semantics { contentDescription = description }) {
                val gap = 4.dp.toPx()
                val axis = measurer.measure(rupees(max), label)
                val chartTop = axis.size.height + gap
                val base = size.height - axis.size.height - gap
                drawText(axis, topLeft = Offset.Zero)
                drawLine(colors.outlineVariant, Offset(0f, chartTop), Offset(size.width, chartTop))
                drawLine(colors.outline, Offset(0f, base), Offset(size.width, base))
                val slot = size.width / bars.size
                bars.forEachIndexed { i, bar ->
                    val left = i * slot + slot * 0.15f
                    val width = slot * 0.7f
                    // Floats only for drawing; the data stays in paise.
                    val height = if (max == 0L) 0f else (base - chartTop) * bar.netPaise.coerceAtLeast(0) / max.toFloat()
                    if (height > 0f) {
                        drawRect(if (bar.demo) colors.secondary else colors.primary, Offset(left, base - height), Size(width, height))
                        if (bar.demo) {
                            clipRect(left, base - height, left + width, base) {
                                var x = left - height
                                while (x < left + width) {
                                    drawLine(colors.onSecondary, Offset(x, base), Offset(x + height, base - height), 1.5.dp.toPx())
                                    x += 6.dp.toPx()
                                }
                            }
                        }
                    }
                    if (bar.netPaise < 0) {
                        drawLine(colors.error, Offset(left, base + 1.5.dp.toPx()), Offset(left + width, base + 1.5.dp.toPx()), 3.dp.toPx())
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
