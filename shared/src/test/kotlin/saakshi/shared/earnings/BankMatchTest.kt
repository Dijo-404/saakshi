package saakshi.shared.earnings

import org.junit.Assert.assertEquals
import org.junit.Test
import saakshi.shared.model.Payout
import saakshi.shared.model.PayoutKind
import saakshi.shared.time.Ist
import java.time.LocalDate

class BankMatchTest {
    private val day0 = LocalDate.of(2026, 12, 14)
    private fun at(days: Long, hour: Int = 18) = Ist.startOf(day0.plusDays(days)) + hour * 3_600_000L
    private fun payout(id: Long, paise: Long, days: Long, kind: PayoutKind = PayoutKind.PAYOUT) =
        Payout(id, at(days), paise, kind, "com.quickbite.partner")
    private fun credit(id: Long, paise: Long, days: Long) = BankCredit(Ist.startOf(day0.plusDays(days)), paise, "4821", "h$id", true, id)

    @Test
    fun sameDayAndUpToThreeDaysLater() {
        val payouts = listOf(payout(1, 124_050, 0))
        assertEquals(mapOf(1L to 10L), BankMatch.match(payouts, listOf(credit(10, 124_050, 0))))
        assertEquals(mapOf(1L to 10L), BankMatch.match(payouts, listOf(credit(10, 124_050, 3))))
        assertEquals(emptyMap<Long, Long>(), BankMatch.match(payouts, listOf(credit(10, 124_050, 4))))
        assertEquals(emptyMap<Long, Long>(), BankMatch.match(payouts, listOf(credit(10, 124_050, -1))))
    }

    @Test
    fun exactPaiseOnly() {
        val payouts = listOf(payout(1, 124_050, 0))
        assertEquals(emptyMap<Long, Long>(), BankMatch.match(payouts, listOf(credit(10, 124_000, 0))))
        assertEquals(emptyMap<Long, Long>(), BankMatch.match(payouts, listOf(credit(10, 124_051, 0))))
    }

    @Test
    fun oneCreditBacksOnePayout() {
        val payouts = listOf(payout(1, 50_000, 0), payout(2, 50_000, 1))
        assertEquals(mapOf(1L to 10L), BankMatch.match(payouts, listOf(credit(10, 50_000, 1))))
        assertEquals(mapOf(1L to 10L, 2L to 11L), BankMatch.match(payouts, listOf(credit(11, 50_000, 2), credit(10, 50_000, 1))))
    }

    @Test
    fun earliestFirstKeepsLaterPayoutMatchable() {
        // Credit on day 3 fits both payouts; giving it to the day-0 one leaves day 5 for the day-4 payout.
        val payouts = listOf(payout(1, 20_000, 0), payout(2, 20_000, 3))
        assertEquals(mapOf(1L to 10L, 2L to 11L), BankMatch.match(payouts, listOf(credit(10, 20_000, 3), credit(11, 20_000, 5))))
    }

    @Test
    fun deductionsNeverMatch() {
        val payouts = listOf(payout(1, 7_500, 0, PayoutKind.DEDUCTION))
        assertEquals(emptyMap<Long, Long>(), BankMatch.match(payouts, listOf(credit(10, 7_500, 0))))
    }
}
