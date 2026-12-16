package saakshi.rider.earnings

import saakshi.shared.earnings.Parsed

interface Llm {
    suspend fun parse(title: String, text: String): Parsed?
}

// shortcut: LiteRT-LM parser not wired yet; null means "LLM not loaded", so regex misses are dropped and the rider adds them manually.
object NoLlm : Llm {
    override suspend fun parse(title: String, text: String): Parsed? = null
}
