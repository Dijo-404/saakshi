package saakshi.rider.earnings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.shared.earnings.Parsed
import saakshi.shared.earnings.RegexParser
import saakshi.shared.model.PayoutKind
import java.io.File

class EvalTest {
    private val all = samples(File("../samples/notifications.json").readText())
    private val payout = Sample("p", "", "Paid ₹36", PayoutKind.PAYOUT, 3600)
    private val trap = Sample("t", "", "", null, 0)

    @Test
    fun loadsAllSamples() {
        assertEquals(30, all.size)
        assertEquals(Sample("n01", "Payout credited", all[0].text, PayoutKind.PAYOUT, 124_050), all[0])
        assertTrue(all.any { it.kind == null && it.paise == 0L })
    }

    @Test
    fun hitNeedsKindAndAmount() {
        assertTrue(hit(payout, Parsed(PayoutKind.PAYOUT, 3600, true)))
        assertFalse(hit(payout, Parsed(PayoutKind.PAYOUT, 2500, true)))
        assertFalse(hit(payout, Parsed(PayoutKind.TIP, 3600, true)))
        assertFalse(hit(payout, Parsed(PayoutKind.PAYOUT, 3600, false)))
        assertFalse(hit(payout, null))
        assertTrue(hit(trap, Parsed(null, 0, true)))
        assertTrue(hit(trap, Parsed(null, 0, false)))
        assertTrue(hit(trap, null))
        assertFalse(hit(trap, Parsed(PayoutKind.PAYOUT, 3600, true)))
    }

    @Test
    fun medianOfOddEvenAndEmpty() {
        assertNull(median(emptyList()))
        assertEquals(5L, median(listOf(9, 1, 5)))
        assertEquals(4L, median(listOf(9, 1, 3, 5)))
    }

    @Test
    fun regexOnlyScore() {
        val score = score(all.map { Outcome(it, RegexParser.parse(it.title, it.text)) })
        assertEquals(30, score.total)
        assertTrue("regex ${score.regexCorrect}/30", score.regexCorrect >= 29)
        assertEquals(24, score.regexHandled)
        assertNull(score.llmCorrect)
        assertNull(score.combinedCorrect)
        assertNull(score.medianMs)
    }

    @Test
    fun combinedUsesLlmOnlyForRegexMisses() {
        val unsure = Parsed(null, 0, false)
        val outcomes = listOf(
            Outcome(payout, Parsed(PayoutKind.PAYOUT, 3600, true), Parsed(PayoutKind.TIP, 3600, true), 100, 8),
            Outcome(payout, unsure, Parsed(PayoutKind.PAYOUT, 3600, true), 300, 12),
            Outcome(trap, Parsed(null, 0, true), unsure, 200, 10),
        )
        val score = score(outcomes)
        assertEquals(2, score.regexHandled)
        assertEquals(2, score.regexCorrect)
        assertEquals(2, score.llmCorrect)
        assertEquals(3, score.combinedCorrect)
        assertEquals(200L, score.medianMs)
        assertEquals(10L, score.medianTps)
    }

    private fun replay(file: String): List<Outcome> {
        val rows = javaClass.getResource(file)!!.readText().trimEnd().lines().drop(1).map { it.split(",") }
        assertEquals(30, rows.size)
        fun kind(s: String) = PayoutKind.entries.firstOrNull { it.name == s }
        return rows.map { r ->
            val sample = all.single { it.id == r[0] }
            val regex = RegexParser.parse(sample.title, sample.text)
            assertEquals(r[0], listOf(kind(r[3]), r[4].toLong(), r[5].toBoolean()), listOf(regex.kind, regex.amountPaise, regex.confident))
            Outcome(sample, regex, Parsed(kind(r[6]), r[7].toLong(), r[8].toBoolean()), r[9].toLong())
        }
    }

    @Test
    fun emulatorRunWithMergeIsNoWorseThanRegex() {
        val outcomes = replay("/earnings/parser-emulator.csv")
        val score = score(outcomes)
        assertEquals(29, score.regexCorrect)
        assertEquals(17, score.llmCorrect)
        assertEquals(29, score.combinedCorrect)
        assertTrue(score.combinedCorrect!! >= score.regexCorrect)
        assertEquals(26, outcomes.count { hit(it.sample, if (it.regex.confident) it.regex else it.llm) })
    }

    @Test
    fun motoG32RunWithMergeIsNoWorseThanRegex() {
        val score = score(replay("/earnings/parser-moto-g32.csv"))
        assertEquals(29, score.regexCorrect)
        assertEquals(19, score.llmCorrect)
        assertEquals(30, score.combinedCorrect)
        assertEquals(43347L, score.medianMs)
    }

    @Test
    fun csvHasOneRowPerSample() {
        val lines = csv(listOf(Outcome(trap, Parsed(null, 0, true)), Outcome(payout, Parsed(null, 0, false), Parsed(PayoutKind.PAYOUT, 3600, true), 250, 9)))
            .trimEnd().lines()
        assertEquals(3, lines.size)
        assertEquals("t,NONE,0,NONE,0,true,,,,,", lines[1])
        assertEquals("p,PAYOUT,3600,NONE,0,false,PAYOUT,3600,true,250,9", lines[2])
    }
}
