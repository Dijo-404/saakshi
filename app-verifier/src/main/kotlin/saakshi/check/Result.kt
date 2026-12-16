package saakshi.check

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import saakshi.shared.passport.Payload
import saakshi.shared.passport.Reason
import saakshi.shared.passport.Status
import saakshi.shared.scoring.Band

private val Green = Color(0xFF1F6F4A)
private val Yellow = Color(0xFFE0A526)
private val Red = Color(0xFFB3261E)

@Composable
fun Result(outcome: Outcome?, onDone: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (outcome == null) {
                CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                Text(stringResource(R.string.checking), Modifier.align(Alignment.CenterHorizontally))
                return@Column
            }
            val verdict = outcome.verdict
            Banner(verdict.status, verdict.reason)
            if (verdict.stale) Text(stringResource(R.string.stale), color = Red, fontWeight = FontWeight.Bold)
            if (verdict.status == Status.UNVERIFIED) Text(stringResource(R.string.unverified_key), fontWeight = FontWeight.Bold)
            if (verdict.status != Status.INVALID) verdict.payload?.let { Summary(it) }
            Text(stringResource(R.string.verified_in, outcome.ms), style = MaterialTheme.typography.bodySmall)
            Button(onDone, Modifier.fillMaxWidth()) { Text(stringResource(R.string.check_another)) }
        }
        if (outcome?.verdict?.demo == true) {
            Text(
                stringResource(R.string.demo_data),
                Modifier.align(Alignment.Center).rotate(-30f),
                color = Red.copy(alpha = 0.3f),
                fontSize = 64.sp,
                fontWeight = FontWeight.Black,
            )
        }
    }
}

@Composable
private fun Banner(status: Status, reason: Reason?) {
    val (color, headline) = when (status) {
        Status.VALID -> Green to R.string.valid
        Status.UNVERIFIED -> Yellow to R.string.unverified
        Status.INVALID -> Red to R.string.invalid
    }
    val detail = when {
        status == Status.VALID -> R.string.valid_detail
        status == Status.UNVERIFIED && reason == Reason.CERT_NOT_PINNED -> R.string.reason_cert_not_pinned
        status == Status.UNVERIFIED -> R.string.reason_not_attested
        else -> reasonText(reason ?: Reason.UNREADABLE)
    }
    Surface(color = color, contentColor = Color.White, shape = MaterialTheme.shapes.large) {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(headline),
                fontSize = if (status == Status.UNVERIFIED) 28.sp else 44.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
            )
            Text(stringResource(detail), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Summary(p: Payload) {
    val s = p.summary
    val i = p.integrity
    Line(R.string.weekly_income, rupees(s.weeklyIncomeMedianPaise))
    Line(R.string.hours_week, stringResource(R.string.hours_min, s.weeklyActiveMinMedian / 60, s.weeklyActiveMinMedian % 60))
    Line(R.string.days_worked, s.daysWorkedTotal.toString())
    Line(R.string.band, s.stabilityBand.name)
    Text(stringResource(bandText(s.stabilityBand)), style = MaterialTheme.typography.bodyMedium)
    HorizontalDivider()
    Text(stringResource(R.string.integrity), fontWeight = FontWeight.Bold)
    Line(R.string.mock_fixes, i.mockFixes.toString())
    Line(R.string.teleports, i.teleports.toString())
    Line(R.string.motion_mismatch, i.motionMismatchMin.toString())
    Line(R.string.unwitnessed, s.unwitnessedWeeks.toString())
    HorizontalDivider()
    Line(R.string.period, "${p.period.from} – ${p.period.to}")
    Line(R.string.weeks, s.weeksCovered.toString())
    Line(R.string.issued, istDate(p.issuedAt))
    Line(R.string.passport_id, p.id)
}

@Composable
private fun Line(label: Int, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(label), Modifier.weight(1f))
        Text(value, fontWeight = FontWeight.Bold)
    }
}

private fun bandText(band: Band) = when (band) {
    Band.A -> R.string.band_a
    Band.B -> R.string.band_b
    Band.C -> R.string.band_c
    Band.INSUFFICIENT -> R.string.band_insufficient
}

private fun reasonText(reason: Reason) = when (reason) {
    Reason.UNREADABLE -> R.string.reason_unreadable
    Reason.UNSUPPORTED -> R.string.reason_unsupported
    Reason.TAMPERED -> R.string.reason_tampered
    Reason.SUBJECT -> R.string.reason_subject
    Reason.CHAIN -> R.string.reason_chain
    Reason.KEY_MISMATCH -> R.string.reason_key_mismatch
    Reason.APP -> R.string.reason_app
    Reason.SECURITY_LEVEL -> R.string.reason_security_level
    Reason.BOOT_STATE -> R.string.reason_boot_state
    Reason.CHALLENGE -> R.string.reason_challenge
    Reason.NOT_ATTESTED -> R.string.reason_not_attested
    Reason.CERT_NOT_PINNED -> R.string.reason_cert_not_pinned
}
