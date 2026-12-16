package saakshi.shared.earnings

import java.time.LocalDate
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.shared.model.PayoutKind
import saakshi.shared.time.Ist

class StatementTest {
    private fun kinds(text: String) = Statement.parse(text).map { it.kind to it.amountPaise }

    @Test
    fun balanceDecidesDirection() {
        val text = """
            Kaveri Valley Bank
            Opening balance 98,450.25
            17/11/2026 NEFT CR QUICKBITE TECH PARTNER PAYOUT WK46 3,215.50 1,01,665.75
            24/11/2026 UPI/QUICKBITE PARTNER/PENALTY ORDER CANCEL 50.00 1,01,615.75
            25/11/2026 UPI/PRIYA S/SPLIT DINNER/635220 300.00 1,01,915.75
            26/11/2026 PAYOUT REVERSAL WK46 3,215.50 98,700.25
            Totals 3,265.50 3,515.50
        """.trimIndent()
        assertEquals(
            listOf(PayoutKind.PAYOUT to 321_550L, PayoutKind.DEDUCTION to 5_000L, PayoutKind.DEDUCTION to 321_550L),
            kinds(text),
        )
    }

    @Test
    fun suffixesSpacingAndValueDates() {
        val text = """
            02-Dec-26    02-Dec-26    UPI/ZIPKART   RIDER/INCENTIVE        450.00 Cr        12,000.00 Cr
            03-Dec-26    03-Dec-26    UPI/RIDENOW/PENALTY                     50.00 (Dr)      11,950.00 Cr
            04 Dec 2026  UPI/QUICKBITE/CUSTOMER TIP${' '}${' '}30.00 CR 11,980.00 CR
        """.trimIndent()
        val entries = Statement.parse(text)
        assertEquals(
            listOf(PayoutKind.INCENTIVE to 45_000L, PayoutKind.DEDUCTION to 5_000L, PayoutKind.TIP to 3_000L),
            entries.map { it.kind to it.amountPaise },
        )
        assertEquals("UPI/ZIPKART RIDER/INCENTIVE", entries[0].description)
    }

    @Test
    fun debitCreditColumnsWithZeros() {
        val text = """
            05/12/2026 IMPS ZIPKART LOGISTICS WEEKLY SETTLEMENT 0.00 5,860.00 17,810.00
            06/12/2026 UPI/RIDENOW/COMMISSION DEDUCTION 22.40 0.00 17,787.60
            07/12/2026 UPI/RIDENOW/EARNINGS 0.00 0.00 17,787.60
        """.trimIndent()
        assertEquals(listOf(PayoutKind.PAYOUT to 586_000L, PayoutKind.DEDUCTION to 2_240L), kinds(text))
    }

    @Test
    fun keywordsGuessWhenNothingElseTells() {
        val text = """
            30.11.2026 UPI/RIDENOW/PEAK HOUR BONUS/880142 120.00
            09/12/2026 UPI/RIDENOW/COMMISSION DEDUCTION 22.40
            10/12/2026 NEFT CR RIDENOW DRIVER EARNINGS 1,950.00 5,000.00
        """.trimIndent()
        assertEquals(
            listOf(PayoutKind.INCENTIVE to 12_000L, PayoutKind.DEDUCTION to 2_240L, PayoutKind.PAYOUT to 195_000L),
            kinds(text),
        )
    }

    @Test
    fun ignoresUnrelatedAndInvalidRows() {
        val text = """
            10/12/2026 CREDIT INTEREST 38.00 1,12,409.90
            11/12/2026 ATM WDL KILPAUK BRANCH 2,000.00 1,10,409.90
            31/02/2026 QUICKBITE PAYOUT 500.00 1,10,909.90
            12/12/2026 QUICKBITE PAYOUT 500 FOR WK49
            13/12/2026 QUICKBITE PAYOUT 60,000.00 1,70,909.90
            Payout summary for 14.12.2026 1,240.50
        """.trimIndent()
        assertTrue(Statement.parse(text).isEmpty())
    }

    @Test
    fun timeIsIstNoonOfRowDate() {
        val entry = Statement.parse("17/11/2026 QUICKBITE PARTNER PAYOUT 1,240.50 Cr").single()
        assertEquals(ZonedDateTime.of(2026, 11, 17, 12, 0, 0, 0, Ist.ZONE).toInstant().toEpochMilli(), entry.time)
        assertEquals(124_050L, entry.amountPaise)
    }

    @Test
    fun leadingSerialNumberIsNotADate() {
        val entries = Statement.parse("1 01/12/2026 QUICKBITE PARTNER PAYOUT 1,240.50 Cr")
        assertTrue(entries.all { Ist.date(it.time) == LocalDate.of(2026, 12, 1) })
    }

    @Test
    fun readsAmountAfterRupeePrefix() {
        val entry = Statement.parse("17/11/2026 QUICKBITE PARTNER PAYOUT Rs.1,240.50").single()
        assertEquals(PayoutKind.PAYOUT to 124_050L, entry.kind to entry.amountPaise)
    }
}
