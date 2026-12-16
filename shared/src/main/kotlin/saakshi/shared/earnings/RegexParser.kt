package saakshi.shared.earnings

import saakshi.shared.model.PayoutKind

data class Parsed(val kind: PayoutKind?, val amountPaise: Long, val confident: Boolean)

object RegexParser {
    fun parse(title: String, text: String): Parsed = TODO()

    fun amounts(title: String, text: String): Set<Long> = TODO()

    fun acceptLlm(reply: String, title: String, text: String): Parsed = TODO()
}
