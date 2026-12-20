package saakshi.shared.earnings

import saakshi.shared.time.Ist
import java.security.MessageDigest
import java.time.LocalDate
import java.util.Locale

/**
 * A bank credit read from an SMS the rider shared or pasted (no READ_SMS permission). Only these fields are kept,
 * never the text. [time]: IST start of the day the SMS names, or of the day it was shared when it names none.
 * [account]: the last digits the bank shows (it masks the rest). [refHash]: SHA-256 prefix of the UPI/IMPS ref,
 * or of the whole text when there is none; it dedupes a credit shared twice.
 */
data class BankCredit(
    val time: Long,
    val amountPaise: Long,
    val account: String,
    val refHash: String,
    val dated: Boolean,
    val id: Long = 0,
)

object BankSms {
    private val comma = Regex("(?<=\\d),(?=\\d)")
    private val reject = Regex(
        "(?<![a-z])(debited|debit|withdrawn|spent|sent|paid|purchase|otp|one time password|loan|pre-approved|will be|would be)(?![a-z])",
    )
    private val credit = Regex("(?<![a-z])(credited|deposited|received)(?![a-z])")
    private val balance = Regex(
        "(?:avl|avbl|available|a/c|clear|closing)?\\.?\\s*bal(?:ance)?\\.?\\s*(?:is|:|-)?\\s*(?:rs\\.?|inr|₹)?\\s*\\d+(?:\\.\\d{1,2})?",
    )
    private val amount = Regex("(?:(?<![a-z])rs\\.?|(?<![a-z])inr|₹)\\s*(\\d{1,9}(?:\\.\\d{1,2})?)(?!\\d)")
    private val account = Regex(
        "(?<![a-z])(?:a/c|acct|account|ac)\\.?\\s*(?:no\\.?\\s*)?(?:ending\\s*(?:with\\s*)?)?[x*]*\\s*(\\d{3,6})(?!\\d)",
    )
    private val ref = Regex("(?<![a-z])(?:ref|utr|txn\\s*id)(?:\\s*no)?\\.?\\s*[:#\\-]?\\s*([a-z0-9]*\\d[a-z0-9]{5,})")
    private val longDigits = Regex("(?<!\\d)\\d{9,}(?!\\d)")
    private val numericDate = Regex("(?<!\\d)(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4}|\\d{2})(?!\\d)")
    private val monthDate = Regex(
        "(?<!\\d)(\\d{1,2})[-\\s]?(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*[-\\s,]*(\\d{4}|\\d{2})(?!\\d)",
    )
    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    /** The credit in [text], or null for debits, OTPs, offers, balance notices and anything else. */
    fun parse(text: String, sharedAt: Long): BankCredit? {
        val trimmed = text.trim()
        // A passport QR or file shared as text keeps going to the lender flow.
        if (trimmed.startsWith("SAAKSHI1.") || trimmed.startsWith("{") || trimmed.length > 1_000) return null
        val input = trimmed.lowercase(Locale.ROOT).replace(comma, "")
        if (reject.containsMatchIn(input) || !credit.containsMatchIn(input)) return null
        val paise = amount.find(input.replace(balance, " "))?.groupValues?.get(1)?.let(::paise) ?: return null
        if (paise !in 1..RegexParser.MAX_PAISE) return null
        val day = date(input)
        val digits = account.find(input)?.groupValues?.get(1)?.takeLast(4).orEmpty()
        val key = ref.find(input)?.groupValues?.get(1) ?: longDigits.find(input)?.value ?: input
        return BankCredit(Ist.startOf(day ?: Ist.date(sharedAt)), paise, digits, hash(key), day != null)
    }

    private fun date(input: String): LocalDate? {
        numericDate.find(input)?.let { m ->
            val (d, mo, y) = m.destructured
            return runCatching { LocalDate.of(year(y), mo.toInt(), d.toInt()) }.getOrNull()
        }
        monthDate.find(input)?.let { m ->
            val (d, mo, y) = m.destructured
            return runCatching { LocalDate.of(year(y), months.indexOf(mo) + 1, d.toInt()) }.getOrNull()
        }
        return null
    }

    private fun year(y: String) = if (y.length == 2) 2000 + y.toInt() else y.toInt()

    private fun paise(number: String): Long =
        number.substringBefore('.').toLong() * 100 + number.substringAfter('.', "").padEnd(2, '0').toLong()

    private fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).take(8)
        .joinToString("") { "%02x".format(it) }
}
