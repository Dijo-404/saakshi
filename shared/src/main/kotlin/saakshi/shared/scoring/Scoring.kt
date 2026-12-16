package saakshi.shared.scoring

import saakshi.shared.model.IntegrityEvent
import saakshi.shared.model.Payout
import saakshi.shared.model.Segment

object Scoring {
    fun score(
        segments: List<Segment>,
        payouts: List<Payout>,
        integrity: List<IntegrityEvent>,
        asOf: Long,
    ): Score = TODO()
}
