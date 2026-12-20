package saakshi.rider.passport

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.rider.earnings.Llm
import saakshi.shared.earnings.Parsed
import saakshi.shared.passport.AppInfo
import saakshi.shared.passport.Disclosure
import saakshi.shared.passport.Payload
import saakshi.shared.passport.Period
import saakshi.shared.scoring.Band
import saakshi.shared.scoring.Bounds
import saakshi.shared.scoring.Expenses
import saakshi.shared.scoring.IntegrityCounts
import saakshi.shared.scoring.Summary

class ExplainTest {
    private val payload = Payload(
        id = "SKP-TEST",
        subject = "sub",
        issuedAt = 0,
        period = Period("2026-09-21", "2026-12-13"),
        summary = Summary(
            weeksCovered = 12,
            weeklyIncomeMedianPaise = 540_000,
            weeklyActiveMinMedian = 2_700,
            daysWorkedTotal = 66,
            earningsPerActiveHourPaise = 12_000,
            cvPermille = 312,
            stabilityBand = Band.B,
            unwitnessedWeeks = 1,
        ),
        integrity = IntegrityCounts(mockFixes = 0, teleports = 2, motionMismatchMin = 7),
        demo = true,
        app = AppInfo("in.saakshi.rider", "1.0"),
    )

    private class Fake(val reply: String?) : Llm {
        var prompt = ""
        var maxTokens = 0

        override suspend fun parse(title: String, text: String): Parsed? = null

        override suspend fun generate(prompt: String, maxTokens: Int): String? {
            this.prompt = prompt
            this.maxTokens = maxTokens
            return reply
        }
    }

    @Test
    fun picksRiderLanguage() {
        assertEquals("ta", language("ta", "hi"))
        assertEquals("hi", language("", "hi"))
        assertEquals("hi", language("hi-IN", "en"))
        assertEquals("en", language("", "fr"))
        assertEquals("en", language("", ""))
    }

    @Test
    fun promptCarriesEveryFactInTheRidersLanguage() {
        val prompt = explainPrompt(payload, "ta")
        listOf(
            "simple Tamil", "3 or 4 short sentences", "Do not add, round or calculate any number", "Do not give advice",
            "2026-09-21 to 2026-12-13", "Weeks covered: 12", "₹5,400", "active time a week: 45 hours 0 minutes", "₹120", "Days worked: 66",
            "31.2%", "Stability band: B (fairly steady", "almost no recorded work: 1", "location jumps: 2",
            "did not match speed: 7", "DEMO",
        ).forEach { assertTrue(it, it in prompt) }
        assertTrue("simple Hindi" in explainPrompt(payload, "hi"))
    }

    @Test
    fun dropsPerHourRateUnderAnHourOfWeeklyWork() {
        val thin = payload.copy(summary = payload.summary.copy(weeklyActiveMinMedian = 11, earningsPerActiveHourPaise = 676_636))
        val facts = facts(thin)
        assertTrue(facts, "active time a week: 0 hours 11 minutes" in facts)
        assertTrue(facts, "Earnings per active hour: not computed" in facts)
        assertFalse(facts, "6,766" in facts)
        assertFalse(rated(thin.summary))
        assertTrue(rated(payload.summary.copy(weeklyActiveMinMedian = 60)))
        assertTrue(grounded("You worked 0 hours 11 minutes a week.", thin))
        assertFalse(grounded("That is ₹6,766.36 per active hour.", thin))
        assertTrue("₹120" in facts(payload))
    }

    @Test
    fun bandFactsCarryNoExactIncome() {
        val band = payload.copy(
            v = 2,
            expiresAt = 1_800_000_000_000,
            disclosure = Disclosure.BAND,
            summary = payload.summary.copy(weeklyIncomeMedianPaise = null, earningsPerActiveHourPaise = null, weeklyIncomeBandPaise = Bounds(500_000, 600_000)),
            expenses = Expenses(350, 52_000, 18_200, weeklyNetBandPaise = Bounds(min = 1_500_000)),
        )
        val facts = facts(band)
        listOf("between ₹5,000 and ₹6,000", "chose to show a range", "52.0 km", "₹3.50 per km", "₹182", "₹15,000 or more", "Valid until: 2027-01-15")
            .forEach { assertTrue(it, it in facts) }
        assertFalse(facts, "5,400" in facts || "per active hour" in facts)
        assertTrue(grounded("You earn between ₹5,000 and ₹6,000 a week.", band))
        assertFalse(grounded("You earn ₹5,400 a week.", band))
    }

    @Test
    fun formatsPermilleAsPercent() {
        assertEquals("31.2%", percent(312))
        assertEquals("0.0%", percent(0))
        assertEquals("100.0%", percent(1000))
    }

    @Test
    fun acceptsOnlyGivenNumbersInAnyFormat() {
        listOf(
            "Over 12 weeks you earned ₹5,400 a week.",
            "You earned ₹5400.00 a week and ₹120 per hour.",
            "You worked 45 hours a week on 66 days, from 2026-09-21 to 2026-12-13.",
            "Your income varied by 31.2%, which is band B; it is fairly steady (25% to 50%).",
            "There were 2 location jumps and 7 minutes of mismatch.",
            "௧௨ வாரங்களில் நீங்கள் ₹௫,௪௦௦ சம்பாதித்தீர்கள்.",
            "आपने हर हफ़्ते ₹५४०० कमाए।",
            "Your income is fairly steady.",
            "Your phone often shows money arriving every week.",
            "आपकी कमाई दोनों हफ़्तों में एकदम स्थिर रही।",
        ).forEach { assertTrue(it, grounded(it, payload)) }
    }

    @Test
    fun rejectsInventedNumbers() {
        listOf(
            "You earned ₹6,000 a week.",
            "Over 14 weeks you earned ₹5,400.",
            "Your income varied by about 31%.",
            "You could borrow ₹50,000.",
            "That is ₹5,401 a week.",
            "You worked 45.5 hours.",
            "௧௪ வாரங்களில் வேலை செய்தீர்கள்.",
            "आपने १४ हफ़्ते काम किया।",
            "௰ வாரங்கள்.",
            "About ½ of your weeks.",
            "You could get five thousand rupees.",
            "That is about ₹5k.",
            "Over 12 weeks you earned ₹120k.",
            "Two lakh in a year.",
            "पाँच हज़ार रुपये।",
            "पाँच \u0939\u095B\u093E\u0930 रुपये।",
            "ஐந்து ஆயிரம் ரூபாய்.",
        ).forEach { assertFalse(it, grounded(it, payload)) }
    }

    @Test
    fun keepsGroundedReplyAndDiscardsTheRest() = runBlocking {
        val good = Fake("  Over 12 weeks you typically earned ₹5,400 a week.  ")
        assertEquals("Over 12 weeks you typically earned ₹5,400 a week.", explain(good, payload, "en"))
        assertEquals(EXPLAIN_TOKENS, good.maxTokens)
        assertTrue("simple English" in good.prompt)
        assertNull(explain(Fake("You earned ₹9,999 a week."), payload, "en"))
        assertNull(explain(Fake("   "), payload, "en"))
        assertNull(explain(Fake(null), payload, "en"))
    }
}
