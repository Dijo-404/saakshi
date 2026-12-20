package saakshi.shared.passport

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.shared.scoring.Bounds
import saakshi.shared.scoring.Restored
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
    fun unsupportedVersionsAndShapes() {
        val v1 = Passport.json(Fixtures.payload())
        val full = Passport.json(Fixtures.payloadV2())
        val band = Passport.json(Fixtures.payloadV2(Disclosure.BAND))
        fun summary(p: JsonObject, edit: (JsonObject) -> JsonObject) = JsonObject(p + ("summary" to edit(p.getValue("summary").jsonObject)))
        fun expenses(p: JsonObject, edit: (JsonObject) -> JsonObject) = JsonObject(p + ("expenses" to edit(p.getValue("expenses").jsonObject)))
        val median = "weeklyIncomeMedianPaise" to JsonPrimitive(540000)
        listOf(
            JsonObject(v1 + ("v" to JsonPrimitive(3))),
            JsonObject(full + ("v" to JsonPrimitive(3))),
            JsonObject(full + ("v" to JsonPrimitive(1))),
            JsonObject(v1 + ("expiresAt" to JsonPrimitive(Fixtures.ISSUED_AT + DAY))),
            JsonObject(full - "expiresAt"),
            JsonObject(full - "disclosure"),
            JsonObject(full + ("disclosure" to JsonPrimitive("SOME"))),
            JsonObject(full + ("expiresAt" to JsonPrimitive(Fixtures.ISSUED_AT))),
            JsonObject(full + ("expiresAt" to JsonPrimitive(Fixtures.ISSUED_AT + 31 * DAY))),
            JsonObject(full + ("expiresAt" to JsonPrimitive(Fixtures.ISSUED_AT + 365 * DAY))),
            expenses(full) { JsonObject(it + ("fuelPaisePerKm" to JsonPrimitive(0))) },
            expenses(full) { JsonObject(it + ("fuelPaisePerKm" to JsonPrimitive(10_001))) },
            summary(full) { JsonObject(it - "weeklyIncomeMedianPaise") },
            summary(full) { JsonObject(it + ("weeklyIncomeBandPaise" to Passport.JSON.encodeToJsonElement(Bounds.serializer(), Bands.of(0)))) },
            JsonObject(band + ("disclosure" to JsonPrimitive("FULL"))),
            summary(band) { JsonObject(it + median) },
            summary(band) { JsonObject(it + ("weeklyIncomeBandPaise" to JsonObject(mapOf("min" to JsonPrimitive(539999), "max" to JsonPrimitive(540001))))) },
            summary(band) { JsonObject(it - "weeklyIncomeBandPaise") },
            expenses(band) { JsonObject(it + ("weeklyNetMedianPaise" to JsonPrimitive(521800))) },
            expenses(full) { JsonObject(it - "weeklyNetMedianPaise") },
            expenses(full) { JsonObject(it + ("extra" to JsonPrimitive(1))) },
        ).forEachIndexed { i, bad ->
            val text = Codec.qr(Envelope(bad, B64.enc(Fixtures.sign(a.private, Canonical.encode(bad).toByteArray())), B64.enc(a.public.encoded)))
            assertEquals("case $i", Reason.UNSUPPORTED, verifier().verify(text, now).reason)
        }
    }

    @Test
    fun validV2() {
        listOf("valid-v2.qr.txt", "valid-v2.saakshi").forEach { name ->
            val verdict = check(name, verifier(known = true))
            assertEquals(name, Status.VALID, verdict.status)
            val p = verdict.payload!!
            assertEquals(2, p.v)
            assertEquals(Fixtures.ISSUED_AT + 30 * DAY, p.expiresAt)
            assertEquals(Disclosure.FULL, p.disclosure)
            assertEquals(540000L, p.summary.weeklyIncomeMedianPaise)
            assertEquals(Fixtures.fuel, p.expenses)
        }
        assertEquals(Status.UNVERIFIED, check("valid-v2.qr.txt").status)
        val attested = check("attested-v2.saakshi")
        assertEquals(Status.VALID, attested.status)
        assertTrue(attested.attestedNow)
    }

    @Test
    fun v2IsNeverStaleOnlyExpired() {
        val last = Fixtures.ISSUED_AT + 30 * DAY
        val atEnd = check("valid-v2.qr.txt", verifier(known = true), at = last)
        assertEquals(Status.VALID, atEnd.status)
        assertFalse(atEnd.stale)
        val after = check("valid-v2.qr.txt", verifier(known = true), at = last + 1)
        assertEquals(Status.EXPIRED, after.status)
        assertFalse(after.stale)
        assertNotNull(after.payload)
    }

    @Test
    fun expiredV2() {
        val old = Fixtures.OLD_ISSUED_AT
        assertEquals(Status.VALID, check("expired-v2.qr.txt", verifier(known = true), at = old + 7 * DAY).status)
        val verdict = check("expired-v2.qr.txt", at = old + 8 * DAY)
        assertEquals(Status.EXPIRED, verdict.status)
        assertEquals(old + 7 * DAY, verdict.payload!!.expiresAt)
        // Judges and the film crew paste it from 20 Dec 2026, so it must already be EXPIRED then.
        assertEquals(Status.EXPIRED, check("expired-v2.qr.txt", at = Fixtures.ISSUED_AT).status)
        assertFalse(verdict.attestedNow)
        // The key state survives, so the lender still learns the figures come from an unproven key.
        assertEquals(Reason.NOT_ATTESTED, verdict.reason)
        assertEquals(null, check("expired-v2.qr.txt", verifier(known = true), at = old + 8 * DAY).reason)
    }

    @Test
    fun attestedButExpiredDoesNotProveTheKey() {
        assertTrue(check("attested-v2.saakshi").provesKey)
        val verdict = check("attested-v2.saakshi", at = Fixtures.ISSUED_AT + 31 * DAY)
        assertEquals(Status.EXPIRED, verdict.status)
        assertTrue(verdict.attestedNow)
        assertFalse(verdict.provesKey)
        val unpinned = check("attested-v2.saakshi", verifier(digests = emptyList()), at = Fixtures.ISSUED_AT + 31 * DAY)
        assertEquals(Status.EXPIRED, unpinned.status)
        assertFalse(unpinned.attestedNow)
        assertEquals(Reason.CERT_NOT_PINNED, unpinned.reason)
        assertEquals(null, verdict.reason)
    }

    @Test
    fun invalidBeatsExpired() {
        val late = Fixtures.ISSUED_AT + 100 * DAY
        assertEquals(Reason.TAMPERED, check("tampered-v2.qr.txt", at = late).reason)
        assertEquals(Status.INVALID, check("tampered-v2.qr.txt", at = late).status)
        assertEquals(Status.INVALID, check("tampered-v2.qr.txt").status)
        val badChain = Passport.seal(Fixtures.payloadV2(days = 7), SoftSigner(a, chain(Certs.keyDescription(pkg = "in.saakshi.fake"))), true)
        val verdict = verifier().verify(Codec.file(badChain), late)
        assertEquals(Status.INVALID, verdict.status)
        assertEquals(Reason.APP, verdict.reason)
    }

    @Test
    fun nullIsNeverAccepted() {
        val file = Fixtures.vector("valid-v2.saakshi")
        val nulled = file.replace(Regex("\"expiresAt\":[0-9]+"), "\"expiresAt\":null")
        assertTrue(nulled != file)
        assertEquals(Status.INVALID, verifier(known = true).verify(nulled, now).status)
    }

    @Test
    fun unknownFieldV2() {
        assertEquals(Reason.UNSUPPORTED, check("unknown-field-v2.qr.txt").reason)
    }

    @Test
    fun bandV2ShowsNoExactIncome() {
        val text = Fixtures.vector("band-v2.qr.txt")
        val verdict = check("band-v2.qr.txt", verifier(known = true))
        assertEquals(Status.VALID, verdict.status)
        assertTrue(verdict.demo)
        val p = verdict.payload!!
        assertEquals(Disclosure.BAND, p.disclosure)
        assertEquals(Bounds(500_000, 600_000), p.summary.weeklyIncomeBandPaise)
        assertEquals(null, p.summary.weeklyIncomeMedianPaise)
        assertEquals(null, p.summary.earningsPerActiveHourPaise)
        assertEquals(Bounds(500_000, 600_000), p.expenses!!.weeklyNetBandPaise)
        assertEquals(null, p.expenses.weeklyNetMedianPaise)
        val json = Canonical.encode(Codec.read(text).p)
        listOf("540000", "10384", "521800", "weeklyIncomeMedianPaise", "earningsPerActiveHourPaise", "weeklyNetMedianPaise", "null").forEach {
            assertFalse(it, it in json)
        }
    }

    @Test
    fun qrStaysShort() {
        val names = listOf("valid-v2.qr.txt", "expired-v2.qr.txt", "band-v2.qr.txt", "tampered-v2.qr.txt", "unknown-field-v2.qr.txt", "restored-v2.qr.txt", "valid.qr.txt")
        names.forEach { assertTrue(it, Fixtures.vector(it).trim().length < 1200) }
        // The largest payload: demo, full disclosure, fuel line, a long version name and extreme values.
        val big = Fixtures.payloadV2(demo = true, days = 90).let {
            it.copy(
                app = it.app.copy(ver = "10.20.30-release"),
                summary = it.summary.copy(weeklyIncomeMedianPaise = -99_999_999_999, earningsPerActiveHourPaise = 99_999_999_999),
                expenses = it.expenses!!.copy(weeklyDistanceMedianM = 99_999_999, weeklyNetMedianPaise = -99_999_999_999),
                restored = Restored(13, List(Restored.MAX_FROM) { i -> Crypto.subject(byteArrayOf(i.toByte())) }.sorted()),
            )
        }
        val qr = Codec.qr(Passport.seal(big, SoftSigner(a), withChain = false))
        assertTrue("${qr.length}", qr.length < 1200)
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
    fun issuedInTheFutureIsInvalid() {
        val early = Fixtures.ISSUED_AT - Verifier.SKEW_MS
        assertEquals(Status.VALID, check("valid-v2.qr.txt", verifier(known = true), at = early).status)
        val verdict = check("valid-v2.qr.txt", verifier(known = true), at = early - 1)
        assertEquals(Status.INVALID, verdict.status)
        assertEquals(Reason.FUTURE, verdict.reason)
        assertEquals(Reason.FUTURE, check("valid.qr.txt", verifier(known = true), at = early - 1).reason)
        assertEquals(Reason.TAMPERED, check("tampered-v2.qr.txt", at = early - 1).reason)
    }

    private fun sealed(p: Payload, intermediateNotAfter: String) =
        Codec.file(Passport.seal(p, SoftSigner(a, viaIntermediate(Certs.ca(), intermediateNotAfter = intermediateNotAfter)), withChain = true))

    @Test
    fun v1ChainJudgedAtTheScan() {
        // issuedAt is the signer's word, so a v1 passport (no expiry) can't use it to dodge an expired intermediate.
        val file = sealed(Fixtures.payload(), "270301000000Z")
        assertEquals(Status.VALID, verifier().verify(file, now).status)
        val later = verifier().verify(file, Fixtures.ISSUED_AT + 365 * DAY)
        assertEquals(Status.INVALID, later.status)
        assertEquals(Reason.CHAIN, later.reason)
    }

    @Test
    fun v2ChainJudgedAtIssueWhileUnexpired() {
        // The intermediate expires three days after issue; the 30-day passport stays green, but proves no key.
        val file = sealed(Fixtures.payloadV2(), "261220000000Z")
        val verdict = verifier().verify(file, Fixtures.ISSUED_AT + 10 * DAY)
        assertEquals(Status.VALID, verdict.status)
        assertFalse(verdict.attestedNow)
        assertFalse(verdict.provesKey)
        val expired = verifier().verify(file, Fixtures.ISSUED_AT + 31 * DAY)
        assertEquals(Status.INVALID, expired.status)
        assertEquals(Reason.CHAIN, expired.reason)
    }

    @Test
    fun v2BackdatedPastItsValidityIsNeverValid() {
        // An issuedAt backdated more than 90 days leaves the passport expired, so the chain is judged at the scan.
        val at = Fixtures.ISSUED_AT + 100 * DAY
        val broken = verifier().verify(sealed(Fixtures.payloadV2(days = 90), "270101000000Z"), at)
        assertEquals(Status.INVALID, broken.status)
        assertEquals(Reason.CHAIN, broken.reason)
        val sound = verifier().verify(sealed(Fixtures.payloadV2(days = 90), "491231235959Z"), at)
        assertEquals(Status.EXPIRED, sound.status)
        assertFalse(sound.provesKey)
    }

    @Test
    fun otherChainFailuresAreNotRetried() {
        val certs = viaIntermediate(emptyList(), intermediateNotAfter = "261220000000Z")
        val file = Codec.file(Passport.seal(Fixtures.payloadV2(), SoftSigner(a, certs), withChain = true))
        assertEquals(Reason.CHAIN, verifier().verify(file, Fixtures.ISSUED_AT + 10 * DAY).reason)
    }

    @Test
    fun pinnedRootMustBeCa() {
        val bare = Certs.cert(b.public, b.private, "Saakshi Test Root")
        val certs = listOf(chain(Certs.keyDescription()).first(), bare)
        assertEquals(Reason.CHAIN, attested(certs, verifier(roots = listOf(x509(bare)))).reason)
    }

    @Test
    fun restoredV2() {
        val verdict = check("restored-v2.qr.txt", verifier(known = true))
        assertEquals(Status.VALID, verdict.status)
        assertEquals(Fixtures.restored, verdict.payload!!.restored)
        assertEquals(null, check("valid-v2.qr.txt", verifier(known = true)).payload!!.restored)
    }

    @Test
    fun restoredFieldIsStrict() {
        val good = Passport.json(Fixtures.payloadV2(restored = Fixtures.restored))
        val other = Crypto.subject(b.public.encoded)
        val own = Crypto.subject(a.public.encoded)
        fun restored(weeks: Int, from: List<String>) = JsonObject(
            good + ("restored" to Passport.JSON.encodeToJsonElement(Restored.serializer(), Restored(weeks, from))),
        )
        fun sealed(p: JsonObject) = Codec.qr(Envelope(p, B64.enc(Fixtures.sign(a.private, Canonical.encode(p).toByteArray())), B64.enc(a.public.encoded)))
        assertEquals(Status.VALID, verifier(known = true).verify(sealed(good), now).status)
        val five = List(5) { Crypto.subject(byteArrayOf(it.toByte())) }.sorted()
        listOf(
            restored(0, listOf(other)),
            restored(14, listOf(other)),
            restored(1, emptyList()),
            restored(1, five),
            restored(1, five.take(2).reversed()),
            restored(1, listOf(other, other)),
            restored(1, listOf(own)),
            restored(1, listOf("short")),
            JsonObject(Passport.json(Fixtures.payload()) + ("restored" to good.getValue("restored"))),
            JsonObject(good + ("restored" to JsonObject(good.getValue("restored").jsonObject + ("extra" to JsonPrimitive(1))))),
        ).forEachIndexed { i, bad -> assertEquals("case $i", Reason.UNSUPPORTED, verifier().verify(sealed(bad), now).reason) }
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
