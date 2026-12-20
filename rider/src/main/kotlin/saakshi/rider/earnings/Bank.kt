package saakshi.rider.earnings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import saakshi.rider.Graph
import saakshi.rider.R
import saakshi.rider.data.BankRow
import saakshi.rider.data.PayoutRow
import saakshi.shared.earnings.BankCredit
import saakshi.shared.earnings.BankMatch
import saakshi.shared.earnings.BankSms
import saakshi.shared.model.Payout
import saakshi.shared.model.PayoutKind
import saakshi.shared.time.Ist
import java.time.format.DateTimeFormatter

/** Parses [text] and stores only the parsed fields; the SMS text itself is dropped here. Returns the toast's string id. */
suspend fun saveBankSms(graph: Graph, text: String, demo: Boolean = false): Int {
    val c = BankSms.parse(text, System.currentTimeMillis()) ?: return R.string.bank_not_credit
    val row = BankRow(time = c.time, amountPaise = c.amountPaise, account = c.account, refHash = c.refHash, demo = demo)
    return if (graph.store.addBank(row)) R.string.bank_saved else R.string.bank_duplicate
}

/** Confirmed payouts a bank credit can back (deductions never can). */
fun matchable(rows: List<PayoutRow>): List<PayoutRow> =
    rows.filter { it.status == PayoutRow.CONFIRMED && it.kind != PayoutKind.DEDUCTION.name }

/** Ids of confirmed payouts backed by a bank credit. A demo credit only backs a demo payout, and a real one a real payout. */
fun bankMatched(rows: List<PayoutRow>, bank: List<BankRow>): Set<Long> = listOf(false, true).flatMapTo(HashSet()) { demo ->
    BankMatch.match(
        matchable(rows).filter { it.demo == demo }
            .map { Payout(it.id, it.time, it.amountPaise, PayoutKind.valueOf(it.kind), it.sourcePkg, it.demo) },
        bank.filter { it.demo == demo }.map { BankCredit(it.time, it.amountPaise, it.account, it.refHash, true, it.id) },
    ).keys
}

/** For the passport's "why" card: how many confirmed payouts a bank SMS backs. Local only, not in the payload. */
@Composable
fun BankCount(graph: Graph) {
    val counts by remember {
        // Inside flow {}: the first graph.store use opens the database, which must not happen on the main thread.
        flow {
            emitAll(
                combine(graph.store.payouts(), graph.store.bank()) { rows, bank ->
                    bankMatched(rows, bank).size to matchable(rows).size
                },
            )
        }.flowOn(Dispatchers.IO)
    }.collectAsStateWithLifecycle(0 to 0)
    val (matched, confirmed) = counts
    if (confirmed > 0) Text(pluralStringResource(R.plurals.bank_count, confirmed, matched, confirmed), style = MaterialTheme.typography.bodySmall)
}

// Fictional bank and ref; dated today so it lands in the window of the Payout Sim's n01 (₹1,240.50).
fun sampleBankSms(now: Long): String =
    "Rs.1,240.50 credited to A/c XX4821 on ${DateTimeFormatter.ofPattern("dd-MM-yy").format(Ist.date(now))} " +
        "by NEFT from QUICKBITE PAYOUTS. UPI Ref 6352${now / 1000 % 100_000_000}. Avl Bal Rs 8,412.10 -Kaveri Bank (demo)"
