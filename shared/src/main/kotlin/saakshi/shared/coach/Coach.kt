package saakshi.shared.coach

import saakshi.shared.model.IntegrityEvent
import saakshi.shared.model.IntegrityType
import saakshi.shared.scoring.Band
import saakshi.shared.scoring.Refusal
import saakshi.shared.scoring.Score

/** Tip codes in priority order; args are integers only, the UI owns the words (D51). */
enum class TipCode {
    MOCK_WAIT, // args: hours left until the 24 h mock-location window clears
    CONFIRM_PENDING, // args: pending entries
    WEEKS_TO_BAND, // args: more weeks with tracked shifts to reach 4
    KEEP_GPS, // args: teleports, motion-mismatch minutes
    KEEP_TRACKING, // args: unwitnessed weeks
    STEADY_TO_A, // args: variation %, target %
    STEADY_TO_B, // args: variation %, target %
    WEEKS_TO_FULL, // args: more weeks to reach 13
    READY,
}

data class Tip(val code: TipCode, val args: List<Int> = emptyList())

object Coach {
    const val MAX = 3
    const val FULL_WEEKS = 13
    const val BAND_WEEKS = 4
    private const val DAY = 86_400_000L
    private const val HOUR = 3_600_000L

    fun tips(
        score: Score,
        refusals: List<Refusal>,
        integrity: List<IntegrityEvent>,
        pending: Int,
        asOf: Long,
    ): List<Tip> {
        val s = score.summary
        val i = score.integrity
        val all = buildList {
            if (Refusal.MOCK_LOCATION_RECENT in refusals) {
                val last = integrity.filter { it.type == IntegrityType.MOCK_FIX && !it.demo && it.time <= asOf }.maxOfOrNull { it.time }
                val left = if (last == null) 24 else ((last + DAY - asOf + HOUR - 1) / HOUR).toInt().coerceIn(1, 24)
                add(Tip(TipCode.MOCK_WAIT, listOf(left)))
            }
            if (pending > 0) add(Tip(TipCode.CONFIRM_PENDING, listOf(pending)))
            if (s.weeksCovered < BAND_WEEKS) add(Tip(TipCode.WEEKS_TO_BAND, listOf(BAND_WEEKS - s.weeksCovered)))
            if (i.teleports > 0 || i.motionMismatchMin > 0) add(Tip(TipCode.KEEP_GPS, listOf(i.teleports, i.motionMismatchMin)))
            if (s.unwitnessedWeeks > 0) add(Tip(TipCode.KEEP_TRACKING, listOf(s.unwitnessedWeeks)))
            // Variation shown rounded up so it never reads as already under the target.
            val pct = (s.cvPermille + 9) / 10
            when (s.stabilityBand) {
                Band.B -> add(Tip(TipCode.STEADY_TO_A, listOf(pct, 25)))
                Band.C -> add(Tip(TipCode.STEADY_TO_B, listOf(pct, 50)))
                else -> {}
            }
            if (s.weeksCovered in BAND_WEEKS until FULL_WEEKS) add(Tip(TipCode.WEEKS_TO_FULL, listOf(FULL_WEEKS - s.weeksCovered)))
        }
        return all.take(MAX).ifEmpty { listOf(Tip(TipCode.READY)) }
    }
}
