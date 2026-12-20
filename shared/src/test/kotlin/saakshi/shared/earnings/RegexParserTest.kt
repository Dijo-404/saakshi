package saakshi.shared.earnings

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.shared.model.PayoutKind
import java.io.File

class RegexParserTest {
    private class Sample(val id: String, val title: String, val text: String, val kind: PayoutKind?, val paise: Long)

    private val samples = load("notifications.json")

    // Rides, logistics, home services, care and online work: every one must parse on the regex path alone.
    private val more = load("notifications_more.json")

    private fun load(name: String) = Json.parseToJsonElement(File("../samples/$name").readText())
        .jsonObject.getValue("samples").jsonArray.map { it.jsonObject }.map { s ->
            val expect = s.getValue("expect").jsonObject
            val kind = expect.getValue("kind").jsonPrimitive.content
            Sample(
                s.getValue("id").jsonPrimitive.content,
                s.getValue("title").jsonPrimitive.content,
                s.getValue("text").jsonPrimitive.content,
                if (kind == "NONE") null else PayoutKind.valueOf(kind),
                expect.getValue("amountPaise").jsonPrimitive.int.toLong(),
            )
        }

    private fun regexOnly(s: Sample): Parsed = RegexParser.parse(s.title, s.text).let { if (it.confident) it else Parsed(null, 0, false) }

    @Test
    fun allSamples() {
        assertEquals(30, samples.size)
        var correct = 0
        for (s in samples) {
            val p = RegexParser.parse(s.title, s.text)
            if (p.confident) {
                assertEquals(s.id, s.kind, p.kind)
                assertEquals(s.id, s.paise, p.amountPaise)
            }
            val r = regexOnly(s)
            if (s.kind == null) assertEquals("trap ${s.id}", null, r.kind)
            if (r.kind == s.kind && r.amountPaise == s.paise) correct++
        }
        assertTrue("regex-only $correct/30", correct >= 29)
    }

    @Test
    fun moreGigTypes() {
        assertEquals(30, more.size)
        assertTrue(more.any { it.kind == null })
        for (s in more) {
            val p = RegexParser.parse(s.title, s.text)
            assertEquals(s.id, s.kind != null, p.confident)
            assertEquals(s.id, s.kind, p.kind)
            assertEquals(s.id, s.paise, p.amountPaise)
        }
    }

    @Test
    fun hinglishDepositAndFutureAreTraps() {
        assertTrue(RegexParser.parse("Cash", "₹300 kal tak jama karna hai").trap)
        assertTrue(RegexParser.parse("ऑफ़र", "कल ₹50 बोनस मिलेंगे").trap)
        assertTrue(RegexParser.parse("बकाया", "कृपया ₹200 का भुगतान करें").trap)
    }

    @Test
    fun n07GoesToLlm() {
        val n07 = samples.single { it.id == "n07" }
        assertFalse(RegexParser.parse(n07.title, n07.text).confident)
        assertEquals(setOf(3600L, 2500L, 1100L), RegexParser.amounts(n07.title, n07.text))
    }

    @Test
    fun ridersIsNotRupees() {
        assertEquals(emptySet<Long>(), RegexParser.amounts("Hub", "50 riders 10 km away"))
        assertEquals(Parsed(null, 0, true), RegexParser.parse("Hub", "50 riders 10 km away"))
    }

    @Test
    fun ordersIsNotRupees() {
        assertEquals(setOf(2000L), RegexParser.amounts("", "multiple orders ₹20"))
        assertEquals(Parsed(PayoutKind.INCENTIVE, 2000, true), RegexParser.parse("Bonus", "Multiple orders ₹20 bonus added."))
    }

    @Test
    fun hindiDepositTrap() {
        val p = RegexParser.parse("नकद", "कृपया ₹540 कल तक जमा करें।")
        assertFalse(p.confident)
        assertEquals(null, p.kind)
    }

    @Test
    fun nativeDigits() {
        assertEquals(Parsed(PayoutKind.PAYOUT, 105000, true), RegexParser.parse("भुगतान", "₹१,०५० जमा कर दिए गए हैं।"))
        assertEquals(Parsed(PayoutKind.PAYOUT, 86000, true), RegexParser.parse("வரவு", "₹௮௬௦ வரவு"))
    }

    @Test
    fun outOfRangeIsNone() {
        assertEquals(Parsed(null, 0, true), RegexParser.parse("Payout", "₹60,000 credited"))
        assertEquals(Parsed(null, 0, true), RegexParser.parse("Payout", "₹0 credited"))
    }

    @Test
    fun llmAccepted() {
        val n07 = samples.single { it.id == "n07" }
        assertEquals(Parsed(PayoutKind.PAYOUT, 3600, true), RegexParser.acceptLlm("""{"kind":"PAYOUT","amount":"36.00"}""", n07.title, n07.text))
        assertEquals(Parsed(PayoutKind.PAYOUT, 3600, true), RegexParser.acceptLlm("""JSON: {"kind":"PAYOUT","amount":"36"}""", n07.title, n07.text))
        assertEquals(Parsed(null, 0, true), RegexParser.acceptLlm("""{"kind":"NONE","amount":"0"}""", n07.title, n07.text))
        assertEquals(Parsed(null, 0, true), RegexParser.acceptLlm("""{"kind":"NONE","amount":""}""", n07.title, n07.text))
    }

    @Test
    fun llmRejected() {
        val t = "Trip earnings"
        val x = "Earnings for this trip: ₹36.00 (base ₹25 + distance ₹11)"
        val unsure = Parsed(null, 0, false)
        assertEquals(unsure, RegexParser.acceptLlm("""{"kind":"PAYOUT","amount":"37"}""", t, x))
        assertEquals(unsure, RegexParser.acceptLlm("""{"kind":"NONE","amount":"36"}""", t, x))
        assertEquals(unsure, RegexParser.acceptLlm("""{"kind":"BONUS","amount":"36"}""", t, x))
        assertEquals(unsure, RegexParser.acceptLlm("""{"kind":"PAYOUT","amount":"36.005"}""", t, x))
        assertEquals(unsure, RegexParser.acceptLlm("""{"kind":"PAYOUT","amount":"-36"}""", t, x))
        assertEquals(unsure, RegexParser.acceptLlm("I think it is a payout", t, x))
        assertEquals(unsure, RegexParser.acceptLlm("""{"kind":"PAYOUT"""", t, x))
    }
}
