package saakshi.shared.replay

import saakshi.shared.model.Payout
import saakshi.shared.model.PayoutKind
import saakshi.shared.model.Segment
import saakshi.shared.model.SegmentKind
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.random.Random

object History {
    const val SOURCE = "in.saakshi.demo"
    private val IST: ZoneId = ZoneId.of("Asia/Kolkata")
    private const val MIN = 60_000L
    private const val WEEKS = 13L

    // Sample history has no GPS: a fixed 18 km/h while riding (300 m a minute), 0 otherwise.
    const val DEMO_M_PER_RIDING_MIN = 300L

    fun generate(now: Long): Pair<List<Segment>, List<Payout>> {
        val last = Instant.ofEpochMilli(now).atZone(IST).toLocalDate().minusDays(1)
        val first = last.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(WEEKS - 1)
        val segments = ArrayList<Segment>()
        val payouts = ArrayList<Payout>()
        generateSequence(first) { it.plusDays(1) }.takeWhile { it <= last }.forEach { day ->
            if (day.dayOfWeek != dayOff(day)) workDay(day, segments, payouts)
        }
        return segments to payouts
    }

    // Never Monday, so the week of yesterday always has data.
    private fun dayOff(day: LocalDate): DayOfWeek {
        val monday = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return DayOfWeek.of(2 + Random(monday.toEpochDay()).nextInt(6))
    }

    private fun workDay(day: LocalDate, segments: MutableList<Segment>, payouts: MutableList<Payout>) {
        val rnd = Random(day.toEpochDay())
        var t = day.atStartOfDay(IST).toInstant().toEpochMilli() + (10 * 60 + rnd.nextInt(45)) * MIN
        val orders = 16 + rnd.nextInt(5)
        var earned = 0L
        repeat(orders) { i ->
            t = add(segments, t, SegmentKind.RIDING, 12 + rnd.nextInt(10))
            t = add(segments, t, SegmentKind.DROP_OFF, 2 + rnd.nextInt(4))
            if (i < orders - 1) t = add(segments, t, SegmentKind.WAITING, 4 + rnd.nextInt(9))
            earned += (38 + rnd.nextInt(19)) * 100L
        }
        payouts += Payout(0, t + 5 * MIN, earned, PayoutKind.PAYOUT, SOURCE, demo = true)
        if (rnd.nextInt(2) == 0) payouts += Payout(0, t + 6 * MIN, 10_000, PayoutKind.INCENTIVE, SOURCE, demo = true)
        if (rnd.nextInt(3) == 0) payouts += Payout(0, t + 7 * MIN, (20 + rnd.nextInt(31)) * 100L, PayoutKind.TIP, SOURCE, demo = true)
    }

    private fun add(segments: MutableList<Segment>, start: Long, kind: SegmentKind, minutes: Int): Long {
        val end = start + minutes * MIN
        val metres = if (kind == SegmentKind.RIDING) minutes * DEMO_M_PER_RIDING_MIN else 0
        segments += Segment(0, start, end, kind, demo = true, distanceM = metres)
        return end
    }
}
