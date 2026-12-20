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
        var page: PdfDocument.Page? = null
        var y = 0f
        fun turn() {
            page?.let { finish(doc, it, report) }
            page = doc.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, doc.pages.size + 1).create())
            y = MARGIN
        }
        turn()
        report.lines.forEach { line ->
            val b = block(line, report)
            if (y + b.height > HEIGHT - MARGIN && y > MARGIN) turn()
            b.draw(page!!.canvas, y)
            y += b.height
        }
        finish(doc, page!!, report)
        doc.writeTo(out)
    } finally {
        doc.close()
    }
}

private class Block(val height: Float, val draw: Canvas.(Float) -> Unit)

private fun block(line: Line, report: Report): Block = when (line.kind) {
    Kind.RULE -> Block(2 * GAP) { y -> drawLine(MARGIN, y + GAP, RIGHT, y + GAP, paint(1f, GREY)) }
    Kind.ROW -> {
        val label = layout(line.text, paint(11f), (RIGHT - MARGIN) * 0.6f)
        val value = layout(line.value, paint(11f, bold = true), (RIGHT - MARGIN) * 0.4f, Layout.Alignment.ALIGN_OPPOSITE)
        Block(maxOf(label.height, value.height) + GAP / 2) { y ->
            place(this, label, MARGIN, y)
            place(this, value, MARGIN + (RIGHT - MARGIN) * 0.6f, y)
        }
    }
    else -> {
        val text = layout(line.text, style(line.kind, report), RIGHT - MARGIN)
        Block(text.height + GAP) { y -> place(this, text, MARGIN, y) }
    }
}

// Watermark on top of every page, so no page of a demo report reads as real.
private fun finish(doc: PdfDocument, page: PdfDocument.Page, report: Report) {
    if (report.demo) {
        val mark = paint(96f, Red.toArgb(), bold = true).apply {
            alpha = 60
            textAlign = Paint.Align.CENTER
        }
        page.canvas.withRotation(-35f, WIDTH / 2f, HEIGHT / 2f) { drawText(report.watermark, WIDTH / 2f, HEIGHT / 2f, mark) }
    }
    doc.finishPage(page)
}

private fun style(kind: Kind, report: Report) = when (kind) {
    Kind.TITLE -> paint(20f, bold = true)
    Kind.STATUS -> paint(26f, ink(report.status).toArgb(), bold = true)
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
