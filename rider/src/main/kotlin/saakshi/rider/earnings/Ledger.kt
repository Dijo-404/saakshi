package saakshi.rider.earnings

import saakshi.rider.data.PayoutRow
import saakshi.shared.model.PayoutKind
import saakshi.shared.passport.Crypto
import saakshi.shared.time.Ist
import java.time.LocalDate

data class Week(val monday: LocalDate, val totalPaise: Long, val rows: List<PayoutRow>)

fun dedupe(pkg: String, key: String, whenMs: Long, title: String, text: String): String =
    "$pkg|$key|$whenMs|" + Crypto.sha256((title + text).toByteArray()).joinToString("") { "%02x".format(it) }

fun signed(row: PayoutRow): Long = if (row.kind == PayoutKind.DEDUCTION.name) -row.amountPaise else row.amountPaise

fun weeks(confirmed: List<PayoutRow>): List<Week> = confirmed
    .sortedByDescending { it.time }
    .groupBy { Ist.monday(Ist.date(it.time)) }
    .map { (monday, rows) -> Week(monday, rows.sumOf(::signed), rows) }
