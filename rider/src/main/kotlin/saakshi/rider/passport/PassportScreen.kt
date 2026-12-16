package saakshi.rider.passport

import android.content.Context
import android.content.Intent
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import saakshi.rider.Graph
import saakshi.rider.R
import saakshi.rider.data.PassportRow
import saakshi.rider.earnings.rupees
import saakshi.shared.passport.Payload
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
            is Issue.Issued -> Issued(it)
            null -> Text(stringResource(if (result == null) R.string.passport_intro else R.string.passport_failed))
        }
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
private fun Issued(issued: Issue.Issued) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bitmap = remember(issued.row.qr) { qr(issued.row.qr) }
    val p = issued.payload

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
    Fact(R.string.passport_weekly_hours, (p.summary.weeklyActiveMinMedian / 60).toString())
    Fact(R.string.passport_per_hour, rupees(p.summary.earningsPerActiveHourPaise))
    Fact(R.string.passport_days, p.summary.daysWorkedTotal.toString())
    Fact(R.string.passport_band, p.summary.stabilityBand.name)
    Text(stringResource(R.string.passport_generated_in, issued.ms), style = MaterialTheme.typography.bodySmall)
    OutlinedButton({ scope.launch { share(context, issued.row) } }, Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.passport_share))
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
