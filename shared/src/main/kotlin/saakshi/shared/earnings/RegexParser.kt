package saakshi.shared.earnings

import java.text.Normalizer
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import saakshi.shared.model.PayoutKind

// trap: the regex matched a NONE trap, so the text is not a payout and the LLM is not asked.
data class Parsed(val kind: PayoutKind?, val amountPaise: Long, val confident: Boolean, val trap: Boolean = false)

object RegexParser {
    const val MAX_PAISE = 5_000_000L
    private const val START = "(?<!\\p{L})"
    private const val END = "(?!\\p{L})"
    private const val NUMBER = "\\d+(?:\\.\\d{1,2})?"

    private val NONE = Parsed(null, 0, true)
    private val UNSURE = Parsed(null, 0, false)
    private val TRAP = Parsed(null, 0, false, trap = true)
    private val PRECEDENCE = listOf(PayoutKind.DEDUCTION, PayoutKind.TIP, PayoutKind.INCENTIVE, PayoutKind.PAYOUT)

    private val amountRegex = Regex("(?:₹|${START}(?:rs|inr|rupees?)$END\\.?)\\s*($NUMBER)|($NUMBER)\\s*(?:rupees?$END|/-)")
    private val numberRegex = Regex(NUMBER)
    private val commaInNumber = Regex("(?<=\\d),(?=\\d)")

    private val keywords: Map<String, List<Regex>> = Json.parseToJsonElement(resource("/earnings/keywords.json"))
        .jsonObject.mapValues { (_, list) -> list.jsonArray.map { keyword(it.jsonPrimitive.content) } }

    fun parse(title: String, text: String): Parsed {
        val input = normalize(title, text)
        val found = amountsIn(input)
        if (found.isEmpty()) return NONE
        val kind = PRECEDENCE.firstOrNull { matches(it.name, input) }
        if (matches("NONE", input)) return TRAP
        if (found.size != 1 || kind == null) return UNSURE
        val paise = found.single()
        return if (paise in 1..MAX_PAISE) Parsed(kind, paise, true) else NONE
    }

    fun amounts(title: String, text: String): Set<Long> = amountsIn(normalize(title, text))

    fun acceptLlm(reply: String, title: String, text: String): Parsed {
        val json = runCatching {
            Json.parseToJsonElement(reply.substring(reply.indexOf('{'), reply.lastIndexOf('}') + 1)).jsonObject
        }.getOrNull() ?: return UNSURE
        val kind = (json["kind"] as? JsonPrimitive)?.content?.trim()?.uppercase(Locale.ROOT)
        val raw = (json["amount"] as? JsonPrimitive)?.content.orEmpty().replace(",", "").trim()
        val paise = when {
            raw.isEmpty() -> 0L
            numberRegex.matches(raw) -> paise(raw)
            else -> null
        }
        if (kind == "NONE") return if (paise == 0L) NONE else UNSURE
        val payoutKind = PayoutKind.entries.firstOrNull { it.name == kind } ?: return UNSURE
        return if (paise != null && paise in 1..MAX_PAISE && paise in amounts(title, text)) {
            Parsed(payoutKind, paise, true)
        } else {
            UNSURE
        }
    }

    private fun normalize(title: String, text: String): String {
        val nfkc = Normalizer.normalize(title, Normalizer.Form.NFKC) + "\n" + Normalizer.normalize(text, Normalizer.Form.NFKC)
        val ascii = nfkc.map { c ->
            when (c) {
                in '०'..'९' -> '0' + (c - '०')
                in '௦'..'௯' -> '0' + (c - '௦')
                else -> c
            }
        }.joinToString("")
        return ascii.replace(commaInNumber, "").lowercase(Locale.ROOT)
    }

    private fun amountsIn(input: String): Set<Long> = amountRegex.findAll(input)
        .mapNotNull { m -> paise(m.groupValues[1].ifEmpty { m.groupValues[2] }) }
        .toSet()

    private fun paise(number: String): Long? {
        val whole = number.substringBefore('.')
        if (whole.length > 12) return null
        return whole.toLong() * 100 + number.substringAfter('.', "").padEnd(2, '0').toLong()
    }

    private fun matches(group: String, input: String) = keywords.getValue(group).any { it.containsMatchIn(input) }

    private fun keyword(entry: String): Regex {
        val k = Normalizer.normalize(entry, Normalizer.Form.NFKC)
        return Regex(if (k.first() in 'a'..'z') "$START(?:$k)$END" else k)
    }

    private fun resource(path: String) =
        RegexParser::class.java.getResourceAsStream(path)!!.bufferedReader().use { it.readText() }
}
