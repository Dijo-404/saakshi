package saakshi.shared.earnings

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Random notification-like text never makes the parser throw, and anything it accepts is in range and in the text. */
class FuzzTest {
    private val tokens = listOf(
        "₹", "Rs", "rs.", "INR", "rupees", "/-", " ", ".", ",", "\n", "0", "1", "9", "99999999999999", "1,240.50", ".5",
        "०", "९", "௦", "௯", "１", "payout", "tip", "incentive", "deducted", "penalty", "otp", "offer", "credited",
        "ரூ", "रु", "\u0000", "\uFFFF", "\uD83D\uDE00", "\uD83D", "(", "{", "}", "\"amount\":", "\"kind\":", "NONE", "PAYOUT",
    )

    private fun text(r: Random) = buildString {
        repeat(r.nextInt(25)) { append(if (r.nextInt(5) == 0) r.nextInt(0x10000).toChar() else tokens[r.nextInt(tokens.size)]) }
    }

    @Test
    fun randomTextNeverThrows() {
        val r = Random(4)
        repeat(20_000) {
            val title = text(r)
            val body = text(r)
            for (parsed in listOf(RegexParser.parse(title, body), RegexParser.acceptLlm(text(r), title, body))) {
                assertTrue(parsed.amountPaise in 0..RegexParser.MAX_PAISE)
                if (parsed.kind != null) assertTrue(parsed.amountPaise in RegexParser.amounts(title, body))
            }
        }
    }
}
