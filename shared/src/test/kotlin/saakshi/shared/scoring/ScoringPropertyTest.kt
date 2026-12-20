package saakshi.shared.scoring

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.shared.model.IntegrityEvent
import saakshi.shared.model.IntegrityType
import saakshi.shared.model.Payout
import saakshi.shared.model.PayoutKind
import saakshi.shared.model.SIM_PACKAGE
import saakshi.shared.model.Segment
import saakshi.shared.model.SegmentKind
import saakshi.shared.time.Ist
import java.time.LocalDate
import kotlin.random.Random

/** 10,000 seeded random histories through [Scoring.score]; every week is recomputed here from the raw events. */
class ScoringPropertyTest {
    private val minute = 60_000L
    private val hour = 60 * minute
    private val day = 24 * hour
    private val active = setOf(SegmentKind.RIDING, SegmentKind.DROP_OFF, SegmentKind.WAITING)

    // Month, quarter, leap-day and year ends, where a week or a day can straddle a boundary.
    private val edges = listOf(
        LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 28), LocalDate.of(2028, 2, 29),
        LocalDate.of(2028, 3, 1), LocalDate.of(2027, 3, 31), LocalDate.of(2027, 4, 1), LocalDate.of(2027, 6, 30),
    )

    private class History(val segments: List<Segment>, val payouts: List<Payout>, val integrity: List<IntegrityEvent>, val asOf: Long)

    private fun history(r: Random): History {
        val date = if (r.nextInt(4) == 0) edges[r.nextInt(edges.size)] else LocalDate.of(2026, 1, 1).plusDays(r.nextLong(1100))
        val asOf = Ist.startOf(date) + r.nextLong(day)

        // Events from 16 weeks back to a day past asOf, so some fall before the window and some in the future.
        fun time() = when (r.nextInt(10)) {
            0 -> asOf
            1 -> Ist.startOf(Ist.monday(Ist.date(asOf)).minusWeeks(12))
            else -> asOf - r.nextLong(16 * 7 * day) + if (r.nextInt(12) == 0) r.nextLong(day) else 0
        }
        var id = 1L
        val segments = List(r.nextInt(40)) {
            val start = time()
            val length = when (r.nextInt(8)) {
                0 -> 0L
                1 -> -r.nextLong(hour) // a broken row with end before start
                2 -> r.nextLong(30 * hour) // crosses midnights and Mondays
                else -> r.nextLong(3 * hour)
            }
            Segment(
                id = id++,
                start = start,
                end = start + length,
                kind = SegmentKind.entries[r.nextInt(SegmentKind.entries.size)],
                demo = r.nextInt(5) == 0,
                distanceM = if (r.nextBoolean()) 0 else r.nextLong(1_000_001), // up to 1,000 km
                origin = if (r.nextInt(6) == 0) "other-key" else "",
            )
        }
        val payouts = List(r.nextInt(40)) {
            Payout(
                id = id++,
                time = time(),
                amountPaise = when (r.nextInt(6)) {
                    0 -> 0
                    1 -> 5_000_000 // the parser's ceiling, ₹50,000
                    else -> r.nextLong(1, 500_000)
                },
                kind = PayoutKind.entries[r.nextInt(PayoutKind.entries.size)],
                sourcePkg = if (r.nextInt(8) == 0) SIM_PACKAGE else "com.example.delivery",
                demo = r.nextInt(6) == 0,
                origin = if (r.nextInt(6) == 0) "other-key" else "",
            )
        }
        val integrity = List(r.nextInt(6)) {
            IntegrityEvent(id++, time(), IntegrityType.entries[r.nextInt(3)], r.nextInt(30), r.nextInt(5) == 0)
        }
        return History(segments, payouts, integrity, asOf)
    }

    @Test
    fun randomHistories() {
        val r = Random(20261220)
        repeat(10_000) { n ->
            val h = history(r)
            val fuel = r.nextLong(0, 1000)
            val score = Scoring.score(h.segments, h.payouts, h.integrity, h.asOf, fuel)
            try {
                check(h, score)
                assertEquals(score, Scoring.score(h.segments, h.payouts, h.integrity, h.asOf, fuel))
                val shuffled = Random(n)
                assertEquals(
                    score,
                    Scoring.score(
                        h.segments.shuffled(shuffled), h.payouts.shuffled(shuffled), h.integrity.shuffled(shuffled),
                        h.asOf, fuel,
                    ),
                )
            } catch (e: AssertionError) {
                throw AssertionError("history #$n (asOf ${h.asOf}): ${e.message}", e)
            }
        }
    }

    private fun check(h: History, score: Score) {
        val start = Ist.startOf(score.from)
        assertTrue(score.from <= score.to)
        assertEquals(Ist.date(h.asOf), score.to)
        assertTrue(score.weeks.size in 1..13)
        assertEquals(score.weeks.map { it.monday }, generateSequence(score.from) { it.plusWeeks(1) }.take(score.weeks.size).toList())

        val segById = h.segments.associateBy { it.id }
        val payById = h.payouts.associateBy { it.id }
        val counted = h.payouts.filter { it.time in start..h.asOf }
        fun signed(p: Payout) = if (p.kind == PayoutKind.DEDUCTION) -p.amountPaise else p.amountPaise
        fun isDemo(p: Payout) = p.demo || p.sourcePkg == SIM_PACKAGE

        for (w in score.weeks) {
            val from = maxOf(Ist.startOf(w.monday), start)
            val to = minOf(Ist.startOf(w.monday.plusWeeks(1)), h.asOf)
            fun overlap(s: Segment) = maxOf(0, minOf(s.end, to) - maxOf(s.start, from))
            val segs = h.segments.filter { it.kind in active && overlap(it) > 0 }
            val pays = counted.filter { Ist.monday(Ist.date(it.time)) == w.monday }

            // Every week names exactly the events it counted, and each one exists in the input.
            assertEquals(segs.map { it.id }.sorted(), w.segmentIds)
            assertEquals(pays.map { it.id }.sorted(), w.payoutIds)
            assertTrue(w.segmentIds.all { it in segById } && w.payoutIds.all { it in payById })

            assertEquals(pays.sumOf(::signed), w.earningsPaise)
            assertEquals((segs.sumOf(::overlap) / minute).toInt(), w.activeMin)
            assertEquals((segs.filter { it.kind == SegmentKind.RIDING }.sumOf(::overlap) / minute).toInt(), w.ridingMin)
            assertTrue(w.ridingMin in 0..w.activeMin && w.daysWorked in 0..7 && w.distanceM >= 0)
            assertEquals(w.earningsPaise > 0 && w.activeMin < 60, w.unwitnessed)

            // A demo or Payout Sim row marks its week, and a demo week marks the whole score.
            assertEquals(segs.any { it.demo } || pays.any(::isDemo), w.demo)
            if (w.demo) assertTrue(score.demo)
            assertEquals(segs.any { it.origin.isNotEmpty() } || pays.any { it.origin.isNotEmpty() }, w.restored)
        }

        // Each payout lands in one week, and each segment's distance share adds up across the days it spans.
        assertEquals(counted.map { it.id }.sorted(), score.weeks.flatMap { it.payoutIds }.sorted())
        assertEquals(counted.sumOf(::signed), score.weeks.sumOf { it.earningsPaise })
        val distance = h.segments.filter { it.kind in active && it.end > it.start }.sumOf { s ->
            fun share(x: Long) = s.distanceM * (x - s.start) / (s.end - s.start)
            val a = maxOf(s.start, start)
            val b = minOf(s.end, h.asOf)
            if (b > a) share(b) - share(a) else 0
        }
        assertEquals(distance, score.weeks.sumOf { it.distanceM })

        val summary = score.summary
        assertEquals(score.weeks.count { it.activeMin > 0 }, summary.weeksCovered)
        assertEquals(score.weeks.sumOf { it.daysWorked }, summary.daysWorkedTotal)
        assertEquals(score.weeks.count { it.unwitnessed }, summary.unwitnessedWeeks)
        assertTrue(summary.cvPermille >= 0 && summary.weeklyActiveMinMedian >= 0)
        assertEquals(if (summary.weeksCovered < 4) Band.INSUFFICIENT else summary.stabilityBand, summary.stabilityBand)

        val events = h.integrity.filter { it.time in start..h.asOf }
        assertEquals(events.map { it.id }.sorted(), score.integrityIds)
        assertEquals(events.filter { it.type == IntegrityType.MOTION_MISMATCH }.sumOf { it.minutes }, score.integrity.motionMismatchMin)
        if (events.any { it.demo } || counted.any(::isDemo)) assertTrue(score.demo)
        assertEquals(score.weeks.count { it.restored }, score.restored?.weeks ?: 0)
        score.expenses?.let { assertTrue(it.weeklyDistanceMedianM >= 0 && it.weeklyFuelMedianPaise >= 0) }
    }
}
