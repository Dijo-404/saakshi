package saakshi.shared.backup

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import saakshi.shared.passport.Attestation
import saakshi.shared.passport.Certs
import saakshi.shared.passport.Fixtures
import saakshi.shared.passport.Reason
import saakshi.shared.passport.SoftSigner
import saakshi.shared.passport.Verifier
import java.io.ByteArrayInputStream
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
    fun softwareKeyMarkedDemoInTools() {
        val file = Backup.seal(tables, now, SoftSigner(Fixtures.keyA), pass)
        val opened = Backup.open(file, pass, verifier, now, allowSoftware = true)
        assertTrue(opened.demo)
        listOf("segments", "payouts", "integrity").forEach { t ->
            assertTrue(opened.tables.getValue(t).all { it.getValue("demo").jsonPrimitive.boolean })
        }
        assertFalse("demo" in opened.tables.getValue("consents").single())
        assertEquals("PENDING", opened.tables.getValue("payouts")[1].getValue("status").jsonPrimitive.content)
    }

    @Test
    fun demoMarkedEvenWithoutDemoColumn() {
        val bare = mapOf(
            "segments" to listOf(row("start" to 1, "end" to 2, "kind" to "RIDING")),
            "payouts" to listOf(row("time" to 5, "amountPaise" to 100, "kind" to "PAYOUT", "sourcePkg" to "x", "dedupe" to "d")),
            "integrity" to listOf(row("time" to 7, "type" to "MOCK_FIX")),
        )
        val opened = Backup.open(Backup.seal(bare, now, SoftSigner(Fixtures.keyA), pass), pass, verifier, now, allowSoftware = true)
        listOf("segments", "payouts", "integrity").forEach { t ->
            assertTrue(opened.tables.getValue(t).single().getValue("demo").jsonPrimitive.boolean)
        }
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

    @Test
    fun doubleImportAddsNothing() {
        val opened = Backup.open(Backup.seal(tables, now, attested, pass), pass, verifier, now, false).tables
        val first = Backup.fresh(emptyMap(), opened)
        assertEquals(opened, first)
        // Same rows under other local ids, as after the first restore.
        val stored = first.mapValues { (_, rows) -> rows.mapIndexed { i, r -> JsonObject(r + ("id" to JsonPrimitive(100 + i))) } }
        assertTrue(Backup.fresh(stored, opened).values.all { it.isEmpty() })
    }

    @Test
    fun dedupeIgnoresDemoAndPayoutStatus() {
        val opened = Backup.open(Backup.seal(tables, now, SoftSigner(Fixtures.keyA), pass), pass, verifier, now, true).tables
        val confirmedHere = stripped(tables).mapValues { (t, rows) ->
            if (t == "payouts") rows.map { JsonObject(it + ("status" to JsonPrimitive("CONFIRMED"))) } else rows
        }
        assertTrue(Backup.fresh(confirmedHere, opened).values.all { it.isEmpty() })
        val partial = mapOf("segments" to stripped(tables).getValue("segments").take(1))
        assertEquals(1, Backup.fresh(partial, opened).getValue("segments").size)
        assertEquals(2, Backup.fresh(partial, opened).getValue("payouts").size)
    }

    private fun x509(der: ByteArray) =
        CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(der)) as X509Certificate
}
