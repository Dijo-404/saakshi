package saakshi.rider.earnings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import saakshi.rider.BuildConfig
import saakshi.rider.Graph
import saakshi.rider.R
import saakshi.rider.data.PayoutRow
import saakshi.shared.model.PayoutKind
import saakshi.shared.time.Ist
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.UUID

private val TIME = DateTimeFormatter.ofPattern("d MMM, HH:mm").withZone(Ist.ZONE)
private val DAY = DateTimeFormatter.ofPattern("d MMM")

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
    val pending = rows.filter { it.status == PayoutRow.PENDING }
    val ledger = remember(rows) { weeks(rows.filter { it.status == PayoutRow.CONFIRMED }) }
    var adding by remember { mutableStateOf(false) }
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
        if (BuildConfig.LOGGER) item { EvalCard(graph.llm) }
        item { Text(stringResource(R.string.earnings_pending), style = MaterialTheme.typography.titleLarge) }
        if (pending.isEmpty()) item { Text(stringResource(R.string.earnings_none_pending)) }
        items(pending, key = { it.id }) { row ->
            Entry(row) {
                val confirm = stringResource(R.string.earnings_confirm)
                val reject = stringResource(R.string.earnings_reject)
                FilledTonalButton({ setStatus(row, PayoutRow.CONFIRMED) }) {
                    Text("✓", Modifier.semantics { contentDescription = confirm })
                }
                TextButton({ setStatus(row, PayoutRow.REJECTED) }) {
                    Text("✗", Modifier.semantics { contentDescription = reject })
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.earnings_ledger), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                OutlinedButton({ adding = true }) { Text(stringResource(R.string.earnings_add_manual)) }
            }
        }
        if (ledger.isEmpty()) item { Text(stringResource(R.string.earnings_ledger_empty)) }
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
            items(week.rows, key = { it.id }) { Entry(it) }
        }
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
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.earnings_access_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.earnings_access_why))
            Text(
                stringResource(if (on) R.string.earnings_access_on else R.string.earnings_access_off),
                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold,
            )
            if (!on) {
                Button({ context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.earnings_allow_access))
                }
                if (Build.VERSION.SDK_INT >= 33) {
                    Text(stringResource(R.string.earnings_restricted_hint), style = MaterialTheme.typography.bodySmall)
                    TextButton({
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
private fun Entry(row: PayoutRow, actions: @Composable () -> Unit = {}) {
    val pm = LocalContext.current.packageManager
    val source = if (row.manual) stringResource(R.string.earnings_manual) else remember(row.sourcePkg) { label(pm, row.sourcePkg) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(kindLabel(PayoutKind.valueOf(row.kind))), fontWeight = FontWeight.Bold)
                if (row.demo) Demo()
            }
            Text("$source · ${TIME.format(Instant.ofEpochMilli(row.time))}", style = MaterialTheme.typography.bodySmall)
        }
        Text(rupees(signed(row)), style = MaterialTheme.typography.titleMedium)
        actions()
    }
}

@Composable
private fun Demo() {
    Text(
        stringResource(R.string.earnings_demo),
        Modifier
            .background(MaterialTheme.colorScheme.secondary, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp),
        color = MaterialTheme.colorScheme.onSecondary,
        style = MaterialTheme.typography.labelSmall,
    )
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
            TextButton({ amount?.let { onSave(it, kind) } }, enabled = amount != null) {
                Text(stringResource(R.string.earnings_save))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.earnings_cancel)) } },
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
