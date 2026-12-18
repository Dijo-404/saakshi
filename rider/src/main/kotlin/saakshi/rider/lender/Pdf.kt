package saakshi.rider.lender

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import java.io.OutputStream

private const val WIDTH = 595
private const val HEIGHT = 842
private const val MARGIN = 48f
private const val RIGHT = WIDTH - MARGIN
private const val GAP = 8f
private const val GREY = 0xFF5F6368.toInt()

fun writePdf(report: Report, out: OutputStream) {
    val doc = PdfDocument()
    try {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, 1).create())
        try {
            draw(page.canvas, report)
        } finally {
            doc.finishPage(page)
        }
        doc.writeTo(out)
    } finally {
        doc.close()
    }
}

private fun draw(canvas: Canvas, report: Report) {
    var y = MARGIN
    report.lines.forEach { line ->
        y += when (line.kind) {
            Kind.RULE -> {
                canvas.drawLine(MARGIN, y + GAP, RIGHT, y + GAP, paint(1f, GREY))
                2 * GAP
            }
            Kind.ROW -> {
                val label = layout(line.text, paint(11f), (RIGHT - MARGIN) * 0.6f)
                val value = layout(line.value, paint(11f, bold = true), (RIGHT - MARGIN) * 0.4f, Layout.Alignment.ALIGN_OPPOSITE)
                place(canvas, label, MARGIN, y)
                place(canvas, value, MARGIN + (RIGHT - MARGIN) * 0.6f, y)
                maxOf(label.height, value.height) + GAP / 2
            }
            else -> {
                val text = layout(line.text, style(line.kind, report), RIGHT - MARGIN)
                place(canvas, text, MARGIN, y)
                text.height + GAP
            }
        }
    }
    if (report.demo) {
        val mark = paint(96f, Red.toArgb(), bold = true).apply {
            alpha = 60
            textAlign = Paint.Align.CENTER
        }
        canvas.withRotation(-35f, WIDTH / 2f, HEIGHT / 2f) { drawText(report.watermark, WIDTH / 2f, HEIGHT / 2f, mark) }
    }
}

private fun style(kind: Kind, report: Report) = when (kind) {
    Kind.TITLE -> paint(20f, bold = true)
    Kind.STATUS -> paint(26f, tint(report.status).toArgb(), bold = true)
    Kind.WARN -> paint(12f, Red.toArgb(), bold = true)
    Kind.HEADING -> paint(13f, bold = true)
    Kind.FOOTER -> paint(10f, GREY)
    else -> paint(11f)
}

private fun paint(size: Float, color: Int = android.graphics.Color.BLACK, bold: Boolean = false) =
    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

private fun layout(text: String, paint: TextPaint, width: Float, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL) =
    StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt()).setAlignment(align).build()

private fun place(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) = canvas.withTranslation(x, y) { layout.draw(this) }
