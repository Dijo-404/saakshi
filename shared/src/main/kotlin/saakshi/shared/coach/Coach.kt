package saakshi.shared.coach

import saakshi.shared.model.IntegrityEvent
import saakshi.shared.model.IntegrityType
import saakshi.shared.scoring.Band
import saakshi.shared.scoring.Refusal
import saakshi.shared.scoring.Score
import saakshi.shared.scoring.Week
import saakshi.shared.time.Ist

/** Tip codes in priority order; args are integers only, the UI owns the words (D51). */
enum class TipCode {
    MOCK_WAIT, // args: hours left until the 24 h mock-location window clears
    CONFIRM_PENDING, // args: pending entries
    WEEKS_TO_BAND, // args: more weeks with tracked shifts until 4 are in the window
    NO_INCOME, // tracked weeks with zero or negative net income in total
    KEEP_GPS, // args: non-demo teleports, motion-mismatch minutes
    KEEP_TRACKING, // args: unwitnessed weeks
    STEADY_TO_A, // args: variation %, target %
    STEADY_TO_B, // args: variation %, target %
    WEEKS_TO_FULL, // args: more weeks until all 13 in the window are covered
    READY, // shown first when it applies, whatever its place here
}

data class Tip(val code: TipCode, val args: List<Int> = emptyList())

object Coach {
    const val MAX = 3
    const val FULL_WEEKS = 13
    const val BAND_WEEKS = 4
    private const val DAY = 86_400_000L
    private const val HOUR = 3_600_000L
    private val READY_BANDS = setOf(Band.A, Band.B)

    fun tips(
        score: Score,
        refusals: List<Refusal>,
        integrity: List<IntegrityEvent>,
        pending: Int,
        asOf: Long,
    ): List<Tip> {
        val s = score.summary
        val real = integrity.filter { !it.demo && it.time <= asOf }
        val inPeriod = real.filter { it.time >= Ist.startOf(score.from) }
        var issues = false
        val all = buildList {
            if (Refusal.MOCK_LOCATION_RECENT in refusals) {
                val last = real.filter { it.type == IntegrityType.MOCK_FIX }.maxOfOrNull { it.time }
                val left = if (last == null) 24 else ((last + DAY - asOf + HOUR - 1) / HOUR).toInt().coerceIn(1, 24)
                add(Tip(TipCode.MOCK_WAIT, listOf(left)))
            }
            if (pending > 0) add(Tip(TipCode.CONFIRM_PENDING, listOf(pending)))
            if (s.weeksCovered < BAND_WEEKS) add(Tip(TipCode.WEEKS_TO_BAND, listOf(weeksUntil(score.weeks, BAND_WEEKS))))
            // Scoring pins cv to 1000 when net income is <= 0; "changed by 100%" would mislead.
            val noIncome = s.weeksCovered > 0 && score.weeks.filter { it.activeMin > 0 }.sumOf { it.earningsPaise } <= 0
            if (noIncome) add(Tip(TipCode.NO_INCOME))
            val teleports = inPeriod.count { it.type == IntegrityType.TELEPORT }
            val mismatch = inPeriod.filter { it.type == IntegrityType.MOTION_MISMATCH }.sumOf { it.minutes }
            issues = teleports > 0 || mismatch > 0
            if (issues) add(Tip(TipCode.KEEP_GPS, listOf(teleports, mismatch)))
            if (s.unwitnessedWeeks > 0) add(Tip(TipCode.KEEP_TRACKING, listOf(s.unwitnessedWeeks)))
            // Variation shown rounded up so it never reads as already under the target.
            val pct = (s.cvPermille + 9) / 10
            if (!noIncome) when (s.stabilityBand) {
                Band.B -> add(Tip(TipCode.STEADY_TO_A, listOf(pct, 25)))
                Band.C -> add(Tip(TipCode.STEADY_TO_B, listOf(pct, 50)))
                else -> {}
            }
            if (s.weeksCovered >= BAND_WEEKS) {
                val more = weeksUntil(score.weeks, FULL_WEEKS)
                if (more > 0) add(Tip(TipCode.WEEKS_TO_FULL, listOf(more)))
            }
        }
        // Ready leads whenever a lender would see a clean passport; growth tips may follow it.
        val ready = refusals.isEmpty() && s.weeksCovered >= BAND_WEEKS && s.stabilityBand in READY_BANDS &&
            s.unwitnessedWeeks == 0 && !issues && pending == 0
        return (if (ready) listOf(Tip(TipCode.READY)) + all else all).take(MAX)
    }

    /**
     * Weeks still to work, this week included if it has no shift yet, until the rolling 13-week
     * window holds [target] covered weeks. Older weeks drop out, so a gap counts until it leaves.
     */
    fun weeksUntil(weeks: List<Week>, target: Int): Int {
        val covered = weeks.map { it.activeMin > 0 }.toMutableList()
        var more = 0
        if (covered.lastOrNull() == false) {
            covered[covered.lastIndex] = true
            more = 1
        }
        while (covered.takeLast(FULL_WEEKS).count { it } < target) {
            covered += true
            more++
        }
        return more
    }
}
