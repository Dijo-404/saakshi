package saakshi.rider.lender

import saakshi.rider.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.shared.passport.AppInfo
import saakshi.shared.passport.Payload
import saakshi.shared.passport.Period
import saakshi.shared.passport.Reason
import saakshi.shared.passport.Status
import saakshi.shared.passport.Verdict
import saakshi.shared.scoring.Band
import saakshi.shared.scoring.IntegrityCounts
import saakshi.shared.scoring.Summary

class ReportTest {
    private val at = 1797447000000L
    private val payload = Payload(
        id = "PSP-7Q2K9M",
        subject = "abc",
        issuedAt = at,
        period = Period("2026-11-16", "2026-12-13"),
        summary = Summary(4, 540000, 2430, 24, 13300, 120, Band.A, 1),
        integrity = IntegrityCounts(0, 2, 5),
        demo = true,
        app = AppInfo("in.saakshi.rider", "0.2.0"),
    )
    private val str: (Int, Array<out Any>) -> String = { id, args -> (listOf(id) + args).joinToString("|") }

    private fun build(verdict: Verdict) = report(Outcome(verdict, 12, at), "0.2.0", str)

    private fun Report.has(id: Int) = lines.any { it.text == "$id" || it.text.startsWith("$id|") }

    private fun Report.value(id: Int) = lines.first { it.kind == Kind.ROW && it.text == "$id" }.value

    @Test
    fun validShowsSummaryAndProvenance() {
        val r = build(Verdict(Status.VALID, payload = payload, demo = true))
        assertEquals(Kind.TITLE, r.lines.first().kind)
        assertEquals(Line(Kind.STATUS, "${R.string.lender_valid}"), r.lines[1])
        assertEquals(Line(Kind.NOTE, "${R.string.lender_valid_detail}"), r.lines[2])
        assertEquals("₹5,400", r.value(R.string.lender_weekly_income))
        assertEquals("${R.string.lender_hours_min}|40|30", r.value(R.string.lender_hours_week))
        assertEquals("24", r.value(R.string.lender_days_worked))
        assertEquals("A", r.value(R.string.lender_band))
        assertTrue(r.has(R.string.lender_band_a))
        assertEquals("2", r.value(R.string.lender_teleports))
        assertEquals("5", r.value(R.string.lender_motion_mismatch))
        assertEquals("1", r.value(R.string.lender_unwitnessed))
        assertEquals("16 Nov 2026 – 13 Dec 2026", r.value(R.string.lender_period))
        assertEquals("PSP-7Q2K9M", r.value(R.string.lender_passport_id))
        assertFalse(r.has(R.string.lender_unverified_key))
        assertFalse(r.has(R.string.lender_stale))
        assertEquals(Line(Kind.NOTE, "${R.string.lender_pdf_verified_on}|${istTime(at)}|0.2.0"), r.lines[r.lines.size - 2])
        assertEquals(Line(Kind.FOOTER, "${R.string.lender_pdf_footer}"), r.lines.last())
        assertTrue(r.demo)
        assertEquals("${R.string.lender_demo_data}", r.watermark)
    }

    @Test
    fun unverifiedWarnsAboutTheKey() {
        val r = build(Verdict(Status.UNVERIFIED, Reason.NOT_ATTESTED, payload = payload.copy(demo = false), stale = true))
        assertEquals(Line(Kind.STATUS, "${R.string.lender_unverified}"), r.lines[1])
        assertEquals(Line(Kind.NOTE, "${R.string.lender_reason_not_attested}"), r.lines[2])
        assertTrue(r.lines.contains(Line(Kind.WARN, "${R.string.lender_unverified_key}")))
        assertTrue(r.lines.contains(Line(Kind.WARN, "${R.string.lender_stale}")))
        assertTrue(r.has(R.string.lender_weekly_income))
        assertFalse(r.demo)
    }

    @Test
    fun invalidHidesSummaryButKeepsDemoAndReason() {
        val r = build(Verdict(Status.INVALID, Reason.TAMPERED, payload = payload, demo = true))
        assertEquals(Line(Kind.STATUS, "${R.string.lender_invalid}"), r.lines[1])
        assertEquals(Line(Kind.NOTE, "${R.string.lender_reason_tampered}"), r.lines[2])
        assertFalse(r.has(R.string.lender_weekly_income))
        assertFalse(r.has(R.string.lender_integrity))
        assertFalse(r.has(R.string.lender_passport_id))
        assertTrue(r.has(R.string.lender_pdf_verified_on))
        assertTrue(r.demo)
    }

    @Test
    fun loanGuideAtDefaultTenureAndRate() {
        val r = build(Verdict(Status.VALID, payload = payload, demo = true))
        assertTrue(r.lines.contains(Line(Kind.HEADING, "${R.string.loan_title}")))
        assertEquals("₹7,020", r.value(R.string.loan_max_emi))
        assertEquals("₹74,238", r.lines.first { it.text == "${R.string.loan_principal}|12|24" }.value)
        assertEquals("${R.string.loan_share_value}|30|0", r.value(R.string.loan_share))
        assertTrue(r.has(R.string.loan_policy))
        assertFalse(r.has(R.string.loan_unverified))
    }

    @Test
    fun loanGuideCaveatWhenUnverifiedAndAbsentWhenInvalid() {
        assertTrue(build(Verdict(Status.UNVERIFIED, Reason.NOT_ATTESTED, payload = payload)).lines.contains(Line(Kind.WARN, "${R.string.loan_unverified}")))
        val invalid = build(Verdict(Status.INVALID, Reason.TAMPERED, payload = payload))
        assertFalse(invalid.has(R.string.loan_title))
        assertFalse(invalid.has(R.string.loan_max_emi))
    }

    @Test
    fun loanGuideExplainsWhyNot() {
        val few = payload.copy(summary = payload.summary.copy(weeksCovered = 3, stabilityBand = Band.INSUFFICIENT))
        val r = build(Verdict(Status.VALID, payload = few))
        assertTrue(r.lines.contains(Line(Kind.NOTE, "${R.string.loan_none_weeks}")))
        assertFalse(r.has(R.string.loan_max_emi))
    }

    @Test
    fun unreadableNamesTheReason() {
        val r = build(Verdict(Status.INVALID, Reason.UNREADABLE))
        assertEquals(Line(Kind.NOTE, "${R.string.lender_reason_unreadable}"), r.lines[2])
        assertFalse(r.demo)
    }

    @Test
    fun fileNameUsesPassportIdAndIstDate() {
        assertEquals("saakshi-PSP-7Q2K9M-20261217.pdf", fileName(Verdict(Status.VALID, payload = payload), at))
        assertEquals("saakshi-PSP-7Q2K9M-20261217.pdf", fileName(Verdict(Status.UNVERIFIED, payload = payload), at))
        assertEquals("saakshi-invalid-20261217.pdf", fileName(Verdict(Status.INVALID, Reason.TAMPERED, payload = payload), at))
        assertEquals("saakshi-invalid-20261217.pdf", fileName(Verdict(Status.INVALID, Reason.UNREADABLE), at))
        val odd = Verdict(Status.VALID, payload = payload.copy(id = "../a b/c"))
        assertEquals("saakshi-abc-20261217.pdf", fileName(odd, at))
    }

    @Test
    fun fileNameDateRollsOverAtIstMidnight() {
        val beforeIstMidnight = 1797445740000L
        assertEquals("saakshi-invalid-20261216.pdf", fileName(Verdict(Status.INVALID), beforeIstMidnight))
        assertEquals("saakshi-invalid-20261217.pdf", fileName(Verdict(Status.INVALID), beforeIstMidnight + 120_000))
    }
}
