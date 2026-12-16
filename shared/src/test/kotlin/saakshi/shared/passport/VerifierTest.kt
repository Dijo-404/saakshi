package saakshi.shared.passport

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

class VerifierTest {
    private val now = Fixtures.ISSUED_AT + DAY
    private val a = Fixtures.keyA
    private val b = Fixtures.keyB
    private val c = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    private val rootDer = Certs.cert(b.public, b.private, "Saakshi Test Root", Certs.ca())
    private val testRoots = listOf(x509(rootDer))

    private fun verifier(
        roots: List<X509Certificate> = testRoots,
        digests: List<ByteArray> = listOf(Fixtures.certDigest),
        known: Boolean = false,
    ) = Verifier(roots, Fixtures.PKG, digests, { known })

    private fun check(name: String, v: Verifier = verifier(), at: Long = now) = v.verify(Fixtures.vector(name), at)

    @Test
    fun validQrIsUnverifiedUntilAttested() {
        val verdict = check("valid.qr.txt")
        assertEquals(Status.UNVERIFIED, verdict.status)
        assertEquals(Reason.NOT_ATTESTED, verdict.reason)
        assertEquals(540000L, verdict.payload!!.summary.weeklyIncomeMedianPaise)
        assertEquals(Fixtures.payload().subject, verdict.subject)
        assertFalse(verdict.demo)
        assertFalse(verdict.stale)
    }

    @Test
    fun knownSubjectIsValid() {
        val verdict = check("valid.qr.txt", verifier(known = true))
        assertEquals(Status.VALID, verdict.status)
        assertFalse(verdict.attestedNow)
    }

    @Test
    fun validFileWithoutChain() {
        assertEquals(Status.UNVERIFIED, check("valid.saakshi").status)
    }

    @Test
    fun attestedFileIsValidNow() {
        val verdict = check("attested.saakshi")
        assertEquals(Status.VALID, verdict.status)
        assertTrue(verdict.attestedNow)
    }

    @Test
    fun unpinnedCertIsYellow() {
        val verdict = check("attested.saakshi", verifier(digests = emptyList()))
        assertEquals(Status.UNVERIFIED, verdict.status)
        assertEquals(Reason.CERT_NOT_PINNED, verdict.reason)
        assertFalse(verdict.attestedNow)
    }

    @Test
    fun knownSubjectDoesNotUpgradeUnpinnedChain() {
        val verdict = check("attested.saakshi", verifier(digests = emptyList(), known = true))
        assertEquals(Status.UNVERIFIED, verdict.status)
        assertEquals(Reason.CERT_NOT_PINNED, verdict.reason)
        assertFalse(verdict.attestedNow)
    }

    @Test
    fun testRootIsNotGoogle() {
        val verdict = check("attested.saakshi", verifier(roots = Verifier.googleRoots()))
        assertEquals(Status.INVALID, verdict.status)
        assertEquals(Reason.CHAIN, verdict.reason)
    }

    @Test
    fun tamperedAmountIsInvalid() {
        val verdict = check("tampered-amount.qr.txt")
        assertEquals(Status.INVALID, verdict.status)
        assertEquals(Reason.TAMPERED, verdict.reason)
        assertNotNull(verdict.payload)
    }

    @Test
    fun wrongKeyIsInvalid() {
        val verdict = check("wrong-key.qr.txt")
        assertEquals(Status.INVALID, verdict.status)
        assertEquals(Reason.TAMPERED, verdict.reason)
    }

    @Test
    fun demoIsFlagged() {
        val verdict = check("demo.qr.txt", verifier(known = true))
        assertEquals(Status.VALID, verdict.status)
        assertTrue(verdict.demo)
    }

    @Test
    fun staleAfterThirtyDays() {
        assertFalse(check("valid.qr.txt", at = Fixtures.ISSUED_AT + 30 * DAY).stale)
        assertTrue(check("valid.qr.txt", at = Fixtures.ISSUED_AT + 31 * DAY).stale)
    }

    @Test
    fun unreadable() {
        listOf("", "hello", "SAAKSHI1.!!!", "SAAKSHI1.AAAA", "{\"p\":{}}", "[1]").forEach {
            assertEquals(it, Verdict(Status.INVALID, Reason.UNREADABLE), verifier().verify(it, now))
        }
    }

    @Test
    fun unsupported() {
        val p = Passport.json(Fixtures.payload())
        listOf(
            JsonObject(p + ("v" to JsonPrimitive(2))),
            JsonObject(p + ("extra" to JsonPrimitive(1))),
            JsonObject(p - "demo"),
            JsonObject(p + ("demo" to JsonPrimitive("false"))),
        ).forEach { bad ->
            val text = Codec.qr(Envelope(bad, B64.enc(Fixtures.sign(a.private, Canonical.encode(bad).toByteArray())), B64.enc(a.public.encoded)))
            assertEquals(Reason.UNSUPPORTED, verifier().verify(text, now).reason)
        }
    }

    @Test
    fun subjectMustMatchKey() {
        val envelope = Passport.seal(Fixtures.payload(key = b), SoftSigner(a), withChain = false)
        assertEquals(Reason.SUBJECT, verifier().verify(Codec.qr(envelope), now).reason)
    }

    @Test
    fun attestationChecks() {
        val other = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        val cases = listOf(
            Reason.SECURITY_LEVEL to chain(Certs.keyDescription(level = 0)),
            Reason.SECURITY_LEVEL to chain(Certs.keyDescription(keyLevel = 0)),
            Reason.BOOT_STATE to chain(Certs.keyDescription(teeRoot = Certs.rootOfTrust(locked = false))),
            Reason.BOOT_STATE to chain(Certs.keyDescription(teeRoot = Certs.rootOfTrust(state = 2))),
            Reason.BOOT_STATE to chain(Certs.keyDescription(teeRoot = null)),
            Reason.BOOT_STATE to chain(Certs.keyDescription(teeRoot = Certs.rootOfTrust(locked = false), softwareRoot = Certs.rootOfTrust())),
            Reason.CHALLENGE to chain(Certs.keyDescription(challenge = ByteArray(16))),
            Reason.APP to chain(Certs.keyDescription(pkg = "in.saakshi.fake")),
            Reason.NOT_ATTESTED to chain(null),
            Reason.KEY_MISMATCH to chain(Certs.keyDescription(), leafKey = other),
            Reason.CHAIN to chain(Certs.keyDescription(), issuer = other),
            Reason.CHAIN to listOf(byteArrayOf(1, 2, 3)),
            Reason.CHAIN to chain(Certs.keyDescription()).take(1),
            Reason.CHAIN to viaIntermediate(listOf(Certs.keyUsage(Certs.KEY_CERT_SIGN))),
            Reason.CHAIN to viaIntermediate(Certs.ca(Certs.DIGITAL_SIGNATURE)),
            Reason.CHAIN to viaIntermediate(Certs.ca() + Certs.attestation(Certs.keyDescription())),
            Reason.CHAIN to viaIntermediate(Certs.ca(), intermediateNotAfter = "260101000000Z"),
        )
        cases.forEach { (reason, certs) ->
            val envelope = Passport.seal(Fixtures.payload(), SoftSigner(a, certs), withChain = true)
            val verdict = verifier().verify(Codec.file(envelope), now)
            assertEquals(reason.name, Status.INVALID, verdict.status)
            assertEquals(reason, verdict.reason)
        }
        val wrongDigest = Passport.seal(Fixtures.payload(), SoftSigner(a, chain(Certs.keyDescription(digest = ByteArray(32)))), true)
        assertEquals(Reason.APP, verifier().verify(Codec.file(wrongDigest), now).reason)
        assertEquals(Status.UNVERIFIED, verifier(digests = emptyList()).verify(Codec.file(wrongDigest), now).status)
    }

    @Test
    fun softwareRootOfTrustIsIgnored() {
        val verdict = attested(chain(Certs.keyDescription(teeRoot = null, softwareRoot = Certs.rootOfTrust())))
        assertEquals(Status.INVALID, verdict.status)
        assertEquals(Reason.BOOT_STATE, verdict.reason)
    }

    @Test
    fun intermediateWithExpiredLeafIsValid() {
        assertEquals(Status.VALID, attested(viaIntermediate(Certs.ca(), leafNotAfter = "260101000000Z")).status)
    }

    @Test
    fun pinnedRootMustBeCa() {
        val bare = Certs.cert(b.public, b.private, "Saakshi Test Root")
        val certs = listOf(chain(Certs.keyDescription()).first(), bare)
        assertEquals(Reason.CHAIN, attested(certs, verifier(roots = listOf(x509(bare)))).reason)
    }

    @Test
    fun googleRootsLoad() {
        val algorithms = Verifier.googleRoots().map { it.publicKey.algorithm }
        assertTrue(algorithms.toString(), "RSA" in algorithms && "EC" in algorithms)
    }

    private fun attested(certs: List<ByteArray>, v: Verifier = verifier()) =
        v.verify(Codec.file(Passport.seal(Fixtures.payload(), SoftSigner(a, certs), withChain = true)), now)

    private fun chain(description: ByteArray?, leafKey: KeyPair = a, issuer: KeyPair = b) =
        listOf(Certs.cert(leafKey.public, issuer.private, "Saakshi Test Leaf", listOfNotNull(description?.let(Certs::attestation))), rootDer)

    private fun viaIntermediate(
        extensions: List<ByteArray>,
        intermediateNotAfter: String = "491231235959Z",
        leafNotAfter: String = "491231235959Z",
    ) = listOf(
        Certs.cert(a.public, c.private, "Saakshi Test Leaf", listOf(Certs.attestation(Certs.keyDescription())), leafNotAfter),
        Certs.cert(c.public, b.private, "Saakshi Test Intermediate", extensions, intermediateNotAfter),
        rootDer,
    )

    private fun x509(der: ByteArray) =
        CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate

    private companion object {
        const val DAY = 24 * 60 * 60 * 1000L
    }
}
