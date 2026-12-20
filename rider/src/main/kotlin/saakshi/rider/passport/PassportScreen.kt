package saakshi.rider.passport

import android.content.Context
import android.content.Intent
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import saakshi.rider.earnings.BankCount
import saakshi.rider.earnings.rupees
import saakshi.rider.lender.day
import saakshi.rider.lender.ist
import saakshi.rider.lender.istDate
import saakshi.rider.lender.money
import saakshi.rider.lender.restoredText
import saakshi.rider.ui.Cta
import saakshi.rider.ui.Dots
import saakshi.rider.ui.Flip
import saakshi.rider.ui.Ghost
import saakshi.rider.ui.Link
import saakshi.rider.ui.Mark
import saakshi.rider.ui.Round
import saakshi.rider.ui.Tilt
import saakshi.rider.ui.tokens
import saakshi.shared.coach.Tip
import saakshi.shared.coach.TipCode
import saakshi.shared.integrity.Anomalies
import saakshi.shared.integrity.Anomaly
import saakshi.shared.integrity.AnomalyType
import saakshi.shared.passport.Export
import saakshi.shared.passport.Passport
import saakshi.shared.passport.Payload
import saakshi.shared.passport.band
import saakshi.shared.scoring.Band
import saakshi.shared.scoring.Bounds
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
    val result by graph.issuer.last.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    val consents by remember { graph.store.consents() }.collectAsStateWithLifecycle(emptyList())

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Options(graph)
        Cta(
            {
                busy = true
                scope.launch {
                    val made = runCatching { graph.issuer.issue() }
                    graph.issuer.last.value = made
                    // Logged once per passport, when its QR first goes on screen, not on every visit to this tab.
                    (made.getOrNull() as? Issue.Issued)?.takeIf { qr(it.row.qr) != null }?.let {
                        graph.store.addConsent(ConsentRow(passportId = it.row.id, action = ConsentRow.SHOWN_QR, time = System.currentTimeMillis()))
                    }
                    busy = false
                }
            },
            Modifier.fillMaxWidth().height(72.dp),
            enabled = !busy,
        ) { Text(stringResource(R.string.passport_generate)) }
        if (busy) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
        // Recomputed after each attempt so the tips follow what the rider just saw.
        val coaching by produceState<Coaching?>(null, result) { value = runCatching { graph.issuer.tips() }.getOrNull() }
        val flags = coaching?.flags.orEmpty()
        when (val it = result?.getOrNull()) {
            is Issue.Refused -> Refused(it.reasons.first())
            is Issue.Issued -> Issued(graph, it, flags)
            null -> Text(stringResource(if (result == null) R.string.passport_intro else R.string.passport_failed))
        }
        // A warning only: flags never refuse a passport. Once one is issued they move into its explanation.
        if (flags.isNotEmpty() && result?.getOrNull() !is Issue.Issued) {
            OutlinedCard(border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary)) { Flags(flags, Modifier.padding(16.dp)) }
        }
        coaching?.takeIf { it.tips.isNotEmpty() }?.let { Coach(it) }
        Dots()
        Text(stringResource(R.string.passport_consents), style = MaterialTheme.typography.titleMedium)
        if (consents.isEmpty()) Text(stringResource(R.string.passport_consents_empty))
        consents.forEach { Consent(it) }
    }
}

@Composable
private fun Options(graph: Graph) {
    var days by remember { mutableIntStateOf(graph.prefs.passportDays) }
    var band by remember { mutableStateOf(graph.prefs.passportBand) }
    Text(stringResource(R.string.payload_validity), style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Passport.VALIDITY_DAYS.forEach { n ->
            Row(
                Modifier.weight(1f).selectable(n == days, role = Role.RadioButton) { days = n; graph.prefs.passportDays = n },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(n == days, onClick = null)
                Text(pluralStringResource(R.plurals.payload_days, n, n), Modifier.padding(start = 4.dp))
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().toggleable(band, role = Role.Switch) { band = it; graph.prefs.passportBand = it },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.payload_band_toggle), Modifier.weight(1f).padding(end = 8.dp))
        Switch(band, onCheckedChange = null)
    }
    Text(stringResource(R.string.payload_band_toggle_note), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Refused(reason: Refusal) {
    OutlinedCard(border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.passport_refused), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(reasonText(reason)))
        }
    }
}

@Composable
private fun Coach(coaching: Coaching) {
    OutlinedCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.coach_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (coaching.demo) Mark(stringResource(R.string.shift_demo))
            }
            coaching.tips.forEach { Text("· " + tipText(it)) }
            Text(stringResource(R.string.coach_source), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun tipText(tip: Tip): String {
    val n = tip.args.firstOrNull() ?: 0
    return when (tip.code) {
        TipCode.MOCK_WAIT -> pluralStringResource(R.plurals.coach_mock_wait, n, n)
        TipCode.CONFIRM_PENDING -> pluralStringResource(R.plurals.coach_pending, n, n)
        TipCode.WEEKS_TO_BAND -> pluralStringResource(R.plurals.coach_weeks_band, n, n)
        TipCode.NO_INCOME -> stringResource(R.string.coach_no_income)
        TipCode.KEEP_GPS -> stringResource(R.string.coach_gps)
        TipCode.KEEP_TRACKING -> pluralStringResource(R.plurals.coach_tracking, n, n)
        TipCode.STEADY_TO_A -> stringResource(R.string.coach_steady_a, tip.args[0], tip.args[1])
        TipCode.STEADY_TO_B -> stringResource(R.string.coach_steady_b, tip.args[0], tip.args[1])
        TipCode.WEEKS_TO_FULL -> pluralStringResource(R.plurals.coach_weeks_full, n, n)
        TipCode.READY -> stringResource(R.string.coach_ready)
    }
}

@Composable
private fun Issued(graph: Graph, issued: Issue.Issued, flags: List<Anomaly>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bitmap = remember(issued.row.qr) { qr(issued.row.qr) }
    val p = issued.payload
    val lang = language(graph.prefs.language, LocalConfiguration.current.locales[0].language)
    var ai by remember(p.id) { mutableStateOf<String?>(null) }
    // The consent action being asked about: SHARED_FILE (.saakshi) or SHARED_JSON (export for lender systems).
    var asking by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("") }
    LaunchedEffect(p.id) { ai = runCatching { explain(graph.llm, p, lang) }.getOrNull() }

    if (p.demo) {
        Text(
            stringResource(R.string.passport_demo),
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.secondary, Round)
                .padding(8.dp),
            color = MaterialTheme.colorScheme.onSecondary,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
    }
    if (bitmap != null) FullBrightness()
    val t = tokens
    val face = Modifier.border(1.dp, t.rule, OUTER).padding(4.dp).border(1.dp, t.rule, INNER).clip(INNER).background(t.canvas)
    Tilt(Modifier.fillMaxWidth()) {
        Flip(
            stringResource(R.string.passport_flip_details),
            stringResource(R.string.passport_flip_qr),
            Modifier.fillMaxWidth(),
            back = {
                // Scrolls: the back shares the QR face's height, and Tamil or Hindi rows can be taller than it.
                Column(
                    face.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CardHeader(p.demo)
                    Text(p.id, style = MaterialTheme.typography.titleMedium)
                    Fact(R.string.passport_weeks, p.summary.weeksCovered.toString())
                    Fact(R.string.passport_weekly_income, income(p))
                    Fact(R.string.passport_weekly_hours, active(p.summary.weeklyActiveMinMedian))
                    // A band passport leaves the per-hour figure out on purpose; "not enough work" would be wrong.
                    if (!p.band) {
                        Fact(
                            R.string.passport_per_hour,
                            p.summary.earningsPerActiveHourPaise?.takeIf { rated(p.summary) }?.let(::rupees) ?: stringResource(R.string.passport_per_hour_none),
                        )
                    }
                    p.expenses?.let { Fact(R.string.payload_net, money(it.weeklyNetMedianPaise, it.weeklyNetBandPaise)) }
                    Fact(R.string.passport_days, p.summary.daysWorkedTotal.toString())
                    Fact(R.string.passport_band, p.summary.stabilityBand.name)
                }
            },
        ) {
            Column(face.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CardHeader(p.demo)
                if (bitmap != null) {
                    Image(
                        bitmap.asImageBitmap(),
                        stringResource(R.string.passport_qr),
                        Modifier.fillMaxWidth().aspectRatio(1f).clip(Round).background(Color.White).padding(8.dp),
                        filterQuality = FilterQuality.None,
                    )
                } else {
                    Text(stringResource(R.string.passport_too_long))
                }
                Text(p.id, style = MaterialTheme.typography.bodySmall)
                Restored(p)
            }
        }
    }
    Text(
        stringResource(R.string.passport_flip_hint),
        Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
    )
    p.expiresAt?.let {
        Text(stringResource(R.string.payload_valid_until_line, istDate(it)), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
    }
    Explanation(p, ai, flags)
    BankCount(graph)
    Text(stringResource(R.string.passport_generated_in, issued.ms), style = MaterialTheme.typography.bodySmall)
    Ghost({ asking = ConsentRow.SHARED_FILE }, Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.passport_share))
    }
    Ghost({ asking = ConsentRow.SHARED_JSON }, Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.passport_export_json))
    }
    Text(stringResource(if (p.band) R.string.passport_export_note_band else R.string.passport_export_note), style = MaterialTheme.typography.bodySmall)
    asking?.let { action ->
        AlertDialog(
            onDismissRequest = { asking = null },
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
                Link({
                    asking = null
                    scope.launch {
                        val row = ConsentRow(
                            passportId = issued.row.id,
                            action = action,
                            time = System.currentTimeMillis(),
                            note = note.trim().ifEmpty { null },
                        )
                        graph.store.addConsent(row)
                        if (action == ConsentRow.SHARED_JSON) export(context, issued) else share(context, issued.row)
                    }
                }) { Text(stringResource(label(action))) }
            },
            dismissButton = { Link({ asking = null }) { Text(stringResource(R.string.passport_share_cancel)) } },
        )
    }
}

private val OUTER = RoundedCornerShape(24.dp)
private val INNER = RoundedCornerShape(20.dp)

@Composable
private fun CardHeader(demo: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.passport_card), Modifier.weight(1f), color = tokens.contrast, fontWeight = FontWeight.Bold)
        if (demo) Mark(stringResource(R.string.shift_demo))
    }
}

@Composable
private fun Explanation(p: Payload, ai: String?, flags: List<Anomaly>) {
    OutlinedCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(ai ?: standard(p))
            Text(
                stringResource(if (ai != null) R.string.passport_explained_ai else R.string.passport_explained_standard),
                style = MaterialTheme.typography.labelSmall,
            )
            if (flags.isNotEmpty()) Flags(flags)
        }
    }
}

// shortcut: shows the first FLAGS_SHOWN flags only; add a full list screen if riders hit more.
private const val FLAGS_SHOWN = 5

@Composable
private fun Flags(flags: List<Anomaly>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.anomaly_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (flags.any { it.demo }) Mark(stringResource(R.string.shift_demo))
        }
        flags.take(FLAGS_SHOWN).forEach { Text("· " + flagText(it)) }
        if (flags.size > FLAGS_SHOWN) Text("· …")
        Text(stringResource(R.string.anomaly_note), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun flagText(a: Anomaly): String {
    val date = istDate(a.time)
    val text = when (a.type) {
        AnomalyType.BACKDATED -> stringResource(R.string.anomaly_backdated, a.ids.first(), date, (Anomalies.BACKDATE_MS / 86_400_000).toInt())
        AnomalyType.PAYOUT_WITHOUT_SHIFT -> stringResource(R.string.anomaly_no_shift, a.ids.first(), date, (Anomalies.SHIFT_WINDOW_MS / 3_600_000).toInt())
        AnomalyType.INCOME_JUMP -> stringResource(R.string.anomaly_jump, date, Anomalies.JUMP_FACTOR.toInt())
    }
    return text + " " + stringResource(R.string.anomaly_ids, a.ids.joinToString(limit = 8) { "#$it" })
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
            day(p.period.from),
            day(p.period.to),
            income(p),
            active(s.weeklyActiveMinMedian),
            s.daysWorkedTotal,
        ),
        if (p.band) stringResource(R.string.payload_explain_band) else null,
        s.earningsPerActiveHourPaise?.takeIf { rated(s) }?.let { stringResource(R.string.passport_explain_rate, rupees(it)) },
        p.expenses?.let {
            stringResource(R.string.payload_explain_fuel, rupees(it.fuelPaisePerKm), rupees(it.weeklyFuelMedianPaise), money(it.weeklyNetMedianPaise, it.weeklyNetBandPaise))
        },
        band,
        if (s.unwitnessedWeeks > 0) stringResource(R.string.passport_explain_unwitnessed, s.unwitnessedWeeks) else null,
        checks,
    ).joinToString(" ")
}

@Composable
private fun income(p: Payload) = money(p.summary.weeklyIncomeMedianPaise, p.summary.weeklyIncomeBandPaise)

@Composable
private fun money(exact: Long?, band: Bounds?): String {
    val res = LocalResources.current
    return money(exact, band) { id, args -> res.getString(id, *args) }
}

@Composable
private fun active(minutes: Int) = stringResource(R.string.lender_hours_min, minutes / 60, minutes % 60)

@Composable
private fun Consent(row: ConsentRow) {
    val time = ist("d MMM, HH:mm", row.time)
    Column {
        Text(
            stringResource(
                when (row.action) {
                    ConsentRow.SHOWN_QR -> R.string.passport_consent_qr
                    ConsentRow.SHARED_JSON -> R.string.passport_consent_json
                    else -> R.string.passport_consent_file
                },
            ),
            fontWeight = FontWeight.Bold,
        )
        Text("$time · ${row.passportId}", style = MaterialTheme.typography.bodySmall)
        row.note?.let { Text(stringResource(R.string.passport_consent_with, it), style = MaterialTheme.typography.bodySmall) }
    }
}

// The lender sees the same line (D53).
@Composable
private fun Restored(p: Payload) {
    val res = LocalResources.current
    restoredText(p.restored?.weeks ?: 0) { id, args -> res.getString(id, *args) }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun Fact(@StringRes label: Int, value: String) {
    // Both sides weighted: an unweighted value took the full width and squeezed the label to one letter per line.
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(label), Modifier.weight(1f))
        Text(value, Modifier.weight(1f), fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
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

private fun label(action: String) = if (action == ConsentRow.SHARED_JSON) R.string.passport_export_json else R.string.passport_share

private suspend fun share(context: Context, row: PassportRow) =
    send(context, "${row.id}.saakshi", row.file, "application/vnd.saakshi+json", label(ConsentRow.SHARED_FILE))

// Offline JSON for lender systems (D55): the same signed file plus weekly rows, left out for a range passport.
private suspend fun export(context: Context, issued: Issue.Issued) =
    send(context, "saakshi-${issued.row.id}.json", Export.json(issued.row.file, issued.weeks), "application/json", label(ConsentRow.SHARED_JSON))

private suspend fun send(context: Context, name: String, text: String, type: String, title: Int) {
    val file = withContext(Dispatchers.IO) {
        File(context.cacheDir, "share").apply { mkdirs() }.resolve(name).apply { writeText(text) }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType(type)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, context.getString(title)))
}
