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
import saakshi.rider.earnings.rupees
import saakshi.rider.ui.Frame
import saakshi.shared.loan.Afford
import saakshi.shared.loan.Guide
import saakshi.shared.loan.NoGuide
import saakshi.shared.passport.Payload
import saakshi.shared.passport.Status
import saakshi.shared.passport.band

val TENURES = listOf(6, 12, 18, 24)
const val DEFAULT_TENURE = 12
const val DEFAULT_RATE_PCT = 24

enum class Basis { MEDIAN, NET, RANGE, NET_RANGE }

/** A weekly income for the guide and where it came from; [paise] null: the lowest band, which has no lower end. */
data class Income(val paise: Long?, val basis: Basis)

/**
 * The one place that picks which verified income the guide relies on: net income after fuel when the passport
 * has it, else income; a BAND passport (D48) gives the lower end of its range, the net range first.
 */
fun loanIncome(p: Payload): Income {
    val e = p.expenses
    if (p.band) {
        e?.weeklyNetBandPaise?.let { return Income(it.min, Basis.NET_RANGE) }
        return Income(p.summary.weeklyIncomeBandPaise?.min, Basis.RANGE)
    }
    return e?.weeklyNetMedianPaise?.let { Income(it, Basis.NET) } ?: Income(p.summary.weeklyIncomeMedianPaise ?: 0, Basis.MEDIAN)
}

/** The guide is for passports a lender may rely on now: never INVALID or EXPIRED. */
fun showsLoan(status: Status) = status == Status.VALID || status == Status.UNVERIFIED

/** Guide figures as report lines, shared by the result card and the PDF. */
fun loanLines(p: Payload, months: Int, ratePct: Int, str: (Int, Array<out Any>) -> String): List<Line> {
    fun s(id: Int, vararg args: Any) = str(id, args)
    val income = loanIncome(p)
    val weekly = income.paise
        ?: return listOf(Line(Kind.NOTE, s(if (income.basis == Basis.NET_RANGE) R.string.loan_none_low_net else R.string.loan_none_low_band)))
    val sum = p.summary
    return when (val g = Afford.guide(weekly, sum.stabilityBand, sum.weeksCovered, sum.unwitnessedWeeks, months, ratePct * 100)) {
        is Guide.Ok -> listOf(
            Line(Kind.ROW, s(R.string.loan_max_emi), rupees(g.maxEmiPaise)),
            Line(Kind.ROW, s(R.string.loan_principal, months, ratePct), rupees(g.principalPaise)),
            Line(Kind.ROW, s(R.string.loan_share), s(R.string.loan_share_value, g.sharePermille / 10, g.sharePermille % 10)),
            Line(Kind.NOTE, s(basisText(income.basis), rupees(g.monthlyIncomePaise))),
            Line(Kind.NOTE, s(R.string.loan_policy)),
        )
        is Guide.None -> listOf(Line(Kind.NOTE, s(noGuideText(g.reason))))
    }
}

private fun basisText(basis: Basis) = when (basis) {
    Basis.MEDIAN -> R.string.loan_basis
    Basis.NET -> R.string.loan_basis_net
    Basis.RANGE -> R.string.loan_basis_range
    Basis.NET_RANGE -> R.string.loan_basis_net_range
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
