package saakshi.shared.earnings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.shared.model.PayoutKind

class MergeTest {
    private val title = "Trip earnings"
    private val text = "Earnings for this trip: ₹36.00 (base ₹25 + distance ₹11)"
    private val unsure = Parsed(null, 0, false)
    private val payout36 = Parsed(PayoutKind.PAYOUT, 3600, true)

    private fun merge(regex: Parsed, llm: Parsed?) = merge(title, text, regex, llm)

    @Test
    fun confidentRegexWins() {
        val regex = Parsed(PayoutKind.TIP, 2500, true)
        assertFalse(needsLlm(regex))
        assertSame(regex, merge(regex, payout36))
    }

    @Test
    fun trapWinsAndSkipsLlm() {
        val trap = RegexParser.parse("Milestone", "Only 3 more orders to earn ₹100 extra!")
        assertTrue(trap.trap)
        assertFalse(needsLlm(trap))
        assertSame(trap, merge("Milestone", "Only 3 more orders to earn ₹100 extra!", trap, Parsed(PayoutKind.INCENTIVE, 10000, true)))
    }

    @Test
    fun severalAmountsAskTheLlm() {
        val regex = RegexParser.parse(title, text)
        assertFalse(regex.trap)
        assertTrue(needsLlm(regex))
    }

    @Test
    fun missingInvalidOrEmptyLlmKeepsRegexGuess() {
        assertSame(unsure, merge(unsure, null))
        assertSame(unsure, merge(unsure, Parsed(PayoutKind.PAYOUT, 3600, false)))
        assertSame(unsure, merge(unsure, Parsed(null, 0, true)))
        assertSame(unsure, merge(unsure, Parsed(null, 3600, true)))
        assertSame(unsure, merge(unsure, Parsed(PayoutKind.PAYOUT, 0, true)))
        assertSame(unsure, merge(unsure, Parsed(PayoutKind.PAYOUT, 5_000_001, true)))
    }

    @Test
    fun agreementIsKept() {
        assertSame(payout36, merge(Parsed(PayoutKind.PAYOUT, 3600, false), payout36))
    }

    @Test
    fun disagreementPrefersAmountInText() {
        assertSame(payout36, merge(unsure, payout36))
        assertSame(unsure, merge(unsure, Parsed(PayoutKind.PAYOUT, 3700, true)))
        val guess = Parsed(PayoutKind.PAYOUT, 2500, false)
        assertSame(guess, merge(guess, payout36))
        assertSame(guess, merge(guess, Parsed(PayoutKind.TIP, 2500, true)))
        assertEquals(payout36, merge(Parsed(PayoutKind.PAYOUT, 9900, false), payout36))
    }
}
