package saakshi.shared.scoring

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import saakshi.shared.model.Payout
import saakshi.shared.model.PayoutKind
import saakshi.shared.model.Segment
import saakshi.shared.model.SegmentKind
import saakshi.shared.time.Ist
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class FuelTest {
    private val today = LocalDate.of(2026, 12, 16)
    private val asOf = at(today, 12)
    private val monday = Ist.monday(today)

    private fun at(date: LocalDate, h: Int, m: Int = 0) =
        LocalDateTime.of(date, LocalTime.of(h, m)).atZone(Ist.ZONE).toInstant().toEpochMilli()

    private fun seg(id: Long, start: Long, minutes: Int, metres: Long, kind: SegmentKind = SegmentKind.RIDING) =
        Segment(id, start, start + minutes * 60_000L, kind, distanceM = metres)

    @Test
    fun parsesRupeesByString() {
        assertEquals(0L, Fuel.parse(""))
        assertEquals(0L, Fuel.parse("  "))
        assertEquals(350L, Fuel.parse("3.5"))
        assertEquals(350L, Fuel.parse("3.50"))
        assertEquals(305L, Fuel.parse("3.05"))
        assertEquals(400L, Fuel.parse("₹4"))
        assertEquals(1L, Fuel.parse("0.01"))
        assertEquals(10_000L, Fuel.parse("100"))
        listOf("3.505", "-1", "1e2", "3,5", ".5", "abc", "100.01", "1000").forEach { assertNull(it, Fuel.parse(it)) }
    }

    @Test
    fun formatsBackForTheField() {
        assertEquals("", Fuel.format(0))
        assertEquals("3.50", Fuel.format(350))
        assertEquals("0.05", Fuel.format(5))
        assertEquals(350L, Fuel.parse(Fuel.format(350)))
    }

    @Test
    fun fuelTruncates() {
        assertEquals(18_200L, Fuel.paise(52_000, 350))
        assertEquals(0L, Fuel.paise(2, 350))
        assertEquals(3L, Fuel.paise(1_001, 3))
    }

    @Test
    fun distanceSumsPerWeekAndSplitsAtMidnightByTime() {
        val sunday = monday.minusDays(1)
        val segments = listOf(
            seg(1, at(sunday, 23, 30), 60, 9_001),
            seg(2, at(monday, 10), 30, 5_000),
            seg(3, at(monday, 11), 10, 400, SegmentKind.WAITING),
            seg(4, at(monday, 12), 30, 7_000, SegmentKind.OFF_SHIFT),
        )
        val weeks = Scoring.score(segments, emptyList(), emptyList(), asOf).weeks.associateBy { it.monday }
        assertEquals(4_500L, weeks.getValue(monday.minusWeeks(1)).distanceM)
        assertEquals(4_501L + 5_000 + 400, weeks.getValue(monday).distanceM)
    }

    @Test
    fun noRateNoExpenses() {
        assertNull(Scoring.score(listOf(seg(1, at(today, 9), 60, 10_000)), emptyList(), emptyList(), asOf).expenses)
        assertNull(Fuel.expenses(emptyList(), -1))
    }

    @Test
    fun mediansOverCoveredWeeks() {
        // Three past weeks: 20, 40, 30 km and ₹3,000, ₹5,000, ₹4,000; a week with pay but no work is not covered.
        val km = listOf(20_000L, 40_000, 30_000)
        val pay = listOf(300_000L, 500_000, 400_000)
        val segments = km.mapIndexed { i, m -> seg(i + 1L, at(monday.minusWeeks(3L - i).plusDays(1), 10), 120, m) }
        val payouts = pay.mapIndexed { i, p -> Payout(i + 10L, at(monday.minusWeeks(3L - i).plusDays(1), 15), p, PayoutKind.PAYOUT, "x") } +
            Payout(99, at(monday.minusWeeks(5).plusDays(1), 15), 900_000, PayoutKind.PAYOUT, "x")
        val e = Scoring.score(segments, payouts, emptyList(), asOf, fuelPaisePerKm = 350).expenses!!
        assertEquals(350L, e.fuelPaisePerKm)
        assertEquals(30_000L, e.weeklyDistanceMedianM)
        assertEquals(10_500L, e.weeklyFuelMedianPaise)
        // Net weeks: 293,000, 486,000, 389,500 → median 389,500.
        assertEquals(389_500L, e.weeklyNetMedianPaise)
        // The fuel median is the fuel of the median distance, so it adds nothing a lender could not work out.
        assertEquals(Fuel.paise(e.weeklyDistanceMedianM, 350), e.weeklyFuelMedianPaise)
    }

    @Test
    fun evenCountUsesLowerMedianAndNetCanGoNegative() {
        val weeks = listOf(10_000L to 1_000L, 30_000L to 2_000L).mapIndexed { i, (m, earned) ->
            Week(monday.minusWeeks(i.toLong()), 60, 60, 1, earned, false, emptyList(), emptyList(), distanceM = m)
        }
        val e = Fuel.expenses(weeks, 1_000)!!
        assertEquals(10_000L, e.weeklyDistanceMedianM)
        assertEquals(10_000L, e.weeklyFuelMedianPaise)
        assertEquals(-28_000L, e.weeklyNetMedianPaise)
    }
}
