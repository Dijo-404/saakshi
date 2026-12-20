package saakshi.rider.passport

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import saakshi.rider.Prefs
import saakshi.rider.lender.ownCerts
import saakshi.shared.passport.AppInfo
import saakshi.shared.passport.B64
import saakshi.shared.passport.Codec
import saakshi.shared.passport.Crypto
import saakshi.shared.passport.Envelope
import saakshi.shared.passport.Passport
import saakshi.shared.passport.Reason
import saakshi.shared.passport.Status
import saakshi.shared.passport.Verifier
import saakshi.shared.scoring.Band
import saakshi.shared.scoring.IntegrityCounts
import saakshi.shared.scoring.Score
import saakshi.shared.scoring.Summary
import java.security.KeyPairGenerator
import java.time.LocalDate

/** The real Keystore key signs; the shared Verifier checks, as the Lender role does. Uses the app's own key, never resets it. */
@RunWith(AndroidJUnit4::class)
class SignerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val signer = KeySigner(context, Prefs(context))
    private val now = System.currentTimeMillis()

    private fun verifier(known: Boolean = false) = Verifier(Verifier.googleRoots(), context.packageName, ownCerts(context)) { known }

    // Demo-labelled, so nothing here could pass for a real rider's passport.
    private fun payload() = Passport.payload(
        Score(
            from = LocalDate.of(2026, 9, 21),
            to = LocalDate.of(2026, 12, 17),
            weeks = emptyList(),
            summary = Summary(12, 540000, 3120, 74, 10384, 312, Band.B, 0),
            integrity = IntegrityCounts(0, 0, 0),
            demo = true,
            integrityIds = emptyList(),
        ),
        Crypto.subject(signer.publicKey),
        "PSP-TEST01",
        now,
        AppInfo(context.packageName, "test"),
    )

    @Test
    fun signedPassportVerifies() {
        val verdict = verifier(known = true).verify(Codec.qr(Passport.seal(payload(), signer, withChain = false)), now)
        assertEquals(Status.VALID, verdict.status)
        assertTrue(verdict.demo)
        assertEquals(540000L, verdict.payload!!.summary.weeklyIncomeMedianPaise)
    }

    @Test
    fun attestedFileIsValidOnThisPhone() {
        val envelope = Passport.seal(payload(), signer, withChain = true)
        assertTrue("Keystore gave no attestation chain", envelope.chain.isNotEmpty())
        val verdict = verifier().verify(Codec.file(envelope), now)
        assertEquals("reason ${verdict.reason}", Status.VALID, verdict.status)
        assertTrue(verdict.attestedNow)
    }

    @Test
    fun tamperedAmountIsInvalid() {
        val envelope = Passport.seal(payload(), signer, withChain = false)
        val summary = envelope.p.getValue("summary").jsonObject
        val bumped = JsonObject(envelope.p + ("summary" to JsonObject(summary + ("weeklyIncomeMedianPaise" to JsonPrimitive(990000)))))
        val verdict = verifier(known = true).verify(Codec.qr(envelope.copy(p = bumped)), now)
        assertEquals(Status.INVALID, verdict.status)
        assertEquals(Reason.TAMPERED, verdict.reason)
    }

    @Test
    fun wrongKeyIsInvalid() {
        val other = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        val envelope = Passport.seal(payload(), signer, withChain = false).copy(k = B64.enc(other.public.encoded))
        assertEquals(Status.INVALID, verifier(known = true).verify(Codec.qr(envelope), now).status)
    }

    @Test
    fun qrRoundTrip() {
        val envelope = Passport.seal(payload(), signer, withChain = false)
        val text = Codec.qr(envelope)
        assertEquals(envelope, Codec.read(text))
        assertNotNull("QR did not encode", qr(text))
    }

    @Test
    fun fileRoundTripKeepsChain() {
        val envelope: Envelope = Passport.seal(payload(), signer, withChain = true)
        assertEquals(envelope, Codec.read(Codec.file(envelope)))
    }
}
