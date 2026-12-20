package saakshi.rider.earnings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import saakshi.rider.BuildConfig
import saakshi.rider.Graph
import saakshi.rider.R
import saakshi.rider.data.PayoutRow
import saakshi.rider.lender.km
import saakshi.rider.ui.Cta
import saakshi.rider.ui.Ghost
import saakshi.rider.ui.Link
import saakshi.rider.ui.Mark
import saakshi.rider.ui.openSettings
import saakshi.rider.ui.tokens
import saakshi.shared.earnings.Statement
import saakshi.shared.earnings.StatementEntry
import saakshi.shared.model.PayoutKind
import saakshi.shared.replay.History
import saakshi.shared.scoring.Fuel
import saakshi.shared.scoring.Scoring
import saakshi.shared.scoring.Week
import saakshi.shared.time.Ist
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

private val TIME get() = DateTimeFormatter.ofPattern("d MMM, HH:mm").withZone(Ist.ZONE)
internal val DAY get() = DateTimeFormatter.ofPattern("d MMM")
private val DATE get() = DateTimeFormatter.ofPattern("d MMM yyyy").withZone(Ist.ZONE)

@StringRes
private fun kindLabel(kind: PayoutKind) = when (kind) {
    PayoutKind.PAYOUT -> R.string.earnings_kind_payout
    PayoutKind.INCENTIVE -> R.string.earnings_kind_incentive
    PayoutKind.TIP -> R.string.earnings_kind_tip
    PayoutKind.DEDUCTION -> R.string.earnings_kind_deduction
}

@Composable
fun EarningsScreen(graph: Graph) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rows by remember { flow { emitAll(graph.store.payouts()) }.flowOn(Dispatchers.IO) }.collectAsStateWithLifecycle(emptyList())
    val bank by remember { flow { emitAll(graph.store.bank()) }.flowOn(Dispatchers.IO) }.collectAsStateWithLifecycle(emptyList())
    val matched = remember(rows, bank) { bankMatched(rows, bank) }
    val confirmed = rows.count { it.status == PayoutRow.CONFIRMED }
    val pending = rows.filter { it.status == PayoutRow.PENDING }
    val ledger = remember(rows) { weeks(rows.filter { it.status == PayoutRow.CONFIRMED }) }
    val chart = remember(rows) { bars(rows.filter { it.status == PayoutRow.CONFIRMED }, Ist.date(System.currentTimeMillis())) }
    val rate = remember { graph.prefs.fuelPaisePerKm }
    val distance by produceState(emptyMap<LocalDate, Week>(), rows, rate) {
        if (rate > 0) value = withContext(Dispatchers.IO) { weeklyDistance(graph) }
    }
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<PayoutRow?>(null) }
    var reading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<Pair<List<StatementEntry>, Boolean>?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        reading = true
        scope.launch {
            runCatching { pdfText(context, uri).let { withContext(Dispatchers.Default) { Statement.parse(it) } to (SAMPLE_MARKER in it) } }
                .onSuccess { found = it }
                .onFailure { failed = true }
            reading = false
        }
    }
    fun setStatus(row: PayoutRow, status: String) {
        scope.launch(Dispatchers.IO) { graph.store.setStatus(row.id, status) }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Access() }
        item { Sources(graph.prefs) }
        item { BankCard(graph) }
        if (BuildConfig.LOGGER) item { EvalCard(graph.llm) }
        item {
            Ghost({ pick.launch(arrayOf("application/pdf")) }, Modifier.fillMaxWidth(), enabled = !reading) {
                Text(stringResource(if (reading) R.string.earnings_import_reading else R.string.earnings_import))
            }
        }
        item { Text(stringResource(R.string.earnings_pending), style = MaterialTheme.typography.titleLarge) }
        if (pending.isEmpty()) item { Text(stringResource(R.string.earnings_none_pending)) }
        items(pending, key = { it.id }) { row ->
            // Actions on their own line, so the label, source and amount keep the full width.
            Column {
                Entry(row)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    Link({ setStatus(row, PayoutRow.REJECTED) }) { Text(stringResource(R.string.earnings_reject), maxLines = 1) }
                    FilledTonalButton({ setStatus(row, PayoutRow.CONFIRMED) }) {
                        Text("✓ " + stringResource(R.string.earnings_confirm), maxLines = 1)
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.earnings_ledger), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Ghost({ adding = true }) { Text(stringResource(R.string.earnings_add_manual)) }
            }
        }
        if (ledger.isEmpty()) item { Text(stringResource(R.string.earnings_ledger_empty)) } else item { Chart(chart) }
        if (confirmed > 0) {
            item { Text(pluralStringResource(R.plurals.bank_count, confirmed, matched.size, confirmed), style = MaterialTheme.typography.bodySmall) }
        }
        ledger.forEach { week ->
            item(key = "week-${week.monday}") {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text(
                        stringResource(R.string.earnings_week_of, DAY.format(week.monday)),
                        Modifier.weight(1f),
                        fontWeight = FontWeight.Bold,
                    )
                    Text(rupees(week.totalPaise), fontWeight = FontWeight.Bold)
                }
            }
            distance[week.monday]?.takeIf { rate > 0 && it.distanceM > 0 }?.let { w ->
                item(key = "fuel-${week.monday}") {
                    // Distance from a replayed or sample ride is demo data too (rule 5).
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.payload_fuel_week, rupees(Fuel.paise(w.distanceM, rate)), km(w.distanceM)),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (w.demo) Demo()
                    }
                }
            }
            items(week.rows, key = { it.id }) { row ->
                // Only entries the rider typed can be taken back; witnessed payouts stay as recorded.
                if (row.manual) {
                    Entry(row, row.id in matched) { Link({ removing = row }) { Text(stringResource(R.string.earnings_remove)) } }
                } else {
                    Entry(row, row.id in matched)
                }
            }
        }
    }

    found?.let { (entries, demo) ->
        val known = remember(entries, rows) { recorded(entries, rows) }
        Found(entries, known, onDismiss = { found = null }) {
            found = null
            val fresh = entries.filterIndexed { i, _ -> i !in known }
            scope.launch(Dispatchers.IO) { graph.store.addPayouts(pendingRows(fresh, demo)) }
        }
    }

    if (failed) {
        AlertDialog(
            onDismissRequest = { failed = false },
            confirmButton = { Link({ failed = false }) { Text(stringResource(R.string.earnings_close)) } },
            text = { Text(stringResource(R.string.earnings_import_failed)) },
        )
    }

    removing?.let { row ->
        AlertDialog(
            onDismissRequest = { removing = null },
            text = { Text(stringResource(R.string.earnings_remove_confirm, rupees(row.amountPaise))) },
            confirmButton = {
                Link({
                    setStatus(row, PayoutRow.REJECTED)
                    removing = null
                }) { Text(stringResource(R.string.earnings_remove), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { Link({ removing = null }) { Text(stringResource(R.string.passport_share_cancel)) } },
        )
    }
    if (adding) {
        Manual(onDismiss = { adding = false }) { amount, kind ->
            adding = false
            val now = System.currentTimeMillis()
            scope.launch(Dispatchers.IO) {
                graph.store.addPayout(
                    PayoutRow(
                        time = now,
                        amountPaise = amount,
                        kind = kind.name,
                        sourcePkg = context.packageName,
                        status = PayoutRow.CONFIRMED,
                        manual = true,
                        dedupe = "manual|$now|${UUID.randomUUID()}",
                    ),
                )
            }
        }
    }
}

@Composable
private fun Access() {
    val context = LocalContext.current
    var on by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        on = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
        onPauseOrDispose {}
    }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.earnings_access_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.earnings_access_why))
            Text(
                stringResource(if (on) R.string.earnings_access_on else R.string.earnings_access_off),
                color = if (on) tokens.success else MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold,
            )
            if (!on) {
                Cta({ context.openSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.earnings_allow_access))
                }
                if (Build.VERSION.SDK_INT >= 33) {
                    Text(stringResource(R.string.earnings_restricted_hint), style = MaterialTheme.typography.bodySmall)
                    Link({
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                        )
                    }) { Text(stringResource(R.string.earnings_app_info)) }
                }
            }
        }
    }
}

@Composable
private fun Entry(row: PayoutRow, bankMatched: Boolean = false, actions: @Composable () -> Unit = {}) {
    val pm = LocalContext.current.packageManager
    val source = when {
        row.manual -> stringResource(R.string.earnings_manual)
        row.sourcePkg == STATEMENT_SOURCE -> stringResource(R.string.earnings_statement)
        row.sourcePkg == History.SOURCE -> stringResource(R.string.earnings_sample_history)
        else -> remember(row.sourcePkg) { label(pm, row.sourcePkg) }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(kindLabel(PayoutKind.valueOf(row.kind))), fontWeight = FontWeight.Bold)
                if (row.demo) Demo()
                if (bankMatched) Mark(stringResource(R.string.bank_matched))
            }
            Text("$source · ${TIME.format(Instant.ofEpochMilli(row.time))}", style = MaterialTheme.typography.bodySmall)
        }
        val amount = signed(row)
        Text(rupees(amount), color = if (amount < 0) tokens.error else tokens.success, fontWeight = FontWeight.Bold)
        actions()
    }
}

@Composable
private fun Found(entries: List<StatementEntry>, known: Set<Int>, onDismiss: () -> Unit, onAdd: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            if (entries.size > known.size) Link(onAdd) { Text(stringResource(R.string.earnings_import_add)) }
        },
        dismissButton = { Link(onDismiss) { Text(stringResource(R.string.earnings_cancel)) } },
        title = { Text(stringResource(R.string.earnings_import_title)) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(if (entries.isEmpty()) R.string.earnings_import_none else R.string.earnings_import_hint))
                entries.forEachIndexed { i, e ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(kindLabel(e.kind)), fontWeight = FontWeight.Bold)
                            Text("${DATE.format(Instant.ofEpochMilli(e.time))} · ${e.description}", style = MaterialTheme.typography.bodySmall)
                            if (i in known) {
                                Text(
                                    stringResource(R.string.earnings_import_recorded),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        Text(rupees(if (e.kind == PayoutKind.DEDUCTION) -e.amountPaise else e.amountPaise))
                    }
                }
            }
        },
    )
}

@Composable
private fun BankCard(graph: Graph) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.bank_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.bank_why), style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.bank_hint)) }, maxLines = 4)
            Ghost(
                {
                    val sms = text
                    text = ""
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { saveBankSms(graph, sms) }
                        Toast.makeText(context, result, Toast.LENGTH_SHORT).show()
                    }
                },
                Modifier.fillMaxWidth(),
                enabled = text.isNotBlank(),
            ) { Text(stringResource(R.string.bank_check)) }
        }
    }
}

@Composable
private fun Demo() {
    Mark(stringResource(R.string.earnings_demo))
}

@Composable
private fun Manual(onDismiss: () -> Unit, onSave: (Long, PayoutKind) -> Unit) {
    var text by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(PayoutKind.PAYOUT) }
    val amount = paise(text)
    val invalid = text.isNotBlank() && amount == null
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Link({ amount?.let { onSave(it, kind) } }, enabled = amount != null) {
                Text(stringResource(R.string.earnings_save))
            }
        },
        dismissButton = { Link(onDismiss) { Text(stringResource(R.string.earnings_cancel)) } },
        title = { Text(stringResource(R.string.earnings_add_manual)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    text,
                    { text = it },
                    label = { Text(stringResource(R.string.earnings_amount)) },
                    singleLine = true,
                    isError = invalid,
                    supportingText = { if (invalid) Text(stringResource(R.string.earnings_amount_invalid)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PayoutKind.entries.forEach {
                        FilterChip(selected = it == kind, onClick = { kind = it }, label = { Text(stringResource(kindLabel(it))) })
                    }
                }
            }
        },
    )
}

// Same week split as the passport, so the Earnings fuel line matches what a lender sees.
private suspend fun weeklyDistance(graph: Graph): Map<LocalDate, Week> {
    val inputs = graph.store.inputs()
    return Scoring.score(inputs.segments, inputs.payouts, inputs.integrity, System.currentTimeMillis()).weeks.associateBy { it.monday }
}
