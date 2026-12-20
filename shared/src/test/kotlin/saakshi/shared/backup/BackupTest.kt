package saakshi.shared.backup

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import saakshi.shared.passport.Attestation
import saakshi.shared.passport.Certs
import saakshi.shared.passport.Crypto
import saakshi.shared.passport.Fixtures
import saakshi.shared.passport.Reason
import saakshi.shared.passport.SoftSigner
import saakshi.shared.passport.Verifier
import java.io.ByteArrayInputStream
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

class BackupTest {
    private val now = Fixtures.ISSUED_AT
    private val pass = "correct horse".toCharArray()
    private val rootDer = Certs.cert(Fixtures.keyB.public, Fixtures.keyB.private, "Saakshi Test Root", Certs.ca())
    private val verifier = Verifier(listOf(x509(rootDer)), Fixtures.PKG, listOf(Fixtures.certDigest)) { false }

    private fun leaf(level: Int = Attestation.TEE) = Certs.cert(
        Fixtures.keyA.public, Fixtures.keyB.private, "Saakshi Test Leaf",
        listOf(Certs.attestation(Certs.keyDescription(level = level))),
    )

    private val attested = SoftSigner(Fixtures.keyA, listOf(leaf(), rootDer))

    private fun row(vararg pairs: Pair<String, Any>) = JsonObject(
        pairs.associate { (k, v) ->
            k to when (v) {
                is Boolean -> JsonPrimitive(v)
                is Number -> JsonPrimitive(v)
                else -> JsonPrimitive(v.toString())
            }
        },
    )

    private val tables: Tables = mapOf(
        "segments" to listOf(
            row("id" to 7, "start" to 1000, "end" to 61000, "kind" to "RIDING", "provisional" to false, "speedKmh" to 22, "fixes" to 4, "demo" to false),
            row("id" to 8, "start" to 61000, "end" to 121000, "kind" to "WAITING", "provisional" to false, "fixes" to 0, "demo" to true),
        ),
        "payouts" to listOf(
            row("id" to 1, "time" to 5000, "amountPaise" to 124050, "kind" to "PAYOUT", "sourcePkg" to "in.zomato", "status" to "CONFIRMED", "manual" to false, "demo" to false, "dedupe" to "a1"),
            row("id" to 2, "time" to 6000, "amountPaise" to 9900, "kind" to "TIP", "sourcePkg" to "in.zomato", "status" to "PENDING", "manual" to false, "demo" to false, "dedupe" to "b2"),
        ),
        "integrity" to listOf(row("id" to 3, "time" to 7000, "type" to "MOCK_LOCATION", "minutes" to 0, "demo" to false)),
        "consents" to listOf(row("id" to 4, "passportId" to "PSP-7Q2K9M", "action" to "SHOWN_QR", "time" to 8000)),
    )

    private fun stripped(t: Tables) = t.mapValues { (_, rows) -> rows.map { JsonObject(it - "id") } }

    private fun refused(problem: Problem, block: () -> Unit): Refused {
        try {
            block()
        } catch (e: Refused) {
            assertEquals(problem, e.problem)
            return e
        }
        fail("expected $problem")
        throw AssertionError()
    }

    @Test
    fun roundtrip() {
        val file = Backup.seal(tables, now, attested, pass)
        val opened = Backup.open(file, pass, verifier, now, allowSoftware = false)
        assertFalse(opened.demo)
        assertEquals(now, opened.createdAt)
        assertEquals(stripped(tables), opened.tables)
        assertEquals(Crypto.subject(Fixtures.keyA.public.encoded), opened.subject)
        assertTrue(file.copyOf(10).decodeToString() == "SAAKSHIBAK")
    }

    @Test
    fun wrongPassphrase() {
        val file = Backup.seal(tables, now, attested, pass)
        refused(Problem.PASSPHRASE) { Backup.open(file, "wrong horse".toCharArray(), verifier, now, false) }
    }

    @Test
    fun tamperedCiphertext() {
        val file = Backup.seal(tables, now, attested, pass)
        file[file.size - 40] = (file[file.size - 40].toInt() xor 1).toByte()
        refused(Problem.PASSPHRASE) { Backup.open(file, pass, verifier, now, false) }
    }

    @Test
    fun tamperedHeader() {
        val file = Backup.seal(tables, now, attested, pass)
        file[20] = (file[20].toInt() xor 1).toByte()
        refused(Problem.PASSPHRASE) { Backup.open(file, pass, verifier, now, false) }
        refused(Problem.UNREADABLE) { Backup.open("not a backup at all, just text".toByteArray(), pass, verifier, now, false) }
        val newer = Backup.seal(tables, now, attested, pass).also { it[10] = 2 }
        refused(Problem.UNSUPPORTED) { Backup.open(newer, pass, verifier, now, false) }
    }

    @Test
    fun editedPlaintextFailsSignature() {
        val file = Backup.seal(tables, now, attested, pass)
        val plain = Backup.decrypt(file, pass).decodeToString()
        assertTrue("124050" in plain)
        val forged = Backup.encrypt(plain.replace("124050", "924050").toByteArray(), pass, SecureRandom())
        refused(Problem.TAMPERED) { Backup.open(forged, pass, verifier, now, false) }
    }

    @Test
    fun softwareKeyRefusedInProd() {
        val file = Backup.seal(tables, now, SoftSigner(Fixtures.keyA), pass)
        assertEquals(Reason.NOT_ATTESTED, refused(Problem.NOT_GENUINE) { Backup.open(file, pass, verifier, now, false) }.reason)
        val emulator = Backup.seal(tables, now, SoftSigner(Fixtures.keyA, listOf(leaf(level = 0), rootDer)), pass)
        assertEquals(Reason.SECURITY_LEVEL, refused(Problem.NOT_GENUINE) { Backup.open(emulator, pass, verifier, now, false) }.reason)
    }

    @Test
    fun softwareKeyFlaggedDemoInTools() {
        // The rows come back as signed; the app forces demo on each one after decoding (RowsTest).
        val file = Backup.seal(tables, now, SoftSigner(Fixtures.keyA), pass)
        val opened = Backup.open(file, pass, verifier, now, allowSoftware = true)
        assertTrue(opened.demo)
        assertEquals(stripped(tables), opened.tables)
        assertEquals(Crypto.subject(Fixtures.keyA.public.encoded), opened.subject)
    }

    @Test
    fun editedPlaintextRefusedEvenInTools() {
        val file = Backup.seal(tables, now, SoftSigner(Fixtures.keyA), pass)
        val plain = Backup.decrypt(file, pass).decodeToString().replace("124050", "924050")
        refused(Problem.TAMPERED) { Backup.open(Backup.encrypt(plain.toByteArray(), pass, SecureRandom()), pass, verifier, now, true) }
    }

    @Test
    fun missingColumnsAndTablesTolerated() {
        val old = mapOf("segments" to listOf(row("start" to 1, "end" to 2, "kind" to "RIDING", "demo" to false)))
        val opened = Backup.open(Backup.seal(old, now, attested, pass), pass, verifier, now, false)
        assertEquals(old["segments"], opened.tables["segments"])
        assertEquals(emptyList<JsonObject>(), opened.tables["payouts"])
    }

    private fun viaIntermediate(notAfter: String): SoftSigner {
        val c = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        return SoftSigner(
            Fixtures.keyA,
            listOf(
                Certs.cert(Fixtures.keyA.public, c.private, "Saakshi Test Leaf", listOf(Certs.attestation(Certs.keyDescription()))),
                Certs.cert(c.public, Fixtures.keyB.private, "Saakshi Test Intermediate", Certs.ca(), notAfter),
                rootDer,
            ),
        )
    }

    @Test
    fun intermediateExpiredSinceARecentBackupStillOpens() {
        // The intermediate expires on 1 Dec 2026, between the backup (30 days ago) and the restore.
        val file = Backup.seal(tables, now - 30 * DAY, viaIntermediate("261201000000Z"), pass)
        assertFalse(Backup.open(file, pass, verifier, now, allowSoftware = false).demo)
        val yearLater = Backup.seal(tables, now - 30 * DAY, viaIntermediate("270301000000Z"), pass)
        assertFalse(Backup.open(yearLater, pass, verifier, now - 30 * DAY + Backup.MAX_AGE_MS, false).demo)
    }

    @Test
    fun backdatedBackupJudgedNow() {
        val signer = viaIntermediate("261201000000Z")
        val old = Backup.seal(tables, now - 400 * DAY, signer, pass)
        assertEquals(Reason.CHAIN, refused(Problem.NOT_GENUINE) { Backup.open(old, pass, verifier, now, false) }.reason)
        val sound = Backup.seal(tables, now - 400 * DAY, viaIntermediate("491231235959Z"), pass)
        assertFalse(Backup.open(sound, pass, verifier, now, false).demo)
        val late = Backup.seal(tables, now, signer, pass)
        assertEquals(Reason.CHAIN, refused(Problem.NOT_GENUINE) { Backup.open(late, pass, verifier, now, false) }.reason)
    }

    @Test
    fun backupFromTheFutureRefused() {
        val signer = viaIntermediate("491231235959Z")
        assertFalse(Backup.open(Backup.seal(tables, now + Verifier.SKEW_MS, signer, pass), pass, verifier, now, false).demo)
        val ahead = Backup.seal(tables, now + Verifier.SKEW_MS + 1, signer, pass)
        assertEquals(Reason.CHAIN, refused(Problem.NOT_GENUINE) { Backup.open(ahead, pass, verifier, now, false) }.reason)
    }

    @Test
    fun olderIterationCountsStillOpen() {
        val plain = "x".toByteArray()
        val old = Backup.encrypt(plain, pass, SecureRandom(), Backup.MIN_ITERATIONS)
        assertTrue(plain.contentEquals(Backup.decrypt(old, pass)))
        val weak = Backup.encrypt(plain, pass, SecureRandom(), Backup.MIN_ITERATIONS - 1)
        refused(Problem.UNREADABLE) { Backup.decrypt(weak, pass) }
    }

    private companion object {
        const val DAY = 24 * 60 * 60 * 1000L
    }

    private fun x509(der: ByteArray) =
        CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(der)) as X509Certificate
}
