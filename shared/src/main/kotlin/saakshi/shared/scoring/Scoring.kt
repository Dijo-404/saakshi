package saakshi.shared.scoring

import saakshi.shared.model.IntegrityEvent
import saakshi.shared.model.IntegrityType
import saakshi.shared.model.Payout
import saakshi.shared.model.PayoutKind
import saakshi.shared.model.SIM_PACKAGE
import saakshi.shared.model.Segment
import saakshi.shared.model.SegmentKind
import saakshi.shared.time.Ist
import java.math.BigInteger
import java.time.LocalDate
import java.util.TreeMap
import java.util.TreeSet

object Scoring {
    private const val MINUTE = 60_000L

    /** AT_JOB is left out: a phone lying still under an unsigned work profile is not evidence of work. */
    val ACTIVE = setOf(SegmentKind.RIDING, SegmentKind.DROP_OFF, SegmentKind.WAITING)

    private class Acc {
        var activeMs = 0L
        var ridingMs = 0L
        var earnings = 0L
        var distanceM = 0L
        var demo = false
        var restored = false
        val dayMs = TreeMap<LocalDate, Long>()
        val segmentIds = TreeSet<Long>()
        val payoutIds = TreeSet<Long>()
    }

    fun score(
        segments: List<Segment>,
        payouts: List<Payout>,
        integrity: List<IntegrityEvent>,
        asOf: Long,
        fuelPaisePerKm: Long = 0,
        self: String = "",
    ): Score {
        val to = Ist.date(asOf)
        val last = Ist.monday(to)
        val earliest = (segments.map { it.start } + payouts.map { it.time }).filter { it <= asOf }.minOrNull()
        val from = maxOf(last.minusWeeks(12), earliest?.let { Ist.monday(Ist.date(it)) } ?: last)
        val start = Ist.startOf(from)
        val weeks = generateSequence(from) { it.plusWeeks(1) }.takeWhile { it <= last }.associateWith { Acc() }
        val origins = TreeSet<String>()

        // A row counts as restored when another key's backup brought it here.
        fun mark(acc: Acc, demo: Boolean, origin: String) {
            if (demo) acc.demo = true
            if (origin.isNotEmpty() && origin != self) {
                acc.restored = true
                origins += origin
            }
        }

        for (s in segments) {
            if (s.kind !in ACTIVE) continue
            var t = maxOf(s.start, start)
            val end = minOf(s.end, asOf)

            // Distance shares follow time; cumulative shares make a whole segment's parts add up exactly.
            fun share(x: Long) = if (s.end <= s.start) 0 else s.distanceM * (x - s.start) / (s.end - s.start)
            while (t < end) {
                val day = Ist.date(t)
                val next = minOf(end, Ist.startOf(day.plusDays(1)))
                val acc = weeks.getValue(Ist.monday(day))
                acc.activeMs += next - t
                if (s.kind == SegmentKind.RIDING) acc.ridingMs += next - t
                acc.dayMs.merge(day, next - t, Long::plus)
                acc.distanceM += share(next) - share(t)
                acc.segmentIds += s.id
                mark(acc, s.demo, s.origin)
                t = next
            }
        }
        val inPeriod = payouts.filter { it.time in start..asOf }
        for (p in inPeriod) {
            val acc = weeks.getValue(Ist.monday(Ist.date(p.time)))
            acc.earnings += if (p.kind == PayoutKind.DEDUCTION) -p.amountPaise else p.amountPaise
            acc.payoutIds += p.id
            mark(acc, p.demo || p.sourcePkg == SIM_PACKAGE, p.origin)
        }

        val rows = weeks.map { (monday, acc) ->
            val active = (acc.activeMs / MINUTE).toInt()
            Week(
                monday = monday,
                activeMin = active,
                ridingMin = (acc.ridingMs / MINUTE).toInt(),
                daysWorked = acc.dayMs.values.count { it / MINUTE >= 60 },
                earningsPaise = acc.earnings,
                unwitnessed = acc.earnings > 0 && active < 60,
                segmentIds = acc.segmentIds.toList(),
                payoutIds = acc.payoutIds.toList(),
                distanceM = acc.distanceM,
                demo = acc.demo,
                restored = acc.restored,
            )
        }
        val events = integrity.filter { it.time in start..asOf }
        return Score(
            from = from,
            to = to,
            weeks = rows,
            summary = summary(rows),
            integrity = IntegrityCounts(
                mockFixes = events.count { it.type == IntegrityType.MOCK_FIX },
                teleports = events.count { it.type == IntegrityType.TELEPORT },
                motionMismatchMin = events.filter { it.type == IntegrityType.MOTION_MISMATCH }.sumOf { it.minutes },
            ),
            demo = segments.any { it.demo && it.end > start && it.start <= asOf } ||
                inPeriod.any { it.demo || it.sourcePkg == SIM_PACKAGE } ||
                events.any { it.demo },
            integrityIds = events.map { it.id }.sorted(),
            expenses = Fuel.expenses(rows, fuelPaisePerKm),
            restored = rows.count { it.restored }.takeIf { it > 0 }?.let { Restored(it, origins.take(Restored.MAX_FROM)) },
        )
    }

    private fun summary(weeks: List<Week>): Summary {
        val covered = weeks.filter { it.activeMin > 0 }
        val earnings = covered.map { it.earningsPaise }
        val minutes = covered.sumOf { it.activeMin.toLong() }
        val cv = cv(earnings)
        return Summary(
            weeksCovered = covered.size,
            weeklyIncomeMedianPaise = earnings.sorted().getOrElse((covered.size - 1) / 2) { 0 },
            weeklyActiveMinMedian = covered.map { it.activeMin }.sorted().getOrElse((covered.size - 1) / 2) { 0 },
            daysWorkedTotal = weeks.sumOf { it.daysWorked },
            earningsPerActiveHourPaise = if (minutes == 0L) 0 else earnings.sum() * 60 / minutes,
            cvPermille = cv,
            stabilityBand = when {
                covered.size < 4 -> Band.INSUFFICIENT
                cv < 250 -> Band.A
                cv < 500 -> Band.B
                else -> Band.C
            },
            unwitnessedWeeks = weeks.count { it.unwitnessed },
        )
    }

    private fun cv(xs: List<Long>): Int {
        val big = xs.map(BigInteger::valueOf)
        val s = big.fold(BigInteger.ZERO, BigInteger::add)
        if (s.signum() <= 0) return 1000
        val q = big.fold(BigInteger.ZERO) { acc, x -> acc + x * x }
        val d = BigInteger.valueOf(xs.size.toLong()) * q - s * s
        val cv = ((BigInteger.valueOf(4_000_000) * d).sqrt() + s) / (BigInteger.TWO * s)
        return cv.min(BigInteger.valueOf(Int.MAX_VALUE.toLong())).toInt()
    }
}
