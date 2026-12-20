package saakshi.rider.lender

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import saakshi.rider.R
import saakshi.rider.ui.Frame
import saakshi.shared.loan.Afford
import saakshi.shared.loan.Guide
import saakshi.shared.loan.NoGuide
import saakshi.shared.passport.Payload

val TENURES = listOf(6, 12, 18, 24)
const val DEFAULT_TENURE = 12
const val DEFAULT_RATE_PCT = 24

/** The one place that picks which verified income the guide relies on. A BAND passport (D48) gives its band's lower bound. */
fun loanIncome(p: Payload): Long = p.summary.weeklyIncomeMedianPaise ?: p.summary.weeklyIncomeBandPaise?.min ?: 0

fun loanGuide(p: Payload, months: Int, ratePct: Int): Guide =
    Afford.guide(loanIncome(p), p.summary.stabilityBand, p.summary.weeksCovered, p.summary.unwitnessedWeeks, months, ratePct * 100)

/** Guide figures as report lines, shared by the result card and the PDF. */
fun loanLines(p: Payload, months: Int, ratePct: Int, str: (Int, Array<out Any>) -> String): List<Line> {
    fun s(id: Int, vararg args: Any) = str(id, args)
    return when (val g = loanGuide(p, months, ratePct)) {
        is Guide.Ok -> listOf(
            Line(Kind.ROW, s(R.string.loan_max_emi), rupees(g.maxEmiPaise)),
            Line(Kind.ROW, s(R.string.loan_principal, months, ratePct), rupees(g.principalPaise)),
            Line(Kind.ROW, s(R.string.loan_share), s(R.string.loan_share_value, g.sharePermille / 10, g.sharePermille % 10)),
            Line(Kind.NOTE, s(R.string.loan_basis, rupees(g.monthlyIncomePaise))),
            Line(Kind.NOTE, s(R.string.loan_policy)),
        )
        is Guide.None -> listOf(Line(Kind.NOTE, s(noGuideText(g.reason))))
    }
}

private fun noGuideText(reason: NoGuide) = when (reason) {
    NoGuide.NO_INCOME -> R.string.loan_none_income
    NoGuide.FEW_WEEKS -> R.string.loan_none_weeks
    NoGuide.ALL_UNWITNESSED -> R.string.loan_none_unwitnessed
    NoGuide.TOO_LARGE -> R.string.loan_none_large
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoanCard(p: Payload, unverified: Boolean) {
    val res = LocalResources.current
    var months by rememberSaveable { mutableIntStateOf(DEFAULT_TENURE) }
    var rateText by rememberSaveable { mutableStateOf(DEFAULT_RATE_PCT.toString()) }
    val rate = rateText.trim().toIntOrNull()?.takeIf { it in 0..100 }
    Frame(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.loan_title), fontWeight = FontWeight.Bold)
            if (unverified) Text(stringResource(R.string.loan_unverified), fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.loan_tenure), style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TENURES.forEach {
                    FilterChip(selected = it == months, onClick = { months = it }, label = { Text(stringResource(R.string.loan_months, it)) })
                }
            }
            OutlinedTextField(
                rateText,
                { rateText = it.filter(Char::isDigit).take(3) },
                label = { Text(stringResource(R.string.loan_rate)) },
                singleLine = true,
                isError = rate == null,
                supportingText = { if (rate == null) Text(stringResource(R.string.loan_rate_invalid)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            if (rate != null) loanLines(p, months, rate) { id, args -> res.getString(id, *args) }.forEach { line ->
                if (line.kind == Kind.ROW) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(line.text, Modifier.weight(1f).padding(end = 12.dp))
                        Text(line.value, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(line.text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
