package saakshi.shared.replay

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import saakshi.shared.model.SegmentKind
import saakshi.shared.scoring.Scoring
import org.junit.Test
import saakshi.shared.model.PayoutKind

class HistoryTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private fun monday(t: Long) = Instant.ofEpochMilli(t).atZone(ist).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    @Test
    fun deterministicThirteenWeeksEndingYesterday() {
        for (day in 14..20) {
            val today = LocalDate.of(2026, 12, day)
            val now = today.atStartOfDay(ist).toInstant().toEpochMilli() + 9 * 3_600_000
            val (segments, payouts) = History.generate(now)
            assertEquals(History.generate(now), segments to payouts)
            assertEquals("$today", 13, segments.map { monday(it.start) }.toSet().size)
            assertTrue(segments.last().end < today.atStartOfDay(ist).toInstant().toEpochMilli())
            assertTrue(segments.zipWithNext().all { (a, b) -> a.end <= b.start })
            assertTrue(segments.all { it.demo && it.id == 0L } && payouts.all { it.demo && it.id == 0L && it.sourcePkg == "in.saakshi.demo" })
            assertTrue(payouts.any { it.kind == PayoutKind.INCENTIVE } && payouts.any { it.kind == PayoutKind.TIP })
            assertTrue(segments.all { it.distanceM == if (it.kind == SegmentKind.RIDING) (it.end - it.start) / 60_000 * 300 else 0 })
            assertTrue(Scoring.score(segments, payouts, emptyList(), now, fuelPaisePerKm = 350).expenses!!.weeklyFuelMedianPaise > 0)
        }
    }

    @Test
    fun steadyWeeklyIncome() {
        val now = LocalDate.of(2026, 12, 21).atStartOfDay(ist).toInstant().toEpochMilli()
        val weekly = History.generate(now).second.groupBy { monday(it.time) }.mapValues { (_, p) -> p.sumOf { it.amountPaise } }
        assertEquals(13, weekly.size)
        assertTrue(weekly.toString(), weekly.values.all { it in 480_000L..620_000L })
    }
}
