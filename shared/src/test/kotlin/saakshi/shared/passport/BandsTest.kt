package saakshi.shared.passport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import saakshi.shared.scoring.Bounds

class BandsTest {
    @Test
    fun table() {
        assertEquals(9, Bands.ALL.size)
        assertEquals(Bounds(max = 200_000), Bands.ALL.first())
        assertEquals(Bounds(min = 1_500_000), Bands.ALL.last())
        assertEquals(Bounds(600_000, 800_000), Bands.ALL[5])
    }

    @Test
    fun edges() {
        assertEquals(Bounds(max = 200_000), Bands.of(-50_000))
        assertEquals(Bounds(max = 200_000), Bands.of(0))
        assertEquals(Bounds(max = 200_000), Bands.of(199_999))
        assertEquals(Bounds(200_000, 300_000), Bands.of(200_000))
        assertEquals(Bounds(1_000_000, 1_500_000), Bands.of(1_499_999))
        assertEquals(Bounds(min = 1_500_000), Bands.of(1_500_000))
        assertEquals(Bounds(min = 1_500_000), Bands.of(Long.MAX_VALUE))
    }

    @Test
    fun openEndsAreOmittedNotNull() {
        assertEquals("""{"max":200000}""", Canonical.encode(Passport.JSON.encodeToJsonElement(Bounds.serializer(), Bands.of(0))))
        assertEquals("""{"min":1500000}""", Canonical.encode(Passport.JSON.encodeToJsonElement(Bounds.serializer(), Bands.of(2_000_000))))
    }

    @Test
    fun bandPayloadDropsEveryExactIncomeFigure() {
        val p = Fixtures.payloadV2(Disclosure.BAND)
        assertNull(p.summary.weeklyIncomeMedianPaise)
        assertNull(p.summary.earningsPerActiveHourPaise)
        assertNull(p.expenses!!.weeklyNetMedianPaise)
        assertEquals(Bounds(500_000, 600_000), p.summary.weeklyIncomeBandPaise)
        val json = Canonical.encode(Passport.json(p))
        assertFalse(json, "540000" in json || "10384" in json || "521800" in json)
    }

    @Test
    fun noRateNoExpenses() {
        val p = Fixtures.payloadV2(expenses = null)
        assertNull(p.expenses)
        assertFalse("expenses" in Canonical.encode(Passport.json(p)))
    }

    @Test
    fun validityChoices() {
        Passport.VALIDITY_DAYS.forEach { assertEquals(Fixtures.ISSUED_AT + it * Passport.DAY_MS, Fixtures.payloadV2(days = it).expiresAt) }
        assertEquals(2, Fixtures.payloadV2().v)
    }

    @Test(expected = IllegalArgumentException::class)
    fun otherValidityRefused() {
        Fixtures.payloadV2(days = 365)
    }
}
