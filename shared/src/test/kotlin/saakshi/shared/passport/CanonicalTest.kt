package saakshi.shared.passport

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CanonicalTest {
    @Test
    fun payloadGolden() {
        val expected = """{"app":{"pkg":"in.saakshi.rider","ver":"0.2.0"},"demo":false,"id":"PSP-7Q2K9M",""" +
            """"integrity":{"mockFixes":0,"motionMismatchMin":14,"teleports":1},"issuedAt":1797483600000,""" +
            """"period":{"from":"2026-09-21","to":"2026-12-17"},"subject":"${Fixtures.payload().subject}",""" +
            """"summary":{"cvPermille":312,"daysWorkedTotal":74,"earningsPerActiveHourPaise":10384,"stabilityBand":"B",""" +
            """"unwitnessedWeeks":0,"weeklyActiveMinMedian":3120,"weeklyIncomeMedianPaise":540000,"weeksCovered":12},"v":1}"""
        assertEquals(expected, Canonical.encode(Passport.json(Fixtures.payload())))
    }

    @Test
    fun stringsFollowRfc8785() {
        val text = "q\" b\\ s/ \b\u000c\n\r\t \u0001\u001f ₹ é \u007f"
        assertEquals("\"q\\\" b\\\\ s/ \\b\\f\\n\\r\\t \\u0001\\u001f ₹ é \u007f\"", Canonical.encode(JsonPrimitive(text)))
    }

    @Test
    fun keysSortByCodePoint() {
        val obj = JsonObject(listOf("b", "a", "\uFFFF", "\uD83D\uDE00", "B", "aa").associateWith { JsonPrimitive(1) })
        assertEquals("""{"B":1,"a":1,"aa":1,"b":1,"${"\uFFFF"}":1,"${"\uD83D\uDE00"}":1}""", Canonical.encode(obj))
    }

    @Test
    fun encodeRejectsFloatsAndNulls() {
        assertThrows(IllegalArgumentException::class.java) { Canonical.encode(JsonPrimitive(1.5)) }
        assertThrows(IllegalArgumentException::class.java) { Canonical.encode(JsonPrimitive(1e3)) }
        assertThrows(IllegalArgumentException::class.java) { Canonical.encode(JsonArray(listOf(JsonNull))) }
        assertThrows(IllegalArgumentException::class.java) { Canonical.encode(JsonPrimitive((1L shl 53) + 1)) }
    }

    @Test
    fun parseRoundTrips() {
        val text = """{"a":[1,-2,true,false,"x\"\u00e9\ud83d\ude00"],"b":{},"c":9007199254740992}"""
        val parsed = Canonical.parse(text)
        assertEquals(JsonPrimitive(9007199254740992L), (parsed as JsonObject)["c"])
        assertEquals(Canonical.parse(Canonical.encode(parsed)), parsed)
        assertEquals(parsed, Canonical.parse(" {\n \"c\" : 9007199254740992 , \"b\":{ }, \"a\":[1,-2,true,false,\"x\\\"é😀\"]}\n"))
    }

    @Test
    fun parseIsStrict() {
        listOf(
            "1.0", "1e3", "1E3", "-0.5", "9007199254740993", "-9007199254740993", "01", "+1", "null",
            """{"a":1,"a":2}""", """{"a":1}x""", """{"a":1,}""", "[1,]", "\"a\u0001\"", "\"\\x\"", "", "{",
        ).forEach { bad ->
            assertThrows(bad, IllegalArgumentException::class.java) { Canonical.parse(bad) }
        }
    }
}
