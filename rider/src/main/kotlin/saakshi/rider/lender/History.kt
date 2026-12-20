package saakshi.rider.lender

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import saakshi.rider.R
import saakshi.rider.earnings.rupees
import saakshi.rider.data.CheckRow
import saakshi.rider.ui.Mark
import saakshi.rider.ui.tokens
import saakshi.shared.passport.Reason
import saakshi.shared.passport.Status

const val KEEP_CHECKS = 200
const val MAX_ID = 64
private const val FILE_NOT_ATTESTED = "NOT_ATTESTED_FILE"

// Only what a lender needs to recall a check: no passport text, no subject key.
fun historyRow(o: Outcome): CheckRow {
    val v = o.verdict
    return CheckRow(
        time = o.at,
        status = v.status.name,
        reason = if (o.file && v.reason == Reason.NOT_ATTESTED) FILE_NOT_ATTESTED else v.reason?.name,
        passportId = v.payload?.id?.take(MAX_ID),
        weeklyPaise = v.payload?.summary?.weeklyIncomeMedianPaise?.takeIf { v.status != Status.INVALID },
        demo = v.demo,
        restoredWeeks = v.payload?.restored?.weeks?.takeIf { v.status != Status.INVALID } ?: 0,
    )
}

@Composable
fun History(check: Check) {
    val rows by remember { check.history() }.collectAsStateWithLifecycle(emptyList())
    Text(stringResource(R.string.history_title), style = MaterialTheme.typography.titleMedium)
    if (rows.isEmpty()) Text(stringResource(R.string.history_empty), style = MaterialTheme.typography.bodySmall)
    rows.forEach { Entry(it) }
}

@Composable
private fun Entry(row: CheckRow) {
    val res = LocalResources.current
    val status = Status.valueOf(row.status)
    // A plain record, not a card: history rows cannot be opened again (no passport text is kept).
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HorizontalDivider(color = tokens.hairline)
        Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(label(status)), color = if (isSystemInDarkTheme()) tint(status) else ink(status), fontWeight = FontWeight.Bold)
                if (row.demo) Mark(stringResource(R.string.history_demo))
            }
            Text(istTime(row.time), style = MaterialTheme.typography.bodySmall)
            Text(row.passportId?.let { stringResource(R.string.history_id, it) } ?: stringResource(R.string.history_no_id))
            row.weeklyPaise?.let { Text(stringResource(R.string.history_weekly, rupees(it))) }
            restoredText(row.restoredWeeks) { id, args -> res.getString(id, *args) }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (status != Status.VALID) {
                val reason = row.reason?.let { name -> Reason.entries.firstOrNull { it.name == name } } ?: Reason.NOT_ATTESTED.takeIf { row.reason == FILE_NOT_ATTESTED }
                Text(stringResource(detail(status, reason, file = row.reason == FILE_NOT_ATTESTED)), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun label(status: Status) = when (status) {
    Status.VALID -> R.string.lender_valid
    Status.UNVERIFIED -> R.string.history_unverified
    Status.EXPIRED -> R.string.payload_expired
    Status.INVALID -> R.string.lender_invalid
}
