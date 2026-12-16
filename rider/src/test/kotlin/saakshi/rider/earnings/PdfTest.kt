package saakshi.rider.earnings

import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.rider.data.PayoutRow
import saakshi.shared.earnings.Statement
import saakshi.shared.model.PayoutKind
import saakshi.shared.time.Ist
import java.io.File
import java.time.LocalDate

class PdfTest {
    private val text = PDDocument.load(File("../samples/statement.pdf")).use { doc ->
        PDFTextStripper().apply { sortByPosition = true }.getText(doc)
    }
    private val entries = Statement.parse(text)

    @Test
    fun sampleStatementKeepsOnlyPlatformRows() {
        val expected = listOf(
            "2026-11-17" to (PayoutKind.PAYOUT to 321_550L),
            "2026-11-18" to (PayoutKind.INCENTIVE to 45_000L),
            "2026-11-21" to (PayoutKind.PAYOUT to 586_000L),
            "2026-11-23" to (PayoutKind.PAYOUT to 218_400L),
            "2026-11-24" to (PayoutKind.DEDUCTION to 5_000L),
            "2026-11-28" to (PayoutKind.PAYOUT to 441_000L),
            "2026-11-30" to (PayoutKind.INCENTIVE to 12_000L),
            "2026-12-02" to (PayoutKind.TIP to 3_000L),
            "2026-12-03" to (PayoutKind.PAYOUT to 612_575L),
            "2026-12-05" to (PayoutKind.PAYOUT to 124_050L),
            "2026-12-07" to (PayoutKind.INCENTIVE to 6_500L),
            "2026-12-08" to (PayoutKind.PAYOUT to 195_000L),
            "2026-12-09" to (PayoutKind.DEDUCTION to 2_240L),
            "2026-12-12" to (PayoutKind.PAYOUT to 398_000L),
        ).map { (day, money) -> LocalDate.parse(day) to money }
        assertEquals(expected, entries.map { Ist.date(it.time) to (it.kind to it.amountPaise) })
    }

    @Test
    fun pendingRowsHideNarrationAndDedupe() {
        val demo = SAMPLE_MARKER in text
        assertTrue(demo)
        val rows = pendingRows(entries + entries.first(), demo)
        assertTrue(rows.all { it.status == PayoutRow.PENDING && it.sourcePkg == STATEMENT_SOURCE && it.demo && !it.manual })
        assertFalse(pendingRows(entries, false).any { it.demo })
        assertEquals(rows.size, rows.map { it.dedupe }.toSet().size)
        assertEquals(rows.map { it.dedupe }, pendingRows(entries + entries.first(), demo).map { it.dedupe })
        assertFalse(rows.any { row -> entries.any { it.description in row.dedupe } })
    }

    @Test
    fun marksAmountsAlreadyRecordedElsewhere() {
        val day = 86_400_000L
        val e = entries[9]
        fun row(time: Long, paise: Long = e.amountPaise, source: String = "com.quickbite", status: String = PayoutRow.CONFIRMED) =
            PayoutRow(time = time, amountPaise = paise, kind = "PAYOUT", sourcePkg = source, status = status, dedupe = "$time|$source|$status")
        assertEquals(setOf(9), recorded(entries, listOf(row(e.time - day))))
        assertEquals(setOf(9), recorded(entries, listOf(row(e.time + day, status = PayoutRow.PENDING))))
        assertEquals(emptySet<Int>(), recorded(entries, listOf(row(e.time + 2 * day))))
        assertEquals(emptySet<Int>(), recorded(entries, listOf(row(e.time, paise = e.amountPaise + 1))))
        assertEquals(emptySet<Int>(), recorded(entries, listOf(row(e.time, status = PayoutRow.REJECTED))))
        assertEquals(emptySet<Int>(), recorded(entries, listOf(row(e.time, source = STATEMENT_SOURCE))))
    }
}
