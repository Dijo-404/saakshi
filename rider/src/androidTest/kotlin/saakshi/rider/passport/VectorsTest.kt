package saakshi.rider.passport

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import saakshi.shared.passport.Crypto
import saakshi.shared.passport.Reason
import saakshi.shared.passport.Status
import saakshi.shared.passport.Verdict
import saakshi.shared.passport.Verifier

/** shared/test-vectors (bundled as test assets) give the same verdicts on the phone's runtime as in shared's JVM VerifierTest. */
@RunWith(AndroidJUnit4::class)
class VectorsTest {
    private val assets = InstrumentationRegistry.getInstrumentation().context.assets

    // As shared's Fixtures: the vectors' issue time, the test app's package and its pinned cert digest.
    private val issuedAt = 1797483600000L
    private val day = 86_400_000L
    private val now = issuedAt + day

    private fun check(name: String, known: Boolean = false): Verdict {
        val text = assets.open(name).use { it.readBytes().decodeToString() }
        val digest = Crypto.sha256("saakshi-test-release-cert".toByteArray())
        return Verifier(Verifier.googleRoots(), "in.saakshi.rider", listOf(digest)) { known }.verify(text, now)
    }

    private fun assertVerdict(name: String, status: Status, reason: Reason?, known: Boolean = false) {
        val verdict = check(name, known)
        assertEquals(name, status, verdict.status)
        assertEquals(name, reason, verdict.reason)
    }

    @Test
    fun v1Vectors() {
        assertVerdict("valid.qr.txt", Status.UNVERIFIED, Reason.NOT_ATTESTED)
        assertVerdict("valid.qr.txt", Status.VALID, null, known = true)
        assertEquals(Status.UNVERIFIED, check("valid.saakshi").status)
        assertVerdict("tampered-amount.qr.txt", Status.INVALID, Reason.TAMPERED)
        assertVerdict("wrong-key.qr.txt", Status.INVALID, Reason.TAMPERED)
    }

    @Test
    fun demoIsFlagged() {
        val verdict = check("demo.qr.txt", known = true)
        assertEquals(Status.VALID, verdict.status)
        assertTrue(verdict.demo)
    }

    // The test vectors chain to a test root, never to Google's.
    @Test
    fun testRootIsNotGoogle() {
        assertVerdict("attested.saakshi", Status.INVALID, Reason.CHAIN)
    }

    @Test
    fun v2Vectors() {
        assertEquals(Status.VALID, check("valid-v2.qr.txt", known = true).status)
        assertEquals(Status.VALID, check("valid-v2.saakshi", known = true).status)
        assertEquals(Status.UNVERIFIED, check("valid-v2.qr.txt").status)
        assertEquals(Status.VALID, check("band-v2.qr.txt", known = true).status)
        assertEquals(Status.VALID, check("restored-v2.qr.txt", known = true).status)
        assertVerdict("tampered-v2.qr.txt", Status.INVALID, Reason.TAMPERED)
        assertEquals(Reason.UNSUPPORTED, check("unknown-field-v2.qr.txt").reason)
    }
}
