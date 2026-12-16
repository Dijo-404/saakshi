package saakshi.check

import saakshi.shared.passport.Payload
import saakshi.shared.passport.Reason
import saakshi.shared.passport.Status
import saakshi.shared.passport.Verdict
import saakshi.shared.scoring.Band

enum class Kind { TITLE, STATUS, NOTE, WARN, HEADING, ROW, RULE, FOOTER }

data class Line(val kind: Kind, val text: String = "", val value: String = "")

data class Report(val status: Status, val demo: Boolean, val watermark: String, val lines: List<Line>)

fun report(outcome: Outcome, version: String, str: (Int, Array<out Any>) -> String): Report {
    val v = outcome.verdict
    fun s(id: Int, vararg args: Any) = str(id, args)
    val lines = buildList {
        add(Line(Kind.TITLE, s(R.string.pdf_title)))
        add(Line(Kind.STATUS, s(headline(v.status))))
        add(Line(Kind.NOTE, s(detail(v.status, v.reason))))
        if (v.stale) add(Line(Kind.WARN, s(R.string.stale)))
        if (v.status == Status.UNVERIFIED) add(Line(Kind.WARN, s(R.string.unverified_key)))
        if (v.status != Status.INVALID) v.payload?.let { addAll(summary(it, str)) }
        add(Line(Kind.RULE))
        add(Line(Kind.NOTE, s(R.string.pdf_verified_on, istTime(outcome.at), version)))
        add(Line(Kind.FOOTER, s(R.string.pdf_footer)))
    }
    return Report(v.status, v.demo, s(R.string.demo_data), lines)
}

fun summary(p: Payload, str: (Int, Array<out Any>) -> String): List<Line> {
    fun s(id: Int, vararg args: Any) = str(id, args)
    fun row(label: Int, value: String) = Line(Kind.ROW, s(label), value)
    val sum = p.summary
    val i = p.integrity
    return listOf(
        row(R.string.weekly_income, rupees(sum.weeklyIncomeMedianPaise)),
        row(R.string.hours_week, s(R.string.hours_min, sum.weeklyActiveMinMedian / 60, sum.weeklyActiveMinMedian % 60)),
        row(R.string.days_worked, sum.daysWorkedTotal.toString()),
        row(R.string.band, sum.stabilityBand.name),
        Line(Kind.NOTE, s(bandText(sum.stabilityBand))),
        Line(Kind.RULE),
        Line(Kind.HEADING, s(R.string.integrity)),
        row(R.string.mock_fixes, i.mockFixes.toString()),
        row(R.string.teleports, i.teleports.toString()),
        row(R.string.motion_mismatch, i.motionMismatchMin.toString()),
        row(R.string.unwitnessed, sum.unwitnessedWeeks.toString()),
        Line(Kind.RULE),
        row(R.string.period, "${p.period.from.take(32)} – ${p.period.to.take(32)}"),
        row(R.string.weeks, sum.weeksCovered.toString()),
        row(R.string.issued, istDate(p.issuedAt)),
        row(R.string.passport_id, p.id.take(64)),
    )
}

fun fileName(verdict: Verdict, at: Long): String {
    val id = verdict.payload?.id?.takeIf { verdict.status != Status.INVALID }
        ?.filter { it.isLetterOrDigit() || it == '-' || it == '_' }?.take(64)?.ifEmpty { null }
    return "saakshi-${id ?: "invalid"}-${ist("yyyyMMdd", at)}.pdf"
}

fun headline(status: Status) = when (status) {
    Status.VALID -> R.string.valid
    Status.UNVERIFIED -> R.string.unverified
    Status.INVALID -> R.string.invalid
}

fun detail(status: Status, reason: Reason?) = when {
    status == Status.VALID -> R.string.valid_detail
    status == Status.UNVERIFIED && reason == Reason.CERT_NOT_PINNED -> R.string.reason_cert_not_pinned
    status == Status.UNVERIFIED -> R.string.reason_not_attested
    else -> reasonText(reason ?: Reason.UNREADABLE)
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
