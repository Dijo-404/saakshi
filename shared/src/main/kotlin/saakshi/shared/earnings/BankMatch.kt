package saakshi.shared.earnings

import saakshi.shared.model.Payout
import saakshi.shared.model.PayoutKind
import saakshi.shared.time.Ist

/**
 * Links bank credits to confirmed payouts: same amount to the paisa (no tolerance: a payout notice and the bank
 * credit carry the same figure), and the credit's IST day from the payout's day up to [WINDOW_DAYS] later
 * (NEFT/IMPS settle T+0 to T+3). Each credit backs at most one payout and each payout at most one credit.
 * Deductions are never matched. Greedy by time: all windows have the same length, so earliest-first is maximal.
 */
object BankMatch {
    const val WINDOW_DAYS = 3L

    /** Payout id to the id of the credit that backs it. */
    fun match(payouts: List<Payout>, credits: List<BankCredit>): Map<Long, Long> {
        val open = payouts.filter { it.kind != PayoutKind.DEDUCTION }.sortedWith(compareBy({ it.time }, { it.id })).toMutableList()
        val matched = LinkedHashMap<Long, Long>()
        for (c in credits.sortedWith(compareBy({ it.time }, { it.id }))) {
            val day = Ist.date(c.time)
            val p = open.firstOrNull {
                val from = Ist.date(it.time)
                it.amountPaise == c.amountPaise && !day.isBefore(from) && !day.isAfter(from.plusDays(WINDOW_DAYS))
            } ?: continue
            open.remove(p)
            matched[p.id] = c.id
        }
        return matched
    }
}
