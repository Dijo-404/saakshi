package saakshi.shared.earnings

import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import saakshi.shared.model.PayoutKind
import saakshi.shared.time.Ist

data class StatementEntry(val time: Long, val amountPaise: Long, val kind: PayoutKind, val description: String)

object Statement {
    private const val MAX_PAISE = 5_000_000L
    private val NOON = LocalTime.of(12, 0)
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    private val date = Regex("""^(\d{1,2})([/.\- ])(\d{1,2}|[A-Za-z]{3})\2(\d{4}|\d{2})(?!\d)\s*""")
    private val money = Regex("""(?<![\d,]|\d\.)(\d+(?:,\d{2,3})*\.\d{2})(?!\.?\d)(?:\s*\(?(cr|dr)\)?(?!\p{L}))?""", RegexOption.IGNORE_CASE)
    private val space = Regex("\\s+")
    private val balance = Regex("""(?<!\p{L})balance(?!\p{L})""", RegexOption.IGNORE_CASE)

    // Bank narrations say "credit" or "fee" on unrelated rows, so the notification keywords are too broad here.
    private val keywords = mapOf(
        PayoutKind.TIP to word("tips?"),
        PayoutKind.INCENTIVE to word("incentives?|bonus|allowance"),
        PayoutKind.DEDUCTION to word("penalty|deduction|deducted|commission|reversal"),
        PayoutKind.PAYOUT to word("payouts?|settlement|earnings?"),
    )

    private class Amount(val paise: Long, val credit: Boolean?)

    fun parse(text: String): List<StatementEntry> {
        var previous: Long? = null
        return text.lines().mapNotNull { raw ->
            val line = raw.replace('\u00a0', ' ').trim()
            val head = date.find(line)
            val rest = head?.let { line.substring(it.range.last + 1) } ?: line
            val matches = money.findAll(rest).toList()
            val amounts = matches.map(::amount)
            if (head == null) {
                if (amounts.isNotEmpty() && balance.containsMatchIn(line)) previous = signed(amounts.last())
                return@mapNotNull null
            }
            if (amounts.isEmpty()) return@mapNotNull null
            val day = day(head) ?: return@mapNotNull null
            val description = rest.substring(0, matches[0].range.first).replace(date, "").replace(space, " ").trim()
            val (paise, credit) = when (amounts.size) {
                1 -> amounts[0].paise to amounts[0].credit
                2 -> amounts[0].paise to (amounts[0].credit ?: direction(previous, amounts[0].paise, signed(amounts[1])))
                else -> columns(amounts[amounts.size - 3], amounts[amounts.size - 2])
            }
            if (amounts.size > 1) previous = signed(amounts.last())
            entry(day, paise, credit, description)
        }
    }

    private fun entry(day: LocalDate, paise: Long, credit: Boolean?, description: String): StatementEntry? {
        if (paise !in 1..MAX_PAISE) return null
        val matched = keywords.filterValues { it.containsMatchIn(description) }.keys
        if (matched.isEmpty()) return null
        val isCredit = credit ?: (PayoutKind.DEDUCTION !in matched)
        val kind = if (!isCredit) PayoutKind.DEDUCTION else matched.firstOrNull { it != PayoutKind.DEDUCTION } ?: PayoutKind.PAYOUT
        return StatementEntry(day.atTime(NOON).atZone(Ist.ZONE).toInstant().toEpochMilli(), paise, kind, description)
    }

    private fun direction(before: Long?, paise: Long, after: Long): Boolean? = when (before?.let { after - it }) {
        paise -> true
        -paise -> false
        else -> null
    }

    private fun columns(debit: Amount, credit: Amount): Pair<Long, Boolean?> = when {
        debit.paise > 0 && credit.paise == 0L -> debit.paise to false
        credit.paise > 0 && debit.paise == 0L -> credit.paise to true
        else -> 0L to null
    }

    private fun amount(m: MatchResult): Amount {
        val (number, suffix) = m.destructured
        val whole = number.substringBefore('.').replace(",", "")
        val paise = if (whole.length > 12) -1 else whole.toLong() * 100 + number.substringAfter('.').toLong()
        return Amount(paise, suffix.ifEmpty { null }?.equals("cr", ignoreCase = true))
    }

    private fun signed(a: Amount) = if (a.credit == false) -a.paise else a.paise

    private fun day(m: MatchResult): LocalDate? {
        val (d, _, mon, y) = m.destructured
        val month = mon.toIntOrNull() ?: (MONTHS.indexOf(mon.lowercase(Locale.ROOT)) + 1)
        val year = y.toInt().let { if (y.length == 2) 2000 + it else it }
        return runCatching { LocalDate.of(year, month, d.toInt()) }.getOrNull()
    }

    private fun word(alternatives: String) = Regex("(?<!\\p{L})(?:$alternatives)(?!\\p{L})", RegexOption.IGNORE_CASE)
}
