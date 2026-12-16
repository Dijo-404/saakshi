package saakshi.rider.earnings

import kotlin.math.abs

const val MAX_PAISE = 5_000_000L
private val AMOUNT = Regex("""\d{1,7}(?:\.\d{1,2})?""")

fun paise(rupees: String): Long? {
    val text = rupees.trim().removePrefix("₹").trim().replace(",", "")
    if (!AMOUNT.matches(text)) return null
    val value = text.substringBefore('.').toLong() * 100 + text.substringAfter('.', "").padEnd(2, '0').toLong()
    return value.takeIf { it in 1..MAX_PAISE }
}

fun rupees(paise: Long): String {
    val whole = (abs(paise) / 100).toString()
    val grouped = if (whole.length <= 3) whole else {
        whole.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + whole.takeLast(3)
    }
    val fraction = abs(paise) % 100
    return (if (paise < 0) "-" else "") + "₹" + grouped + if (fraction == 0L) "" else "." + fraction.toString().padStart(2, '0')
}
