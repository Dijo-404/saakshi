package saakshi.rider.lender

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.rider.R
import saakshi.shared.passport.AppInfo
import saakshi.shared.passport.Payload
import saakshi.shared.passport.Period
import saakshi.shared.passport.Reason
import saakshi.shared.passport.Status
import saakshi.shared.passport.Verdict
import saakshi.shared.scoring.Band
import saakshi.shared.scoring.IntegrityCounts
import saakshi.shared.scoring.Summary

class HistoryTest {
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

    private fun row(verdict: Verdict) = historyRow(Outcome(verdict, 12, at))

    @Test
    fun validKeepsIdIncomeAndDemo() {
        val r = row(Verdict(Status.VALID, payload = payload, subject = "abc", demo = true))
        assertEquals(at, r.time)
        assertEquals("VALID", r.status)
        assertNull(r.reason)
        assertEquals("PSP-7Q2K9M", r.passportId)
        assertEquals(540000L, r.weeklyPaise)
        assertTrue(r.demo)
    }

    @Test
    fun unverifiedKeepsReasonAndIncome() {
        val r = row(Verdict(Status.UNVERIFIED, Reason.NOT_ATTESTED, payload = payload))
        assertEquals("UNVERIFIED", r.status)
        assertEquals("NOT_ATTESTED", r.reason)
        assertEquals(540000L, r.weeklyPaise)
    }

    @Test
    fun tamperedKeepsIdButNotForgedIncome() {
        val r = row(Verdict(Status.INVALID, Reason.TAMPERED, payload = payload, demo = true))
        assertEquals("INVALID", r.status)
        assertEquals("TAMPERED", r.reason)
        assertEquals("PSP-7Q2K9M", r.passportId)
        assertNull(r.weeklyPaise)
        assertTrue(r.demo)
    }

    @Test
    fun unreadableHasNoPassportFields() {
        val r = row(Verdict(Status.INVALID, Reason.UNREADABLE))
        assertNull(r.passportId)
        assertNull(r.weeklyPaise)
    }

    @Test
    fun longIdIsCapped() {
        val r = row(Verdict(Status.VALID, payload = payload.copy(id = "x".repeat(500))))
        assertEquals(MAX_ID, r.passportId!!.length)
    }

    @Test
    fun fullFileWithoutProofIsToldApartFromQr() {
        val v = Verdict(Status.UNVERIFIED, Reason.NOT_ATTESTED, payload = payload)
        assertEquals("NOT_ATTESTED", historyRow(Outcome(v, 1, at, file = false)).reason)
        assertEquals("NOT_ATTESTED_FILE", historyRow(Outcome(v, 1, at, file = true)).reason)
        assertEquals(R.string.lender_reason_no_proof, detail(Status.UNVERIFIED, Reason.NOT_ATTESTED, file = true))
        assertEquals(R.string.lender_reason_not_attested, detail(Status.UNVERIFIED, Reason.NOT_ATTESTED, file = false))
    }

    @Test
    fun unreadableInputIsNotAPassport() {
        assertTrue(Outcome(Verdict(Status.INVALID, Reason.UNREADABLE), 1, at).notPassport)
        assertFalse(Outcome(Verdict(Status.INVALID, Reason.TAMPERED), 1, at).notPassport)
    }

    @Test
    fun periodDatesReadLikeTheRestOfTheApp() {
        assertEquals("16 Nov 2026", day("2026-11-16"))
        assertEquals("not-a-date", day("not-a-date"))
    }
}
