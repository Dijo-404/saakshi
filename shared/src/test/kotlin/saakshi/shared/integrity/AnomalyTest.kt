package saakshi.shared.integrity

import org.junit.Assert.assertEquals
import org.junit.Test
import saakshi.shared.integrity.Anomalies.BACKDATE_MS
import saakshi.shared.integrity.Anomalies.SHIFT_WINDOW_MS
import saakshi.shared.model.Payout
import saakshi.shared.model.PayoutKind
import saakshi.shared.model.Segment
import saakshi.shared.model.SegmentKind
import saakshi.shared.replay.History
import saakshi.shared.scoring.Week
import saakshi.shared.time.Ist
import java.time.LocalDate

class AnomalyTest {
    private val t0 = 1_800_000_000_000L
    private val hour = 3_600_000L

    private fun pay(id: Long, time: Long, kind: PayoutKind = PayoutKind.PAYOUT, origin: String = "", demo: Boolean = false) =
        Payout(id, time, 10_000, kind, "pkg", demo, origin)

    private fun seg(id: Long, start: Long, end: Long, kind: SegmentKind = SegmentKind.RIDING) = Segment(id, start, end, kind)

    private val monday = LocalDate.of(2026, 11, 2)

    private fun weeks(vararg earn: Long) =
        earn.mapIndexed { i, e -> Week(monday.plusWeeks(i.toLong()), 600, 400, 3, e, false, emptyList(), listOf(100L + i)) }

    @Test
    fun backdatedOnlyPastThreshold() {
        val at = pay(1, t0)
        assertEquals(emptyList<Anomaly>(), Anomalies.backdated(listOf(at, pay(2, t0 - BACKDATE_MS))))
        assertEquals(
            listOf(Anomaly(AnomalyType.BACKDATED, t0 - BACKDATE_MS - 1, listOf(2, 1))),
            Anomalies.backdated(listOf(at, pay(2, t0 - BACKDATE_MS - 1))),
        )
    }

    @Test
    fun backdatedFollowsInsertionOrderNotListOrder() {
        // Recorded in date order (id 1 first), so nothing was late even if the list comes newest first.
        assertEquals(emptyList<Anomaly>(), Anomalies.backdated(listOf(pay(2, t0), pay(1, t0 - 10 * BACKDATE_MS))))
    }

    @Test
    fun backdatedSkipsRestoredAndSampleRowsAndKeepsDemo() {
        val restored = pay(2, t0 - 10 * BACKDATE_MS, origin = "abc")
        assertEquals(emptyList<Anomaly>(), Anomalies.backdated(listOf(pay(1, t0), restored)))
        val sample = Payout(2, t0 - 10 * BACKDATE_MS, 10_000, PayoutKind.PAYOUT, History.SOURCE, demo = true)
        assertEquals(emptyList<Anomaly>(), Anomalies.backdated(listOf(pay(1, t0), sample)))
        val late = pay(3, t0 - 10 * BACKDATE_MS, demo = true)
        assertEquals(listOf(Anomaly(AnomalyType.BACKDATED, late.time, listOf(3, 1), demo = true)), Anomalies.backdated(listOf(pay(1, t0), late)))
    }

    @Test
    fun payoutOnlyWorkSkipsNoShiftFlag() {
        val t0 = 1_800_000_000_000L
        assertEquals(1, Anomalies.check(listOf(pay(1, t0)), emptyList(), emptyList()).count { it.type == AnomalyType.PAYOUT_WITHOUT_SHIFT })
        assertEquals(0, Anomalies.check(listOf(pay(1, t0)), emptyList(), emptyList(), payoutOnly = true).count { it.type == AnomalyType.PAYOUT_WITHOUT_SHIFT })
    }

    @Test
    fun withoutShiftWindowBoundaries() {
        // Shift ended exactly SHIFT_WINDOW_MS before the payout: still witnessed.
        assertEquals(emptyList<Anomaly>(), Anomalies.withoutShift(listOf(pay(1, t0)), listOf(seg(7, t0 - 13 * hour, t0 - SHIFT_WINDOW_MS))))
        assertEquals(
            listOf(Anomaly(AnomalyType.PAYOUT_WITHOUT_SHIFT, t0, listOf(1))),
            Anomalies.withoutShift(listOf(pay(1, t0)), listOf(seg(7, t0 - 13 * hour, t0 - SHIFT_WINDOW_MS - 1))),
        )
        // A shift starting after the payout does not count.
        assertEquals(1, Anomalies.withoutShift(listOf(pay(1, t0)), listOf(seg(7, t0 + 1, t0 + hour))).size)
        assertEquals(emptyList<Anomaly>(), Anomalies.withoutShift(listOf(pay(1, t0)), listOf(seg(7, t0, t0 + hour))))
    }

    @Test
    fun withoutShiftIgnoresOffShiftAndDeductions() {
        val off = listOf(seg(7, t0 - hour, t0, SegmentKind.OFF_SHIFT))
        assertEquals(listOf(1L), Anomalies.withoutShift(listOf(pay(1, t0)), off).flatMap { it.ids })
        assertEquals(emptyList<Anomaly>(), Anomalies.withoutShift(listOf(pay(1, t0, PayoutKind.DEDUCTION)), emptyList()))
        assertEquals(emptyList<Anomaly>(), Anomalies.withoutShift(listOf(pay(1, t0)), listOf(seg(7, t0 - hour, t0, SegmentKind.WAITING))))
    }

    @Test
    fun jumpNeedsThreePriorWeeks() {
        assertEquals(emptyList<Anomaly>(), Anomalies.jumps(weeks(1_000, 1_000, 9_000)))
        assertEquals(
            listOf(Anomaly(AnomalyType.INCOME_JUMP, Ist.startOf(monday.plusWeeks(3)), listOf(103))),
            Anomalies.jumps(weeks(1_000, 1_000, 1_000, 3_001)),
        )
    }

    @Test
    fun jumpBoundaryIsStrictlyMoreThanFactor() {
        assertEquals(emptyList<Anomaly>(), Anomalies.jumps(weeks(1_000, 1_000, 1_000, 3_000)))
    }

    @Test
    fun jumpBaselineSkipsZeroWeeksAndUsesEvenMedian() {
        // Prior earning weeks 1000, 2000, 0 (skipped), 3000, 4000: median (2000 + 3000) / 2 = 2500, so 7501 jumps and 7500 does not.
        assertEquals(1, Anomalies.jumps(weeks(1_000, 2_000, 0, 3_000, 4_000, 7_501)).size)
        assertEquals(emptyList<Anomaly>(), Anomalies.jumps(weeks(1_000, 2_000, 0, 3_000, 4_000, 7_500)))
        // Zero weeks do not count towards the three prior weeks.
        assertEquals(emptyList<Anomaly>(), Anomalies.jumps(weeks(1_000, 0, 1_000, 9_000)))
    }

    @Test
    fun checkCombinesAllRules() {
        val payouts = listOf(pay(1, t0), pay(2, t0 - 3 * BACKDATE_MS))
        val segments = listOf(seg(9, t0 - hour, t0))
        val types = Anomalies.check(payouts, segments, weeks(1_000, 1_000, 1_000, 5_000)).map { it.type }
        assertEquals(listOf(AnomalyType.BACKDATED, AnomalyType.PAYOUT_WITHOUT_SHIFT, AnomalyType.INCOME_JUMP), types)
    }
}
