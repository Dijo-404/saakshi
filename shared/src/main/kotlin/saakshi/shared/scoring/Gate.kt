package saakshi.shared.scoring

import saakshi.shared.model.IntegrityEvent
import saakshi.shared.model.IntegrityType
import saakshi.shared.model.Pending

object Gate {
    private const val DAY = 86_400_000L

    fun check(
        score: Score,
        integrity: List<IntegrityEvent>,
        pending: List<Pending>,
        asOf: Long,
    ): List<Refusal> = buildList {
        if (integrity.any { it.type == IntegrityType.MOCK_FIX && !it.demo && it.time > asOf - DAY && it.time <= asOf }) {
            add(Refusal.MOCK_LOCATION_RECENT)
        }
        if (score.summary.weeksCovered == 0) add(Refusal.NO_HISTORY)
        if (pending.any { asOf - it.time > 7 * DAY }) add(Refusal.PENDING_ENTRIES)
    }
}
