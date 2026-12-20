package saakshi.rider.earnings

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import saakshi.shared.earnings.Parsed
import saakshi.shared.earnings.merge
import saakshi.shared.model.PayoutKind

data class Sample(val id: String, val title: String, val text: String, val kind: PayoutKind?, val paise: Long)

data class Outcome(val sample: Sample, val regex: Parsed, val llm: Parsed? = null, val llmMs: Long? = null, val llmTps: Int? = null)

data class Score(
    val total: Int,
    val regexHandled: Int,
    val regexCorrect: Int,
    val llmCorrect: Int?,
    val combinedCorrect: Int?,
    val medianMs: Long?,
    val medianTps: Long?,
)

fun samples(json: String): List<Sample> =
    Json.parseToJsonElement(json).jsonObject.getValue("samples").jsonArray.map { element ->
        val o = element.jsonObject
        val expect = o.getValue("expect").jsonObject
        val kind = expect.getValue("kind").jsonPrimitive.content
        Sample(
            o.getValue("id").jsonPrimitive.content,
            o.getValue("title").jsonPrimitive.content,
            o.getValue("text").jsonPrimitive.content,
            PayoutKind.entries.firstOrNull { it.name == kind },
            expect.getValue("amountPaise").jsonPrimitive.long,
        )
    }

fun hit(sample: Sample, parsed: Parsed?): Boolean {
    val accepted = parsed?.takeIf { it.confident && it.kind != null }
    return accepted?.kind == sample.kind && (accepted?.amountPaise ?: 0) == sample.paise
}

fun median(values: List<Long>): Long? {
    if (values.isEmpty()) return null
    val sorted = values.sorted()
    val mid = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
}

fun score(outcomes: List<Outcome>): Score {
    val withLlm = outcomes.any { it.llm != null }
    return Score(
        total = outcomes.size,
        regexHandled = outcomes.count { it.regex.confident },
        regexCorrect = outcomes.count { hit(it.sample, it.regex) },
        llmCorrect = if (withLlm) outcomes.count { hit(it.sample, it.llm) } else null,
        combinedCorrect = if (withLlm) outcomes.count { hit(it.sample, merge(it.sample.title, it.sample.text, it.regex, it.llm)) } else null,
        medianMs = median(outcomes.mapNotNull { it.llmMs }),
        medianTps = median(outcomes.mapNotNull { it.llmTps?.toLong() }),
    )
}

fun csv(outcomes: List<Outcome>): String = buildString {
    appendLine("id,expect_kind,expect_paise,regex_kind,regex_paise,regex_confident,llm_kind,llm_paise,llm_confident,llm_ms,llm_tps")
    outcomes.forEach { o ->
        val llm = o.llm
        appendLine(
            listOf(
                o.sample.id, o.sample.kind ?: "NONE", o.sample.paise,
                o.regex.kind ?: "NONE", o.regex.amountPaise, o.regex.confident,
                llm?.let { it.kind ?: "NONE" } ?: "", llm?.amountPaise ?: "", llm?.confident ?: "",
                o.llmMs ?: "", o.llmTps ?: "",
            ).joinToString(","),
        )
    }
}
