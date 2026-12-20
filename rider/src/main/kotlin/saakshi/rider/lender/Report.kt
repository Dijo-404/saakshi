package saakshi.rider.lender

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import saakshi.rider.R
import saakshi.shared.passport.Payload
import saakshi.shared.passport.Reason
import saakshi.shared.passport.Status
import saakshi.shared.passport.Verdict
import saakshi.shared.passport.band
import saakshi.shared.scoring.Band
import saakshi.shared.scoring.Bounds

enum class Kind { TITLE, STATUS, NOTE, WARN, HEADING, ROW, RULE, FOOTER }

data class Line(val kind: Kind, val text: String = "", val value: String = "")

data class Report(val status: Status, val demo: Boolean, val watermark: String, val lines: List<Line>)

fun report(outcome: Outcome, version: String, str: (Int, Array<out Any>) -> String): Report {
    val v = outcome.verdict
    fun s(id: Int, vararg args: Any) = str(id, args)
    val lines = buildList {
        add(Line(Kind.TITLE, s(R.string.lender_pdf_title)))
        add(Line(Kind.STATUS, s(headline(v.status))))
        add(Line(Kind.NOTE, verdictText(v, outcome.file, str)))
        if (v.status == Status.INVALID) add(Line(Kind.WARN, s(R.string.lender_invalid_action)))
        if (v.stale) add(Line(Kind.WARN, s(R.string.lender_stale)))
        if (v.status == Status.UNVERIFIED && !outcome.file) add(Line(Kind.WARN, s(R.string.lender_unverified_key)))
        expiredKey(v, outcome.file)?.let { add(Line(Kind.WARN, s(it))) }
        if (v.status != Status.INVALID) v.payload?.let {
            addAll(summary(it, str))
            if (showsLoan(v.status)) {
                add(Line(Kind.RULE))
                add(Line(Kind.HEADING, s(R.string.loan_title)))
                if (v.status == Status.UNVERIFIED) add(Line(Kind.WARN, s(R.string.loan_unverified)))
                addAll(loanLines(it, DEFAULT_TENURE, DEFAULT_RATE_PCT, str))
            }
        }
        add(Line(Kind.RULE))
        add(Line(Kind.NOTE, s(R.string.lender_pdf_verified_on, istTime(outcome.at), version)))
        add(Line(Kind.FOOTER, s(R.string.lender_pdf_footer)))
    }
    return Report(v.status, v.demo, s(R.string.lender_demo_data), lines)
}

fun summary(p: Payload, str: (Int, Array<out Any>) -> String): List<Line> {
    fun s(id: Int, vararg args: Any) = str(id, args)
    fun row(label: Int, value: String) = Line(Kind.ROW, s(label), value)
    val sum = p.summary
    val i = p.integrity
    val e = p.expenses
    fun money(exact: Long?, band: Bounds?) = band?.let { range(it, str) } ?: rupees(exact ?: 0)
    return listOfNotNull(
        row(R.string.lender_weekly_income, money(sum.weeklyIncomeMedianPaise, sum.weeklyIncomeBandPaise)),
        if (p.band) Line(Kind.NOTE, s(R.string.payload_band_note)) else null,
        restoredText(p.restored?.weeks ?: 0, str)?.let { Line(Kind.WARN, it) },
        row(R.string.lender_hours_week, s(R.string.lender_hours_min, sum.weeklyActiveMinMedian / 60, sum.weeklyActiveMinMedian % 60)),
        row(R.string.lender_days_worked, sum.daysWorkedTotal.toString()),
        row(R.string.lender_band, sum.stabilityBand.name),
        Line(Kind.NOTE, s(bandText(sum.stabilityBand))),
        e?.let { Line(Kind.ROW, s(R.string.payload_fuel, rupees(it.fuelPaisePerKm)), rupees(it.weeklyFuelMedianPaise)) },
        e?.let { row(R.string.payload_distance, s(R.string.payload_km, km(it.weeklyDistanceMedianM))) },
        e?.let { row(R.string.payload_net, money(it.weeklyNetMedianPaise, it.weeklyNetBandPaise)) },
        Line(Kind.RULE),
        Line(Kind.HEADING, s(R.string.lender_integrity)),
        Line(Kind.NOTE, s(if (i.mockFixes + i.teleports + i.motionMismatchMin + sum.unwitnessedWeeks == 0) R.string.lender_integrity_clean else R.string.lender_integrity_some)),
        row(R.string.lender_mock_fixes, i.mockFixes.toString()),
        row(R.string.lender_teleports, i.teleports.toString()),
        row(R.string.lender_motion_mismatch, i.motionMismatchMin.toString()),
        row(R.string.lender_unwitnessed, sum.unwitnessedWeeks.toString()),
        Line(Kind.NOTE, s(R.string.lender_integrity_help)),
        Line(Kind.RULE),
        row(R.string.lender_period, "${day(p.period.from)} – ${day(p.period.to)}"),
        row(R.string.lender_weeks, sum.weeksCovered.toString()),
        row(R.string.lender_issued, istDate(p.issuedAt)),
        p.expiresAt?.let { row(R.string.payload_valid_until, istDate(it)) },
        row(R.string.lender_passport_id, p.id.take(64)),
    )
}

/** "Includes N weeks restored from a backup made with another key" (D53), or null when there are none. */
fun restoredText(weeks: Int, str: (Int, Array<out Any>) -> String): String? = when {
    weeks <= 0 -> null
    weeks == 1 -> str(R.string.payload_restored_one, emptyArray())
    else -> str(R.string.payload_restored_many, arrayOf(weeks))
}

fun fileName(verdict: Verdict, at: Long): String {
    val id = verdict.payload?.id?.takeIf { verdict.status != Status.INVALID }
        ?.filter { it.isLetterOrDigit() || it == '-' || it == '_' }?.take(64)?.ifEmpty { null }
    return "saakshi-${id ?: "invalid"}-${ist("yyyyMMdd", at)}.pdf"
}

fun headline(status: Status) = when (status) {
    Status.VALID -> R.string.lender_valid
    Status.UNVERIFIED -> R.string.lender_unverified
    Status.EXPIRED -> R.string.payload_expired
    Status.INVALID -> R.string.lender_invalid
}

/** The line under the verdict; an expired passport names its date, which [detail] cannot. */
fun verdictText(v: Verdict, file: Boolean, str: (Int, Array<out Any>) -> String): String {
    val until = v.payload?.expiresAt
    return if (v.status == Status.EXPIRED && until != null) {
        str(R.string.payload_expired_detail, arrayOf(istDate(until)))
    } else {
        str(detail(v.status, v.reason, file), emptyArray())
    }
}

/** An expired passport whose key was not proven says so too: the banner only names the date. */
fun expiredKey(v: Verdict, file: Boolean): Int? = v.reason?.takeIf { v.status == Status.EXPIRED }?.let { detail(Status.UNVERIFIED, it, file) }

// ISO dates from the payload, shown like every other date in the app; anything odd is shown as given.
fun day(iso: String): String = runCatching { DAY.format(LocalDate.parse(iso)) }.getOrDefault(iso.take(32))

// Built per use, so month names follow the app language after a switch.
private val DAY get() = DateTimeFormatter.ofPattern("d MMM yyyy")

fun detail(status: Status, reason: Reason?, file: Boolean = false) = when {
    status == Status.VALID -> R.string.lender_valid_detail
    status == Status.EXPIRED -> R.string.payload_expired_short
    status == Status.UNVERIFIED && reason == Reason.CERT_NOT_PINNED -> R.string.lender_reason_cert_not_pinned
    status == Status.UNVERIFIED && file -> R.string.lender_reason_no_proof
    status == Status.UNVERIFIED -> R.string.lender_reason_not_attested
    else -> reasonText(reason ?: Reason.UNREADABLE)
}

private fun bandText(band: Band) = when (band) {
    Band.A -> R.string.lender_band_a
    Band.B -> R.string.lender_band_b
    Band.C -> R.string.lender_band_c
    Band.INSUFFICIENT -> R.string.lender_band_insufficient
}

private fun reasonText(reason: Reason) = when (reason) {
    Reason.UNREADABLE -> R.string.lender_reason_unreadable
    Reason.UNSUPPORTED -> R.string.lender_reason_unsupported
    Reason.TAMPERED -> R.string.lender_reason_tampered
    Reason.SUBJECT -> R.string.lender_reason_subject
    Reason.CHAIN -> R.string.lender_reason_chain
    Reason.KEY_MISMATCH -> R.string.lender_reason_key_mismatch
    Reason.APP -> R.string.lender_reason_app
    Reason.SECURITY_LEVEL -> R.string.lender_reason_security_level
    Reason.BOOT_STATE -> R.string.lender_reason_boot_state
    Reason.CHALLENGE -> R.string.lender_reason_challenge
    Reason.NOT_ATTESTED -> R.string.lender_reason_not_attested
    Reason.CERT_NOT_PINNED -> R.string.lender_reason_cert_not_pinned
    Reason.FUTURE -> R.string.lender_reason_future
}
