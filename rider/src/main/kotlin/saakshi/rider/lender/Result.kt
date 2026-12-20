package saakshi.rider.lender

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import saakshi.rider.BuildConfig
import saakshi.rider.R
import saakshi.rider.ui.Card
import saakshi.rider.ui.Cta
import saakshi.rider.ui.Frame
import saakshi.rider.ui.Ghost
import saakshi.rider.ui.Mark
import saakshi.rider.ui.Unfold
import saakshi.rider.ui.tokens
import saakshi.shared.passport.Payload
import saakshi.shared.passport.Status

private val Green = Color(0xFF13862E)
private val Yellow = Color(0xFFFBCA00)
private val Amber = Color(0xFF8A6D00)
private val Orange = Color(0xFFB34700)
val Red = Color(0xFFC4271B)

@Composable
fun Result(outcome: Outcome?, onDone: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        // Drawn first, so it sits behind the figures; the banner carries the DEMO label for TalkBack.
        if (outcome?.verdict?.demo == true && !outcome.notPassport) {
            Text(
                stringResource(R.string.lender_demo_data),
                Modifier.align(Alignment.Center).rotate(-30f).clearAndSetSemantics {},
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                fontSize = 64.sp,
                fontWeight = FontWeight.Black,
            )
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (outcome == null) {
                CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                Text(stringResource(R.string.lender_checking), Modifier.align(Alignment.CenterHorizontally))
                return@Column
            }
            val verdict = outcome.verdict
            if (outcome.notPassport) {
                NotPassport(onDone)
                return@Column
            }
            Unfold(Modifier.fillMaxWidth()) { Banner(outcome) }
            if (verdict.status == Status.INVALID) {
                Text(stringResource(R.string.lender_invalid_action), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            }
            if (verdict.stale) Text(stringResource(R.string.lender_stale), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            if (verdict.status == Status.UNVERIFIED && !outcome.file) Text(stringResource(R.string.lender_unverified_key), fontWeight = FontWeight.Bold)
            expiredKey(verdict, outcome.file)?.let { Text(stringResource(it), fontWeight = FontWeight.Bold) }
            if (verdict.status != Status.INVALID) verdict.payload?.let {
                Summary(it)
                if (verdict.status == Status.VALID || verdict.status == Status.UNVERIFIED) LoanCard(it, unverified = verdict.status == Status.UNVERIFIED)
            }
            Text(stringResource(R.string.lender_verified_in, outcome.ms), style = MaterialTheme.typography.bodySmall)
            SavePdf(outcome)
            Cta(onDone, Modifier.fillMaxWidth()) { Text(stringResource(R.string.lender_check_another)) }
        }
    }
}

@Composable
private fun NotPassport(onDone: () -> Unit) {
    Frame(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.lender_not_passport_title), color = tokens.contrast, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.lender_not_passport))
    }
    Cta(onDone, Modifier.fillMaxWidth()) { Text(stringResource(R.string.lender_check_another)) }
}

@Composable
private fun Banner(outcome: Outcome) {
    val res = LocalResources.current
    val status = outcome.verdict.status
    val ink = if (status == Status.UNVERIFIED) Color.Black else Color.White
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, tint(status), Card)
            .padding(4.dp)
            .background(tint(status), RoundedCornerShape(14.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(headline(status)),
            color = ink,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(verdictText(outcome.verdict, outcome.file) { id, args -> res.getString(id, *args) }, color = ink, textAlign = TextAlign.Center)
        if (outcome.verdict.demo) Mark(stringResource(R.string.lender_demo_data))
    }
}

@Composable
private fun Summary(p: Payload) {
    val res = LocalResources.current
    summary(p) { id, args -> res.getString(id, *args) }.forEach { line ->
        when (line.kind) {
            Kind.ROW -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(line.text, Modifier.weight(1f).padding(end = 12.dp))
                Text(line.value, fontWeight = FontWeight.Bold)
            }
            Kind.RULE -> HorizontalDivider()
            Kind.HEADING -> Text(line.text, fontWeight = FontWeight.Bold)
            else -> Text(line.text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SavePdf(outcome: Outcome) {
    val context = LocalContext.current
    val res = LocalResources.current
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val report = report(outcome, BuildConfig.VERSION_NAME) { id, args -> res.getString(id, *args) }
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { writePdf(report, it) } }.isSuccess
            }
            Toast.makeText(context, if (saved) R.string.lender_pdf_saved else R.string.lender_pdf_failed, Toast.LENGTH_SHORT).show()
        }
    }
    Ghost({ save.launch(fileName(outcome.verdict, outcome.at)) }, Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.lender_pdf_save))
    }
}

/** Status colour for text on a light page: the banner yellow is too pale for that. */
fun ink(status: Status) = if (status == Status.UNVERIFIED) Amber else tint(status)

fun tint(status: Status) = when (status) {
    Status.VALID -> Green
    Status.UNVERIFIED -> Yellow
    Status.EXPIRED -> Orange
    Status.INVALID -> Red
}
