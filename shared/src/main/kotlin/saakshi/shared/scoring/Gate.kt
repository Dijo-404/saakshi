package saakshi.shared.scoring

import saakshi.shared.model.IntegrityEvent
import saakshi.shared.model.Pending

object Gate {
    fun check(
        score: Score,
        integrity: List<IntegrityEvent>,
        pending: List<Pending>,
        asOf: Long,
    ): List<Refusal> = TODO()
}
