package saakshi.shared.voice

enum class Intent { EARNINGS_TODAY, EARNINGS_WEEK, EARNINGS_MONTH, HOURS_WEEK, PASSPORT_STATUS }

object Intents {
    fun match(text: String, lang: String): Intent? = TODO()
}
