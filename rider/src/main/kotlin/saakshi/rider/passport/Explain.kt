package saakshi.rider.passport

import saakshi.rider.earnings.Llm
import saakshi.rider.earnings.rupees
import saakshi.rider.lender.km
import saakshi.shared.passport.Payload
import saakshi.shared.scoring.Band
import saakshi.shared.scoring.Bounds
import saakshi.shared.scoring.Summary
import saakshi.shared.time.Ist
import java.text.Normalizer

const val EXPLAIN_TOKENS = 256

private val LANGUAGES = mapOf("en" to "English", "ta" to "Tamil", "hi" to "Hindi")
private val NUMBER = Regex("""[0-9]+(?:,[0-9]+)*(?:\.[0-9]+)?""")
private val NUMBER_WORD = Regex(
    "(?<!\\p{L})(?:zero|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|" +
        "seventeen|eighteen|nineteen|twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety|hundred|thousand|lakh|lac|crore|million)" +
        "s?(?!\\p{L})|\\p{Nd}\\s?k(?!\\p{L})" +
        "|(?<![\\p{L}\\p{M}])(?:शून्य|एक|दो|तीन|चार|पांच|पाँच|छह|सात|आठ|नौ|दस|सौ)(?![\\p{L}\\p{M}])|हजार|लाख|करोड" +
        "|ஒன்று|இரண்டு|மூன்று|நான்கு|ஐந்து|ஆறு|ஏழு|எட்டு|ஒன்பது|பத்து|நூறு|ஆயிரம்|லட்சம்|கோடி",
    RegexOption.IGNORE_CASE,
)

fun language(tag: String, system: String): String =
    tag.ifEmpty { system }.substringBefore('-').lowercase().takeIf { it in LANGUAGES } ?: "en"

// Under an hour of median weekly work the per-hour figure is noise, so it is not shown.
fun rated(s: Summary): Boolean = s.weeklyActiveMinMedian >= 60

fun percent(permille: Int): String = "${permille / 10}.${permille % 10}%"

fun meaning(band: Band): String = when (band) {
    Band.A -> "steady: weekly income changes by less than 25%"
    Band.B -> "fairly steady: weekly income changes by 25% to 50%"
    Band.C -> "uneven: weekly income changes by 50% or more"
    Band.INSUFFICIENT -> "not rated: fewer than 4 weeks of history"
}

private fun words(b: Bounds): String {
    val (min, max) = b
    return when {
        min == null -> "below ${rupees(max ?: 0)}"
        max == null -> "${rupees(min)} or more"
        else -> "between ${rupees(min)} and ${rupees(max)}"
    }
}

// Only figures the payload carries; in a band passport no exact income reaches the model.
fun facts(p: Payload): String = buildList {
    val s = p.summary
    val i = p.integrity
    val perHour = s.earningsPerActiveHourPaise
    add("Period: ${p.period.from} to ${p.period.to}")
    add("Weeks covered: ${s.weeksCovered}")
    s.weeklyIncomeBandPaise?.let { add("Typical weekly income: ${words(it)} (the rider chose to show a range, not the exact figure)") }
        ?: add("Typical weekly income: ${rupees(s.weeklyIncomeMedianPaise ?: 0)}")
    add("Typical active time a week: ${s.weeklyActiveMinMedian / 60} hours ${s.weeklyActiveMinMedian % 60} minutes")
    if (perHour != null) add("Earnings per active hour: " + if (rated(s)) rupees(perHour) else "not computed, too little recorded work")
    p.expenses?.let { e ->
        add("Typical distance a week: ${km(e.weeklyDistanceMedianM)} km")
        add("Fuel cost a week, estimated at ${rupees(e.fuelPaisePerKm)} per km set by the rider: ${rupees(e.weeklyFuelMedianPaise)}")
        add("Typical weekly income after fuel: " + (e.weeklyNetBandPaise?.let(::words) ?: rupees(e.weeklyNetMedianPaise ?: 0)))
    }
    p.expiresAt?.let { add("Valid until: ${Ist.date(it)}") }
    add("Days worked: ${s.daysWorkedTotal}")
    add("Week-to-week income variation: ${percent(s.cvPermille)}")
    add("Stability band: ${s.stabilityBand} (${meaning(s.stabilityBand)})")
    add("Weeks with earnings but almost no recorded work: ${s.unwitnessedWeeks}")
    add("Fake-location readings: ${i.mockFixes}; location jumps: ${i.teleports}; minutes where motion did not match speed: ${i.motionMismatchMin}")
    if (p.demo) add("This is DEMO data, not real earnings")
}.joinToString("\n") { "- $it" }

fun explainPrompt(p: Payload, lang: String): String = """
You explain a delivery rider's Income Passport to the rider in simple ${LANGUAGES.getValue(lang)}.
Write 3 or 4 short sentences.
Use only the facts below. Do not add, round or calculate any number. Do not give advice.
Facts:
${facts(p)}
Explanation:
""".trimIndent()

private fun normalise(raw: String): String {
    var s = raw.replace(",", "")
    if ('.' in s) s = s.trimEnd('0').trimEnd('.')
    s = s.trimStart('0')
    return if (s.isEmpty() || s.startsWith('.')) "0$s" else s
}

fun numbers(text: String): Set<String>? {
    if (text.any { Character.getType(it).let { t -> t == Character.OTHER_NUMBER.toInt() || t == Character.LETTER_NUMBER.toInt() } }) return null
    val ascii = text.map { if (it.isDigit()) '0' + it.digitToInt() else it }.joinToString("")
    return NUMBER.findAll(ascii).map { normalise(it.value) }.toSet()
}

// Nukta stripped so हज़ार and करोड़ match however they are encoded.
fun grounded(reply: String, p: Payload): Boolean {
    if (NUMBER_WORD.containsMatchIn(Normalizer.normalize(reply, Normalizer.Form.NFC).replace("\u093C", ""))) return false
    val given = numbers(facts(p)) ?: return false
    val used = numbers(reply) ?: return false
    return used.all { it in given }
}

suspend fun explain(llm: Llm, p: Payload, lang: String): String? =
    llm.generate(explainPrompt(p, lang), EXPLAIN_TOKENS)?.trim()?.takeIf { it.isNotEmpty() && grounded(it, p) }
