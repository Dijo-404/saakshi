package saakshi.shared.earnings

fun needsLlm(regex: Parsed): Boolean = !regex.confident && !regex.trap

// The LLM only fills a gap the regex left; it never overrides a confident regex, a trap, or a regex guess the text supports.
fun merge(title: String, text: String, regex: Parsed, llm: Parsed?): Parsed {
    if (!needsLlm(regex) || llm == null || !llm.confident || llm.kind == null || llm.amountPaise !in 1..RegexParser.MAX_PAISE) return regex
    if (llm.kind == regex.kind && llm.amountPaise == regex.amountPaise) return llm
    val amounts = RegexParser.amounts(title, text)
    val regexSeen = regex.kind != null && regex.amountPaise in amounts
    return if (llm.amountPaise in amounts && !regexSeen) llm else regex
}
