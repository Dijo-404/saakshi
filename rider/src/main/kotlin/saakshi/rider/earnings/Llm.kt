package saakshi.rider.earnings

import saakshi.shared.earnings.Parsed

interface Llm {
    suspend fun parse(title: String, text: String): Parsed?

    suspend fun generate(prompt: String, maxTokens: Int): String?
}
