package saakshi.rider.voice

import saakshi.rider.data.Inputs
import saakshi.shared.model.PayoutKind
import saakshi.shared.model.SegmentKind
import saakshi.shared.scoring.Gate
import saakshi.shared.scoring.Refusal
import saakshi.shared.scoring.Scoring
import saakshi.shared.time.Ist
import saakshi.shared.voice.Intent

sealed interface Answer {
    data class Earned(val intent: Intent, val paise: Long, val demo: Boolean = false) : Answer
    data class Worked(val minutes: Long, val demo: Boolean = false) : Answer
    data class Passport(val refusal: Refusal?) : Answer
}

object Answers {
    private val ACTIVE = setOf(SegmentKind.RIDING, SegmentKind.DROP_OFF, SegmentKind.WAITING)

    fun answer(intent: Intent, inputs: Inputs, now: Long): Answer {
        val today = Ist.date(now)
        val from = when (intent) {
            Intent.EARNINGS_TODAY -> today
            Intent.EARNINGS_WEEK, Intent.HOURS_WEEK -> Ist.monday(today)
            Intent.EARNINGS_MONTH -> today.withDayOfMonth(1)
            Intent.PASSPORT_STATUS -> {
                val score = Scoring.score(inputs.segments, inputs.payouts, inputs.integrity, now)
                return Answer.Passport(Gate.check(score, inputs.integrity, inputs.pending, now).firstOrNull())
            }
        }
        val start = Ist.startOf(from)
        if (intent == Intent.HOURS_WEEK) {
            val active = inputs.segments.filter { it.kind in ACTIVE && it.end > start && it.start < now }
            val ms = active.sumOf { maxOf(0, minOf(it.end, now) - maxOf(it.start, start)) }
            return Answer.Worked(ms / 60_000, active.any { it.demo })
        }
        val inRange = inputs.payouts.filter { it.time in start..now }
        val paise = inRange.sumOf { if (it.kind == PayoutKind.DEDUCTION) -it.amountPaise else it.amountPaise }
        return Answer.Earned(intent, paise, inRange.any { it.demo })
    }
}
