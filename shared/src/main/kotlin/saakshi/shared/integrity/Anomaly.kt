package saakshi.shared.integrity

import saakshi.shared.model.Payout
import saakshi.shared.model.PayoutKind
import saakshi.shared.model.Segment
import saakshi.shared.model.SegmentKind
import saakshi.shared.replay.History
import saakshi.shared.scoring.Week
import saakshi.shared.time.Ist

enum class AnomalyType { BACKDATED, PAYOUT_WITHOUT_SHIFT, INCOME_JUMP }

/** A soft flag for the rider and the "why" screen; it never refuses a passport and is not signed. [ids]: the events behind it. */
data class Anomaly(val type: AnomalyType, val time: Long, val ids: List<Long>, val demo: Boolean = false)

/** Rules documented in docs/anomaly.md. */
object Anomalies {
    const val BACKDATE_MS = 48 * 3_600_000L
    const val SHIFT_WINDOW_MS = 12 * 3_600_000L
    const val JUMP_FACTOR = 3L
    const val MIN_PRIOR_WEEKS = 3

    /** [payoutOnly]: the worker's capture mode records no shifts (online work), so PAYOUT_WITHOUT_SHIFT is skipped. */
    fun check(payouts: List<Payout>, segments: List<Segment>, weeks: List<Week>, payoutOnly: Boolean = false): List<Anomaly> =
        backdated(payouts) + (if (payoutOnly) emptyList() else withoutShift(payouts, segments)) + jumps(weeks)

    /**
     * No capture time is stored per payout, so insertion order (id) gives a lower bound: a payout added after one
     * dated [BACKDATE_MS] later was entered at least that late. Restored rows (origin set) and the sample history
     * ([History.SOURCE]) are skipped: both re-add old rows in bulk by design. ids: the late payout, then the later-dated one recorded before it.
     */
    fun backdated(payouts: List<Payout>): List<Anomaly> {
        var latest: Payout? = null
        return buildList {
            payouts.filter { it.origin.isEmpty() && it.sourcePkg != History.SOURCE }.sortedBy { it.id }.forEach { p ->
                val seen = latest
                if (seen != null && seen.time - p.time > BACKDATE_MS) add(Anomaly(AnomalyType.BACKDATED, p.time, listOf(p.id, seen.id), p.demo))
                if (seen == null || p.time > seen.time) latest = p
            }
        }
    }

    /** An earning (not a deduction) with no on-shift segment overlapping the [SHIFT_WINDOW_MS] before it. */
    fun withoutShift(payouts: List<Payout>, segments: List<Segment>): List<Anomaly> {
        val shifts = segments.filter { it.kind != SegmentKind.OFF_SHIFT }
        return payouts.filter { p ->
            p.kind != PayoutKind.DEDUCTION && shifts.none { it.start <= p.time && it.end >= p.time - SHIFT_WINDOW_MS }
        }.map { Anomaly(AnomalyType.PAYOUT_WITHOUT_SHIFT, it.time, listOf(it.id), it.demo) }
    }

    /** A week earning more than [JUMP_FACTOR] times the median of the earlier weeks with earnings, once there are [MIN_PRIOR_WEEKS]. */
    fun jumps(weeks: List<Week>): List<Anomaly> {
        val prior = mutableListOf<Long>()
        return buildList {
            weeks.sortedBy { it.monday }.forEach { w ->
                if (prior.size >= MIN_PRIOR_WEEKS && w.earningsPaise > JUMP_FACTOR * median(prior)) {
                    add(Anomaly(AnomalyType.INCOME_JUMP, Ist.startOf(w.monday), w.payoutIds, w.demo))
                }
                if (w.earningsPaise > 0) prior += w.earningsPaise
            }
        }
    }

    private fun median(xs: List<Long>): Long {
        val s = xs.sorted()
        val n = s.size
        return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2
    }
}
