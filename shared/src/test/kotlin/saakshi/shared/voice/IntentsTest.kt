package saakshi.shared.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class IntentsTest {
    private fun check(lang: String, cases: Map<String, Intent?>) = cases.forEach { (q, intent) -> assertEquals(q, intent, Intents.match(q, lang)) }

    @Test
    fun english() = check(
        "en",
        mapOf(
            "How much did I earn this week?" to Intent.EARNINGS_WEEK,
            "How much this week" to Intent.EARNINGS_WEEK,
            "How much did I make today?" to Intent.EARNINGS_TODAY,
            "What are my earnings this month?" to Intent.EARNINGS_MONTH,
            "How many hours did I work this week?" to Intent.HOURS_WEEK,
            "Is my passport ready?" to Intent.PASSPORT_STATUS,
            "Play some music" to null,
        ),
    )

    @Test
    fun hindi() = check(
        "hi",
        mapOf(
            "इस हफ्ते मैंने कितना कमाया?" to Intent.EARNINGS_WEEK,
            "इस हफ़्ते कितनी कमाई हुई?" to Intent.EARNINGS_WEEK,
            "आज कितना कमाया?" to Intent.EARNINGS_TODAY,
            "इस महीने कितनी कमाई हुई?" to Intent.EARNINGS_MONTH,
            "इस हफ्ते कितने घंटे काम किया?" to Intent.HOURS_WEEK,
            "मेरा पासपोर्ट तैयार है?" to Intent.PASSPORT_STATUS,
            "गाना बजाओ" to null,
        ),
    )

    @Test
    fun tamil() = check(
        "ta",
        mapOf(
            "இந்த வாரம் நான் எவ்வளவு சம்பாதித்தேன்?" to Intent.EARNINGS_WEEK,
            "இன்று எவ்வளவு சம்பாதித்தேன்?" to Intent.EARNINGS_TODAY,
            "இந்த மாதம் எவ்வளவு சம்பாதித்தேன்?" to Intent.EARNINGS_MONTH,
            "இந்த வாரம் எத்தனை மணி நேரம் வேலை செய்தேன்?" to Intent.HOURS_WEEK,
            "என் பாஸ்போர்ட் தயாரா?" to Intent.PASSPORT_STATUS,
            "பாட்டு போடு" to null,
        ),
    )

    @Test
    fun unknownLanguage() = assertEquals(null, Intents.match("How much did I earn this week?", "fr"))
}
