package saakshi.rider.voice

import org.junit.Assert.assertEquals
import org.junit.Test
import saakshi.shared.voice.Intent
import saakshi.shared.voice.Intents

class QuestionsTest {
    private val questions = mapOf(
        "en" to mapOf(
            "How much did I earn today?" to Intent.EARNINGS_TODAY,
            "How much this week?" to Intent.EARNINGS_WEEK,
            "How much did I make this month?" to Intent.EARNINGS_MONTH,
            "How many hours did I work this week?" to Intent.HOURS_WEEK,
            "Can I get my passport?" to Intent.PASSPORT_STATUS,
        ),
        "ta" to mapOf(
            "இன்னைக்கு எவ்வளவு சம்பாதிச்சேன்?" to Intent.EARNINGS_TODAY,
            "இந்த வாரம் எவ்வளவு?" to Intent.EARNINGS_WEEK,
            "இந்த மாதம் எவ்வளவு வருமானம்?" to Intent.EARNINGS_MONTH,
            "இந்த வாரம் எத்தனை மணி நேரம்?" to Intent.HOURS_WEEK,
            "என் பாஸ்போர்ட் தயாரா?" to Intent.PASSPORT_STATUS,
        ),
        "hi" to mapOf(
            "आज कितना कमाया?" to Intent.EARNINGS_TODAY,
            "इस हफ्ते कितना?" to Intent.EARNINGS_WEEK,
            "इस महीने कितनी कमाई हुई?" to Intent.EARNINGS_MONTH,
            "इस हफ़्ते कितने घंटे काम किया?" to Intent.HOURS_WEEK,
            "क्या मुझे लोन मिल सकता है?" to Intent.PASSPORT_STATUS,
        ),
    )

    @Test
    fun prdQuestionsMatchInEveryLanguage() = questions.forEach { (lang, cases) ->
        cases.forEach { (q, intent) -> assertEquals("$lang: $q", intent, Intents.match(q, lang)) }
    }

    @Test
    fun unrelatedQuestionHasNoIntent() = assertEquals(null, Intents.match("What is the weather?", "en"))
}
