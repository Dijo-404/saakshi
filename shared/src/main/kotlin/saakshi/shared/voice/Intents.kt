package saakshi.shared.voice

import java.text.Normalizer
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class Intent { EARNINGS_TODAY, EARNINGS_WEEK, EARNINGS_MONTH, HOURS_WEEK, PASSPORT_STATUS }

object Intents {
    // Per language, intents in priority order; each is a list of keyword groups that must all hit.
    private val rules: Map<String, List<Pair<Intent, List<List<String>>>>> =
        Json.parseToJsonElement(
            Intents::class.java.getResourceAsStream("/voice/intents.json")!!.bufferedReader().use { it.readText() },
        ).jsonObject.mapValues { (_, intents) ->
            intents.jsonObject.map { (name, groups) ->
                Intent.valueOf(name) to groups.jsonArray.map { g -> g.jsonArray.map { normalize(it.jsonPrimitive.content) } }
            }
        }

    fun match(text: String, lang: String): Intent? {
        val input = normalize(text)
        return rules[lang]?.firstOrNull { (_, groups) -> groups.all { g -> g.any { it in input } } }?.first
    }

    private fun normalize(s: String) = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
}
