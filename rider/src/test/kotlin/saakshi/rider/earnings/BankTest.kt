package saakshi.rider.earnings

import org.junit.Assert.assertEquals
import org.junit.Test
import saakshi.rider.data.BankRow
import saakshi.rider.data.PayoutRow
import saakshi.shared.earnings.BankSms
import saakshi.shared.model.SIM_PACKAGE

class BankTest {
    private val now = 1_797_750_000_000L // 20 Dec 2026, 12:30 IST

    @Test
    fun simSampleParsesAndMatchesConfirmedN01() {
        val c = BankSms.parse(sampleBankSms(now), now)!!
        assertEquals(124_050L, c.amountPaise)
        assertEquals("4821", c.account)
        val bank = listOf(BankRow(id = 7, time = c.time, amountPaise = c.amountPaise, account = c.account, refHash = c.refHash, demo = true))
        val n01 = PayoutRow(id = 1, time = now, amountPaise = 124_050, kind = "PAYOUT", sourcePkg = SIM_PACKAGE, demo = true, dedupe = "n01")
        assertEquals(emptySet<Long>(), bankMatched(listOf(n01), bank))
        assertEquals(setOf(1L), bankMatched(listOf(n01.copy(status = PayoutRow.CONFIRMED)), bank))
    }

    @Test
    fun demoCreditNeverBacksRealPayoutAndDeductionsAreNotCounted() {
        val c = BankSms.parse(sampleBankSms(now), now)!!
        val demoCredit = BankRow(id = 7, time = c.time, amountPaise = c.amountPaise, account = c.account, refHash = c.refHash, demo = true)
        val real = PayoutRow(
            id = 2, time = now, amountPaise = 124_050, kind = "PAYOUT", sourcePkg = "com.quickbite.partner",
            status = PayoutRow.CONFIRMED, dedupe = "r1",
        )
        assertEquals(emptySet<Long>(), bankMatched(listOf(real), listOf(demoCredit)))
        assertEquals(setOf(2L), bankMatched(listOf(real), listOf(demoCredit.copy(demo = false))))
        val fee = real.copy(id = 3, kind = "DEDUCTION", dedupe = "r2")
        assertEquals(listOf(real), matchable(listOf(real, fee)))
    }
}
