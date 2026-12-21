package saakshi.shared.scoring

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.shared.model.IntegrityEvent
import saakshi.shared.model.IntegrityType
import saakshi.shared.model.Payout
import saakshi.shared.model.PayoutKind
import saakshi.shared.model.Pending
import saakshi.shared.model.SIM_PACKAGE
import saakshi.shared.model.Segment
import saakshi.shared.model.SegmentKind
import saakshi.shared.time.Ist
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Random

class ScoringTest {
    private val today = LocalDate.of(2026, 12, 16)
    private val asOf = at(today, 12)
    private val monday = Ist.monday(today)
    private val hour = 3_600_000L

    private fun at(date: LocalDate, h: Int, m: Int = 0) =
        LocalDateTime.of(date, LocalTime.of(h, m)).atZone(Ist.ZONE).toInstant().toEpochMilli()

    private fun seg(id: Long, start: Long, minutes: Int, kind: SegmentKind = SegmentKind.RIDING, demo: Boolean = false) =
        Segment(id, start, start + minutes * 60_000L, kind, demo)

    private fun pay(id: Long, time: Long, paise: Long, kind: PayoutKind = PayoutKind.PAYOUT, demo: Boolean = false) =
        Payout(id, time, paise, kind, "com.example.delivery", demo)

    private fun pastWeeks(earnings: List<Long>, minutes: List<Int> = earnings.map { 120 }): Pair<List<Segment>, List<Payout>> {
        val segments = mutableListOf<Segment>()
        val payouts = mutableListOf<Payout>()
        earnings.forEachIndexed { i, paise ->
            val tuesday = monday.minusWeeks((earnings.size - i).toLong()).plusDays(1)
            segments += seg(i + 1L, at(tuesday, 10), minutes[i])
            payouts += pay(i + 100L, at(tuesday, 15), paise)
        }
        return segments to payouts
    }

    private fun score(segments: List<Segment>, payouts: List<Payout>, integrity: List<IntegrityEvent> = emptyList()) =
        Scoring.score(segments, payouts, integrity, asOf)

    private fun gate(score: Score, integrity: List<IntegrityEvent> = emptyList(), pending: List<Pending> = emptyList()) =
        Gate.check(score, integrity, pending, asOf)

    @Test
    fun emptyInputGivesNoHistory() {
        val s = score(emptyList(), emptyList())
        assertEquals(0, s.summary.weeksCovered)
        assertEquals(Band.INSUFFICIENT, s.summary.stabilityBand)
        assertEquals(listOf(Refusal.NO_HISTORY), gate(s))
    }

    @Test
    fun oneWeekIsInsufficient() {
        val (segs, pays) = pastWeeks(listOf(100_000))
        val s = score(segs, pays)
        assertEquals(1, s.summary.weeksCovered)
        assertEquals(Band.INSUFFICIENT, s.summary.stabilityBand)
        assertEquals(monday.minusWeeks(1), s.from)
        assertEquals(today, s.to)
        assertEquals(2, s.weeks.size)
    }

    @Test
    fun currentWeekOnlySigns() {
        val s = score(listOf(seg(1, at(today, 8), 90)), listOf(pay(2, at(today, 10), 50_000)))
        assertEquals(1, s.summary.weeksCovered)
        assertEquals(Band.INSUFFICIENT, s.summary.stabilityBand)
        assertEquals(monday, s.from)
        assertEquals(emptyList<Refusal>(), gate(s))
    }

    @Test
    fun medianOddAndEven() {
        val (oddSegs, oddPays) = pastWeeks(listOf(300, 100, 200), listOf(90, 70, 80))
        val odd = score(oddSegs, oddPays).summary
        assertEquals(200L, odd.weeklyIncomeMedianPaise)
        assertEquals(80, odd.weeklyActiveMinMedian)

        val (evenSegs, evenPays) = pastWeeks(listOf(400, 100, 300, 200), listOf(100, 70, 90, 80))
        val even = score(evenSegs, evenPays).summary
        assertEquals(200L, even.weeklyIncomeMedianPaise)
        assertEquals(80, even.weeklyActiveMinMedian)
    }

    @Test
    fun deductionLargerThanEarningsGoesNegative() {
        val tuesday = monday.minusWeeks(1).plusDays(1)
        val s = score(
            listOf(seg(1, at(tuesday, 10), 120)),
            listOf(pay(2, at(tuesday, 12), 10_000), pay(3, at(tuesday, 13), 25_000, PayoutKind.DEDUCTION)),
        )
        assertEquals(-15_000L, s.weeks.first().earningsPaise)
        assertEquals(-15_000L, s.summary.weeklyIncomeMedianPaise)
        assertEquals(-7_500L, s.summary.earningsPerActiveHourPaise)
    }

    @Test
    fun segmentAcrossWeekBoundarySplitsAtMidnight() {
        val sunday = monday.minusDays(1)
        val s = score(listOf(seg(7, at(sunday, 23, 30), 60)), emptyList())
        val (previous, current) = s.weeks.takeLast(2)
        assertEquals(30, previous.activeMin)
        assertEquals(30, current.activeMin)
        assertEquals(listOf(7L), previous.segmentIds)
        assertEquals(listOf(7L), current.segmentIds)
    }

    @Test
    fun weekMetrics() {
        val tuesday = monday.minusWeeks(1).plusDays(1)
        val s = score(
            listOf(
                seg(1, at(tuesday, 9), 50),
                seg(2, at(tuesday, 10), 15, SegmentKind.DROP_OFF),
                seg(3, at(tuesday, 11), 30, SegmentKind.OFF_SHIFT),
                seg(4, at(tuesday.plusDays(1), 9), 59, SegmentKind.WAITING),
            ),
            listOf(pay(5, at(tuesday, 12), 10_000), pay(6, at(tuesday, 13), 2_000, PayoutKind.TIP)),
        )
        val week = s.weeks.first()
        assertEquals(124, week.activeMin)
        assertEquals(50, week.ridingMin)
        assertEquals(1, week.daysWorked)
        assertEquals(12_000L, week.earningsPaise)
        assertEquals(listOf(1L, 2L, 4L), week.segmentIds)
        assertEquals(listOf(5L, 6L), week.payoutIds)
        assertEquals(12_000L * 60 / 124, s.summary.earningsPerActiveHourPaise)
    }

    @Test
    fun cvAndBands() {
        fun summaryOf(vararg paise: Long) = pastWeeks(paise.toList()).let { (a, b) -> score(a, b).summary }

        summaryOf(1_000, 1_000, 1_000, 1_000).let {
            assertEquals(0, it.cvPermille)
            assertEquals(Band.A, it.stabilityBand)
        }
        summaryOf(700, 1_300, 700, 1_300).let {
            assertEquals(300, it.cvPermille)
            assertEquals(Band.B, it.stabilityBand)
        }
        summaryOf(0, 2_000, 0, 2_000).let {
            assertEquals(1000, it.cvPermille)
            assertEquals(Band.C, it.stabilityBand)
        }
        assertEquals(1000, summaryOf(0, 0, 0, 0).cvPermille)
        assertEquals(1000, summaryOf(-500, 100, 100, 100).cvPermille)
    }

    @Test
    fun unwitnessedWeeks() {
        val (segs, pays) = pastWeeks(listOf(5_000, 5_000, 5_000), listOf(30, 120, 59))
        val orphan = pay(99, at(monday.minusWeeks(5).plusDays(2), 12), 4_000)
        val s = score(segs, pays + orphan)
        assertEquals(listOf(true, false, true, false, true, false), s.weeks.map { it.unwitnessed })
        assertEquals(3, s.summary.unwitnessedWeeks)
        assertEquals(3, s.summary.weeksCovered)
    }

    @Test
    fun atJobAddsNoActiveMinutes() {
        val tuesday = monday.minusWeeks(1).plusDays(1)
        val s = score(
            listOf(seg(1, at(tuesday, 9), 480, SegmentKind.AT_JOB), seg(2, at(tuesday, 18), 20)),
            listOf(pay(3, at(tuesday, 19), 10_000)),
        )
        val week = s.weeks.first()
        assertEquals(20, week.activeMin)
        assertEquals(listOf(2L), week.segmentIds)
        assertTrue(week.unwitnessed)
    }

    @Test
    fun mockFixWindow() {
        val (segs, pays) = pastWeeks(listOf(1_000))
        val recent = IntegrityEvent(1, asOf - 23 * hour, IntegrityType.MOCK_FIX)
        val old = IntegrityEvent(2, asOf - 25 * hour, IntegrityType.MOCK_FIX)
        val demo = IntegrityEvent(3, asOf - hour, IntegrityType.MOCK_FIX, demo = true)

        val withRecent = score(segs, pays, listOf(recent))
        assertEquals(listOf(Refusal.MOCK_LOCATION_RECENT), gate(withRecent, listOf(recent)))

        val withOld = score(segs, pays, listOf(old))
        assertEquals(emptyList<Refusal>(), gate(withOld, listOf(old)))
        assertEquals(1, withOld.integrity.mockFixes)
        assertEquals(listOf(2L), withOld.integrityIds)

        val withDemo = score(segs, pays, listOf(demo))
        assertEquals(emptyList<Refusal>(), gate(withDemo, listOf(demo)))
        assertEquals(1, withDemo.integrity.mockFixes)
    }

    @Test
    fun allFailingReasonsInOrder() {
        val mock = IntegrityEvent(1, asOf - hour, IntegrityType.MOCK_FIX)
        val s = score(emptyList(), emptyList(), listOf(mock))
        val pending = listOf(Pending(1, asOf - 8 * 24 * hour), Pending(2, asOf - hour))
        assertEquals(
            listOf(Refusal.MOCK_LOCATION_RECENT, Refusal.NO_HISTORY, Refusal.PENDING_ENTRIES),
            gate(s, listOf(mock), pending),
        )
        assertEquals(listOf(Refusal.NO_HISTORY), gate(s, emptyList(), listOf(Pending(3, asOf - 6 * 24 * hour))))
    }

    @Test
    fun integrityCounts() {
        val events = listOf(
            IntegrityEvent(1, asOf - 30 * hour, IntegrityType.TELEPORT),
            IntegrityEvent(2, asOf - 40 * hour, IntegrityType.MOTION_MISMATCH, minutes = 4),
            IntegrityEvent(3, asOf - 50 * hour, IntegrityType.MOTION_MISMATCH, minutes = 10),
            IntegrityEvent(4, asOf + hour, IntegrityType.TELEPORT),
        )
        val s = score(listOf(seg(1, at(today, 8), 90)), emptyList(), events)
        assertEquals(IntegrityCounts(mockFixes = 0, teleports = 1, motionMismatchMin = 14), s.integrity)
        assertEquals(listOf(1L, 2L, 3L), s.integrityIds)
    }

    @Test
    fun demoPropagation() {
        val (segs, pays) = pastWeeks(listOf(1_000, 2_000))
        assertFalse(score(segs, pays).demo)
        assertTrue(score(segs + seg(50, at(today, 8), 10, demo = true), pays).demo)
        assertTrue(score(segs, pays + pay(51, at(today, 9), 100, demo = true)).demo)
        assertTrue(score(segs, pays + Payout(52, at(today, 9), 100, PayoutKind.PAYOUT, SIM_PACKAGE)).demo)
        assertTrue(score(segs, pays, listOf(IntegrityEvent(53, at(today, 9), IntegrityType.TELEPORT, demo = true))).demo)
        val beforePeriod = seg(54, at(monday.minusWeeks(20), 8), 10, demo = true)
        assertFalse(score(segs + beforePeriod, pays).demo)
    }

    @Test
    fun shuffledInputsGiveIdenticalScore() {
        val (segs, pays) = pastWeeks(listOf(900, 1_200, 800, 1_500, 1_100), listOf(100, 200, 150, 90, 300))
        val extraSegs = segs + seg(20, at(monday.minusWeeks(2).plusDays(3), 9), 45, SegmentKind.WAITING)
        val extraPays = pays + pay(30, at(monday.minusWeeks(2).plusDays(3), 18), 300, PayoutKind.DEDUCTION)
        val events = listOf(
            IntegrityEvent(5, asOf - 30 * hour, IntegrityType.TELEPORT),
            IntegrityEvent(6, asOf - 60 * hour, IntegrityType.MOTION_MISMATCH, minutes = 3),
        )
        val expected = score(extraSegs, extraPays, events)
        val random = Random(42)
        repeat(5) {
            val shuffled = score(extraSegs.shuffled(random), extraPays.shuffled(random), events.shuffled(random))
            assertEquals(expected, shuffled)
        }
    }

    @Test
    fun restoredWeeksCountOtherKeysOnly() {
        val self = "selfselfselfself"
        val (segs, pays) = pastWeeks(listOf(100, 200, 300, 400))
        val restored = listOf(
            segs[0].copy(origin = "BBBBBBBBBBBBBBBB"),
            segs[1].copy(origin = self),
            segs[2],
            segs[3],
        )
        val paid = pays.mapIndexed { i, p -> if (i == 2) p.copy(origin = "AAAAAAAAAAAAAAAA") else p }
        val s = Scoring.score(restored, paid, emptyList(), asOf, self = self)
        assertEquals(Restored(2, listOf("AAAAAAAAAAAAAAAA", "BBBBBBBBBBBBBBBB")), s.restored)
        assertEquals(listOf(true, false, true, false, false), s.weeks.map { it.restored })
        assertEquals(null, Scoring.score(segs, pays, emptyList(), asOf, self = self).restored)
        // Outside the period, or an uncounted kind, never counts.
        val old = seg(90, at(monday.minusWeeks(20), 10), 60).copy(origin = "CCCCCCCCCCCCCCCC")
        val off = seg(91, at(today, 8), 60, SegmentKind.OFF_SHIFT).copy(origin = "DDDDDDDDDDDDDDDD")
        assertEquals(s.restored, Scoring.score(restored + old + off, paid, emptyList(), asOf, self = self).restored)
    }

    @Test
    fun restoredKeepsAtMostFourOrigins() {
        val (segs, pays) = pastWeeks(List(6) { 100L })
        val tagged = segs.mapIndexed { i, x -> x.copy(origin = "${'A' + i}".repeat(16)) }
        val r = Scoring.score(tagged, pays, emptyList(), asOf, self = "x").restored!!
        assertEquals(6, r.weeks)
        assertEquals(listOf("A", "B", "C", "D").map { it.repeat(16) }, r.from)
    }

    @Test
    fun weekDemoFollowsItsOwnRows() {
        val (segs, pays) = pastWeeks(listOf(100, 200))
        val s = score(listOf(segs[0].copy(demo = true), segs[1]), pays.mapIndexed { i, p -> if (i == 1) p.copy(sourcePkg = SIM_PACKAGE) else p })
        assertEquals(listOf(true, true, false), s.weeks.map { it.demo })
        assertEquals(listOf(false, false, false), score(segs, pays).weeks.map { it.demo })
    }
}
