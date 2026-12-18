package saakshi.rider.passport

import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import saakshi.rider.Graph
import saakshi.rider.R
import saakshi.rider.data.ConsentRow
import saakshi.rider.data.PassportRow
import saakshi.rider.earnings.rupees
import saakshi.shared.passport.Payload
import saakshi.shared.scoring.Band
import saakshi.shared.scoring.Refusal
import java.io.File

@StringRes
private fun reasonText(reason: Refusal) = when (reason) {
    Refusal.MOCK_LOCATION_RECENT -> R.string.passport_refused_mock
    Refusal.NO_HISTORY -> R.string.passport_refused_history
    Refusal.PENDING_ENTRIES -> R.string.passport_refused_pending
}

@Composable
fun PassportScreen(graph: Graph) {
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<Result<Issue>?>(null) }
    var busy by remember { mutableStateOf(false) }
    val consents by remember { graph.store.consents() }.collectAsStateWithLifecycle(emptyList())

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Button(
            {
                busy = true
                scope.launch {
                    result = runCatching { graph.issuer.issue() }
                    busy = false
                }
            },
            Modifier.fillMaxWidth().height(72.dp),
            enabled = !busy,
        ) { Text(stringResource(R.string.passport_generate)) }
        if (busy) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
        when (val it = result?.getOrNull()) {
            is Issue.Refused -> Refused(it.reasons.first())
            is Issue.Issued -> Issued(graph, it)
            null -> Text(stringResource(if (result == null) R.string.passport_intro else R.string.passport_failed))
        }
        Text(stringResource(R.string.passport_consents), style = MaterialTheme.typography.titleMedium)
        if (consents.isEmpty()) Text(stringResource(R.string.passport_consents_empty))
        consents.forEach { Consent(it) }
    }
}

@Composable
private fun Refused(reason: Refusal) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.passport_refused), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(reasonText(reason)))
        }
    }
}

@Composable
private fun Issued(graph: Graph, issued: Issue.Issued) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bitmap = remember(issued.row.qr) { qr(issued.row.qr) }
    val p = issued.payload
    val lang = language(graph.prefs.language, LocalConfiguration.current.locales[0].language)
    var ai by remember(p.id) { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    LaunchedEffect(p.id) { ai = runCatching { explain(graph.llm, p, lang) }.getOrNull() }

    if (p.demo) {
        Text(
            stringResource(R.string.passport_demo),
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.secondary, RoundedCornerShape(8.dp))
                .padding(8.dp),
            color = MaterialTheme.colorScheme.onSecondary,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
    }
    if (bitmap != null) {
        FullBrightness()
        LaunchedEffect(issued.row.id) {
            graph.store.addConsent(ConsentRow(passportId = issued.row.id, action = ConsentRow.SHOWN_QR, time = System.currentTimeMillis()))
        }
        Image(
            bitmap.asImageBitmap(),
            stringResource(R.string.passport_qr),
            Modifier.fillMaxWidth().aspectRatio(1f),
            filterQuality = FilterQuality.None,
        )
    } else {
        Text(stringResource(R.string.passport_too_long))
    }
    Text(p.id, style = MaterialTheme.typography.titleMedium)
    Fact(R.string.passport_weeks, p.summary.weeksCovered.toString())
    Fact(R.string.passport_weekly_income, rupees(p.summary.weeklyIncomeMedianPaise))
    Fact(R.string.passport_weekly_hours, active(p.summary.weeklyActiveMinMedian))
    Fact(
        R.string.passport_per_hour,
        if (rated(p.summary)) rupees(p.summary.earningsPerActiveHourPaise) else stringResource(R.string.passport_per_hour_none),
    )
    Fact(R.string.passport_days, p.summary.daysWorkedTotal.toString())
    Fact(R.string.passport_band, p.summary.stabilityBand.name)
    Explanation(p, ai)
    Text(stringResource(R.string.passport_generated_in, issued.ms), style = MaterialTheme.typography.bodySmall)
    OutlinedButton({ asking = true }, Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.passport_share))
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.passport_share_with)) },
            text = {
                OutlinedTextField(
                    note,
                    { note = it.take(60) },
                    label = { Text(stringResource(R.string.passport_share_note)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton({
                    asking = false
                    scope.launch {
                        val row = ConsentRow(
                            passportId = issued.row.id,
                            action = ConsentRow.SHARED_FILE,
                            time = System.currentTimeMillis(),
                            note = note.trim().ifEmpty { null },
                        )
                        graph.store.addConsent(row)
                        share(context, issued.row)
                    }
                }) { Text(stringResource(R.string.passport_share)) }
            },
            dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.passport_share_cancel)) } },
        )
    }
}

@Composable
private fun Explanation(p: Payload, ai: String?) {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(ai ?: standard(p))
            Text(
                stringResource(if (ai != null) R.string.passport_explained_ai else R.string.passport_explained_standard),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun standard(p: Payload): String {
    val s = p.summary
    val i = p.integrity
    val band = when (s.stabilityBand) {
        Band.A -> stringResource(R.string.passport_explain_band_a, percent(s.cvPermille))
        Band.B -> stringResource(R.string.passport_explain_band_b, percent(s.cvPermille))
        Band.C -> stringResource(R.string.passport_explain_band_c, percent(s.cvPermille))
        Band.INSUFFICIENT -> stringResource(R.string.passport_explain_band_none)
    }
    val checks = if (i.mockFixes + i.teleports + i.motionMismatchMin == 0) {
        stringResource(R.string.passport_explain_clean)
    } else {
        stringResource(R.string.passport_explain_flags, i.mockFixes, i.teleports, i.motionMismatchMin)
    }
    return listOfNotNull(
        stringResource(
            R.string.passport_explain_summary,
            s.weeksCovered,
            p.period.from,
            p.period.to,
            rupees(s.weeklyIncomeMedianPaise),
            active(s.weeklyActiveMinMedian),
            s.daysWorkedTotal,
        ),
        if (rated(s)) stringResource(R.string.passport_explain_rate, rupees(s.earningsPerActiveHourPaise)) else null,
        band,
        if (s.unwitnessedWeeks > 0) stringResource(R.string.passport_explain_unwitnessed, s.unwitnessedWeeks) else null,
        checks,
    ).joinToString(" ")
}

@Composable
private fun active(minutes: Int) = stringResource(R.string.lender_hours_min, minutes / 60, minutes % 60)

@Composable
private fun Consent(row: ConsentRow) {
    val context = LocalContext.current
    val time = DateUtils.formatDateTime(context, row.time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH)
    Column {
        Text(
            stringResource(if (row.action == ConsentRow.SHOWN_QR) R.string.passport_consent_qr else R.string.passport_consent_file),
            fontWeight = FontWeight.Bold,
        )
        Text("$time · ${row.passportId}", style = MaterialTheme.typography.bodySmall)
        row.note?.let { Text(stringResource(R.string.passport_consent_with, it), style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun Fact(@StringRes label: Int, value: String) {
    Row {
        Text(stringResource(label), Modifier.weight(1f))
        Text(value, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FullBrightness() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val before = window.attributes.screenBrightness
        window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL }
        onDispose { window.attributes = window.attributes.apply { screenBrightness = before } }
    }
}

private suspend fun share(context: Context, row: PassportRow) {
    val file = withContext(Dispatchers.IO) {
        File(context.cacheDir, "share").apply { mkdirs() }.resolve("${row.id}.saakshi").apply { writeText(row.file) }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/vnd.saakshi+json")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.passport_share)))
}
