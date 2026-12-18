package saakshi.rider.earnings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.rider.data.PayoutRow
import saakshi.shared.time.Ist
import java.time.LocalDate

class LedgerTest {
    @Test
    fun dedupeIsStableAndHidesText() {
        val pkg = "com.quickbite.partner"
        val sbn = "0|com.quickbite.partner|7|null|10123"
        val key = dedupe(pkg, sbn, 1_000L, "Payout", "₹1,240.50 credited")
        assertEquals(key, dedupe(pkg, sbn, 1_000L, "Payout", "₹1,240.50 credited"))
        assertTrue(key.matches(Regex("com\\.quickbite\\.partner\\|0\\|com\\.quickbite\\.partner\\|7\\|null\\|10123\\|1000\\|[0-9a-f]{64}")))
        assertNotEquals(key, dedupe(pkg, "0|com.quickbite.partner|8|null|10123", 1_000L, "Payout", "₹1,240.50 credited"))
        assertNotEquals(key, dedupe(pkg, sbn, 1_001L, "Payout", "₹1,240.50 credited"))
        assertNotEquals(key, dedupe(pkg, sbn, 1_000L, "Payout", "₹1,240.60 credited"))
    }

    @Test
    fun groupsByIstWeekWithDeductionsSubtracted() {
        fun row(id: Long, day: LocalDate, paise: Long, kind: String = "PAYOUT") =
            PayoutRow(id = id, time = Ist.startOf(day) + 60_000, amountPaise = paise, kind = kind, sourcePkg = "x", dedupe = "$id")
        val monday = LocalDate.of(2026, 12, 14)
        val weeks = weeks(
            listOf(
                row(1, monday.minusDays(1), 10_000),
                row(2, monday, 50_000),
                row(3, monday.plusDays(6), 2_000, "DEDUCTION"),
                row(4, monday.plusDays(2), 3_000, "TIP"),
            ),
        )
        assertEquals(listOf(monday, monday.minusWeeks(1)), weeks.map { it.monday })
        assertEquals(51_000L, weeks[0].totalPaise)
        assertEquals(listOf(3L, 4L, 2L), weeks[0].rows.map { it.id })
        assertEquals(10_000L, weeks[1].totalPaise)
    }

    @Test
    fun barsCoverThirteenIstWeeksEndingThisWeek() {
        fun row(id: Long, day: LocalDate, paise: Long, kind: String = "PAYOUT", demo: Boolean = false) =
            PayoutRow(id = id, time = Ist.startOf(day) + 60_000, amountPaise = paise, kind = kind, sourcePkg = "x", dedupe = "$id", demo = demo)
        val today = LocalDate.of(2026, 12, 18)
        val monday = LocalDate.of(2026, 12, 14)
        val bars = bars(
            listOf(
                row(1, monday, 50_000),
                row(2, monday.plusDays(1), 1_000, demo = true),
                row(3, monday.minusWeeks(2), 2_000),
                row(4, monday.minusWeeks(2), 5_000, "DEDUCTION"),
                row(5, monday.minusWeeks(13), 9_000),
            ),
            today,
        )
        assertEquals(CHART_WEEKS, bars.size)
        assertEquals(monday.minusWeeks(12), bars.first().monday)
        assertEquals(Bar(monday, 51_000, true), bars.last())
        assertEquals(Bar(monday.minusWeeks(2), -3_000, false), bars[10])
        assertEquals(0L, bars[11].netPaise)
        assertEquals(51_000L - 3_000, bars.sumOf { it.netPaise })
    }
}
