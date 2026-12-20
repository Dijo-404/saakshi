package saakshi.shared.earnings

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.shared.model.PayoutKind
import java.io.File

// docs/baseline.md: the parser on the tuned set vs the held-out set. Writes build/baseline/parser.md.
class BaselineTest {
    private class Sample(val id: String, val title: String, val text: String, val kind: PayoutKind?, val paise: Long)

    private fun load(name: String) = Json.parseToJsonElement(File("../samples/$name").readText())
        .jsonObject.getValue("samples").jsonArray.map { it.jsonObject }.map { s ->
            val expect = s.getValue("expect").jsonObject
            val kind = expect.getValue("kind").jsonPrimitive.content
            Sample(
                s.getValue("id").jsonPrimitive.content,
                s.getValue("title").jsonPrimitive.content,
                s.getValue("text").jsonPrimitive.content,
                if (kind == "NONE") null else PayoutKind.valueOf(kind),
                expect.getValue("amountPaise").jsonPrimitive.long,
            )
        }

    // Only a confident result is ever stored, so anything else counts as NONE.
    private fun stored(p: Parsed): Pair<PayoutKind?, Long> = if (p.confident && p.kind != null) p.kind to p.amountPaise else null to 0L

    private class Score(val n: Int, val exact: Int, val tp: Int, val fp: Int, val fn: Int, val amountRight: Int, val noneTotal: Int, val noneRight: Int, val misses: List<String>) {
        fun row(name: String, set: String): String {
            val precision = if (tp + fp == 0) "n/a" else pct(tp, tp + fp)
            val recall = if (tp + fn == 0) "n/a" else pct(tp, tp + fn)
            val amount = if (tp == 0) "n/a" else "$amountRight/$tp"
            return "| $set | $name | $n | $exact/$n (${pct(exact, n)}) | $precision | $recall | $amount | $noneRight/$noneTotal |"
        }
    }

    private fun score(samples: List<Sample>, predict: (Sample) -> Pair<PayoutKind?, Long>): Score {
        var exact = 0
        var tp = 0
        var fp = 0
        var fn = 0
        var amountRight = 0
        var noneRight = 0
        val misses = ArrayList<String>()
        for (s in samples) {
            val (kind, paise) = predict(s)
            if (kind == s.kind && paise == s.paise) exact++ else misses += "${s.id} expected ${s.kind ?: "NONE"} ${s.paise}, got ${kind ?: "NONE"} $paise"
            when {
                s.kind != null && kind != null -> {
                    tp++
                    if (paise == s.paise) amountRight++
                }
                s.kind == null && kind != null -> fp++
                s.kind != null -> fn++
                else -> noneRight++
            }
        }
        return Score(samples.size, exact, tp, fp, fn, amountRight, samples.count { it.kind == null }, noneRight, misses)
    }

    // LLM replies recorded on the emulator (Qwen2.5-1.5B q8 .litertlm, ml/REPORT.md); the merge rule is replayed on them here.
    private fun emulatorLlm(): Map<String, Parsed> = File("../rider/src/test/resources/earnings/parser-emulator.csv").readLines().drop(1)
        .map { it.split(',') }
        .associate { c ->
            val kind = c[6].takeUnless { it == "NONE" || it.isEmpty() }?.let(PayoutKind::valueOf)
            c[0] to Parsed(kind, c[7].toLong(), c[8] == "true")
        }

    @Test
    fun parserTables() {
        val tuned = load("notifications.json")
        val heldout = load("heldout.json")
        assertTrue("held-out set needs at least 40", heldout.size >= 40)
        assertTrue("held-out ids must not reuse tuned ids", heldout.none { h -> tuned.any { it.id == h.id || it.text == h.text } })
        for (s in heldout) {
            assertTrue("${s.id} violates the schema", if (s.kind == null) s.paise == 0L else s.paise in 1..RegexParser.MAX_PAISE)
        }

        val regexOnly = { s: Sample -> stored(RegexParser.parse(s.title, s.text)) }
        val llm = emulatorLlm()
        val withLlm = { s: Sample ->
            val regex = RegexParser.parse(s.title, s.text)
            stored(merge(s.title, s.text, regex, llm[s.id]))
        }

        val tunedRegex = score(tuned, regexOnly)
        val tunedMerged = score(tuned, withLlm)
        val heldRegex = score(heldout, regexOnly)
        assertEquals("tuned set regression", 29, tunedRegex.exact)

        val header = "| Set | Method | n | Exact (kind + amount) | Precision (money events) | Recall (money events) | Amount right when detected | NONE kept NONE |\n|---|---|---|---|---|---|---|---|"
        val report = buildString {
            appendLine(header)
            appendLine(tunedRegex.row("Regex only", "`notifications.json` (tuned)"))
            appendLine(tunedMerged.row("Regex + LLM (emulator replies, merge rule)", "`notifications.json` (tuned)"))
            appendLine(heldRegex.row("Regex only", "`heldout.json` (held out)"))
            appendLine("| `heldout.json` (held out) | Regex + LLM | ${heldout.size} | not measured | | | | |")
            appendLine()
            appendLine("Held-out misses (regex only):")
            heldRegex.misses.forEach { appendLine("- $it") }
        }
        File("build/baseline").mkdirs()
        File("build/baseline/parser.md").writeText(report)
        println(report)
    }

    private companion object {
        fun pct(a: Int, b: Int) = "${(a * 1000L / b + 5) / 10}%"
    }
}
