package saakshi.shared.passport

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import kotlin.random.Random

/** Seeded random checks on canonical JSON, signed passports and damaged QR or file text. */
class PropertyTest {
    private val now = Fixtures.ISSUED_AT + Passport.DAY_MS
    private val root = Certs.cert(Fixtures.keyB.public, Fixtures.keyB.private, "Saakshi Test Root", Certs.ca())
    private val roots = listOf(CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(root)) as X509Certificate)
    private val verifier = Verifier(roots, Fixtures.PKG, listOf(Fixtures.certDigest)) { true }

    private val alphabet = "aZ09 _-\"\\/\b\u000c\n\r\t\u0001\u001féñ₹ரூहि€\uD83D\uDE00"

    private fun text(r: Random) = String(CharArray(r.nextInt(12)) { alphabet[r.nextInt(alphabet.length)] }).let {
        // Drop a half emoji at either end; a lone surrogate is not text a passport can carry.
        it.trimStart { c -> c.isLowSurrogate() }.trimEnd { c -> c.isHighSurrogate() }
    }

    private fun tree(r: Random, depth: Int): JsonElement = when (if (depth > 4) r.nextInt(3) else r.nextInt(5)) {
        0 -> JsonPrimitive(text(r))
        1 -> JsonPrimitive(r.nextBoolean())
        2 -> JsonPrimitive(
            when (r.nextInt(4)) {
                0 -> (1L shl 53) * (if (r.nextBoolean()) 1 else -1)
                1 -> 0L
                else -> r.nextLong(-(1L shl 53), 1L shl 53)
            },
        )
        3 -> JsonArray(List(r.nextInt(5)) { tree(r, depth + 1) })
        else -> JsonObject(List(r.nextInt(6)) { text(r) to tree(r, depth + 1) }.toMap())
    }

    @Test
    fun canonicalRoundTrips() {
        val r = Random(1)
        repeat(5_000) {
            val x = tree(r, 0)
            val text = Canonical.encode(x)
            assertEquals(x, Canonical.parse(text))
            assertEquals(text, Canonical.encode(Canonical.parse(text)))
        }
    }

    private fun leaves(e: JsonElement, path: List<Any> = emptyList()): List<List<Any>> = when (e) {
        is JsonObject -> e.flatMap { (k, v) -> leaves(v, path + k) }
        is JsonArray -> e.flatMapIndexed { i, v -> leaves(v, path + i) }
        else -> listOf(path)
    }

    private fun replace(e: JsonElement, path: List<Any>, f: (JsonPrimitive) -> JsonElement): JsonElement = when {
        path.isEmpty() -> f(e as JsonPrimitive)
        e is JsonObject -> JsonObject(e + (path[0] as String to replace(e.getValue(path[0] as String), path.drop(1), f)))
        else -> (e as JsonArray).toMutableList().also { it[path[0] as Int] = replace(it[path[0] as Int], path.drop(1), f) }.let(::JsonArray)
    }

    private fun mutate(r: Random, p: JsonPrimitive): JsonPrimitive = when {
        p.isString -> JsonPrimitive(if (p.content.isNotEmpty() && r.nextBoolean()) p.content.dropLast(1) else p.content + "x")
        p.content == "true" || p.content == "false" -> JsonPrimitive(p.content != "true")
        else -> JsonPrimitive(p.content.toLong() + if (r.nextBoolean()) 1 else -r.nextLong(1, 1_000_000))
    }

    @Test
    fun anySingleFieldChangeIsInvalid() {
        val r = Random(2)
        val signer = SoftSigner(Fixtures.keyA)
        val envelopes = listOf(
            Passport.seal(Fixtures.payload(), signer, withChain = false),
            Passport.seal(Fixtures.payloadV2(), signer, withChain = false),
            Passport.seal(Fixtures.payloadV2(Disclosure.BAND, demo = true, restored = Fixtures.restored), signer, withChain = false),
        )
        for (envelope in envelopes) {
            assertNotEquals(Status.INVALID, verifier.verify(Codec.qr(envelope), now).status)
            val paths = leaves(envelope.p)
            repeat(1_000) {
                val path = paths[r.nextInt(paths.size)]
                val p = replace(envelope.p, path) { mutate(r, it) } as JsonObject
                val verdict = verifier.verify(Codec.qr(envelope.copy(p = p)), now)
                assertEquals("changed $path", Status.INVALID, verdict.status)
            }
            // A dropped or added field, a changed signature or a swapped key are just as INVALID.
            val key = envelope.p.keys.random(r)
            assertEquals(Status.INVALID, verifier.verify(Codec.qr(envelope.copy(p = JsonObject(envelope.p - key))), now).status)
            assertEquals(Status.INVALID, verifier.verify(Codec.qr(envelope.copy(p = JsonObject(envelope.p + ("x" to JsonPrimitive(1))))), now).status)
            val sig = B64.dec(envelope.s).also { val i = r.nextInt(it.size); it[i] = (it[i].toInt() xor 1).toByte() }
            assertEquals(Status.INVALID, verifier.verify(Codec.qr(envelope.copy(s = B64.enc(sig))), now).status)
            val other = B64.enc(Fixtures.keyB.public.encoded)
            assertEquals(Status.INVALID, verifier.verify(Codec.qr(envelope.copy(k = other)), now).status)
        }
    }

    private fun damage(r: Random, text: String): String {
        val b = StringBuilder(text)
        repeat(1 + r.nextInt(3)) {
            val i = r.nextInt(b.length + 1)
            val c = if (r.nextInt(4) == 0) (r.nextInt(0x3000)).toChar() else (32 + r.nextInt(95)).toChar()
            when (r.nextInt(3)) {
                0 -> if (i < b.length) b.setCharAt(i, c) else b.append(c)
                1 -> if (i < b.length) b.deleteCharAt(i)
                else -> b.insert(i, c)
            }
        }
        return b.toString()
    }

    @Test
    fun damagedTextNeverCrashesTheVerifier() {
        val r = Random(3)
        val names = listOf("valid.qr.txt", "valid-v2.qr.txt", "band-v2.qr.txt", "demo.qr.txt", "valid.saakshi", "attested.saakshi", "attested-v2.saakshi")
        for (name in names) {
            val original = Fixtures.vector(name)
            val envelope = Codec.read(original)
            repeat(2_000) {
                val damaged = damage(r, original)
                val verdict = verifier.verify(damaged, now)
                // Only a change that leaves the signed bytes alone may still pass: spare base64 bits, outer
                // whitespace, or the chain's root, which is judged by the pinned copy rather than its own bytes.
                if (verdict.status != Status.INVALID) {
                    val read = Codec.read(damaged)
                    assertEquals("$name: $damaged", envelope.p, read.p)
                    assertEquals(B64.dec(envelope.s).toList(), B64.dec(read.s).toList())
                    assertEquals(B64.dec(envelope.k).toList(), B64.dec(read.k).toList())
                }
            }
        }
    }

    @Test
    fun deepNestingIsUnreadableNotACrash() {
        // A hostile .saakshi file of nested brackets must not overflow the stack of the lender's app.
        for (open in listOf("[", "{\"p\":")) {
            val text = open.repeat(200_000)
            assertEquals(Reason.UNREADABLE, verifier.verify(text, now).reason)
        }
        val nested = (1..20).fold<Int, JsonElement>(JsonPrimitive(1)) { e, _ -> JsonArray(listOf(e)) }
        assertEquals(nested, Canonical.parse(Canonical.encode(nested)))
    }
}
