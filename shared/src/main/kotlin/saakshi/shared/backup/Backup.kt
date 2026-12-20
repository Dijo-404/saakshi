package saakshi.shared.backup

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import saakshi.shared.passport.B64
import saakshi.shared.passport.Canonical
import saakshi.shared.passport.Codec
import saakshi.shared.passport.Crypto
import saakshi.shared.passport.Passport
import saakshi.shared.passport.Reason
import saakshi.shared.passport.Signer
import saakshi.shared.passport.Verifier
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Table name to rows; each row is one Room entity as JSON, without its local id. */
typealias Tables = Map<String, List<JsonObject>>

enum class Problem { UNREADABLE, UNSUPPORTED, PASSPHRASE, TAMPERED, NOT_GENUINE }

class Refused(val problem: Problem, val reason: Reason? = null) : Exception(problem.name)

/** [demo]: the signing key was not hardware-attested, so every row was marked demo (tools builds only). */
data class Opened(val tables: Tables, val createdAt: Long, val demo: Boolean)

/**
 * File: MAGIC, version byte, PBKDF2 iterations (int), salt (16), IV (12), then AES-256-GCM of a
 * canonical `{p, s, k, chain}` envelope whose `p` is `{v, createdAt, tables}`. The header is the AAD.
 */
object Backup {
    const val EXT = "saakshibak"
    const val VERSION = 1
    const val ITERATIONS = 210_000
    const val MIN_PASSPHRASE = 8
    val TABLES = listOf("segments", "payouts", "integrity", "consents")

    // Tables whose rows carry a demo flag (rule 5); consents have none.
    private val DEMO_TABLES = setOf("segments", "payouts", "integrity")

    private val MAGIC = "SAAKSHIBAK".toByteArray()
    private const val MAX_ITERATIONS = 5_000_000
    private const val SALT = 16
    private const val IV = 12
    private const val TAG_BITS = 128
    private val HEADER = MAGIC.size + 1 + 4 + SALT + IV
    private val IGNORED = setOf("id", "demo")

    fun seal(tables: Tables, createdAt: Long, signer: Signer, passphrase: CharArray, random: SecureRandom = SecureRandom()): ByteArray {
        val p = JsonObject(
            mapOf(
                "v" to JsonPrimitive(VERSION),
                "createdAt" to JsonPrimitive(createdAt),
                "tables" to JsonObject(TABLES.associateWith { t -> JsonArray(tables[t].orEmpty().map { JsonObject(it - "id") }) }),
            ),
        )
        return encrypt(Codec.file(Passport.seal(p, signer, withChain = true)).toByteArray(), passphrase, random)
    }

    fun open(bytes: ByteArray, passphrase: CharArray, verifier: Verifier, now: Long, allowSoftware: Boolean): Opened {
        val plain = decrypt(bytes, passphrase)
        val envelope = runCatching { Codec.read(plain.decodeToString()) }.getOrElse { throw Refused(Problem.UNREADABLE) }
        val p = envelope.p
        if ((p["v"] as? JsonPrimitive)?.longOrNull != VERSION.toLong()) throw Refused(Problem.UNSUPPORTED)
        val k = runCatching { B64.dec(envelope.k) }.getOrNull()
        val sig = runCatching { B64.dec(envelope.s) }.getOrNull()
        if (k == null || sig == null || !Crypto.verify(k, Canonical.encode(p).toByteArray(), sig)) throw Refused(Problem.TAMPERED)
        val reason = verifier.genuine(k, envelope.chain, now)
        if (reason != null && !allowSoftware) throw Refused(Problem.NOT_GENUINE, reason)
        val demo = reason != null
        val tables = runCatching {
            val all = p["tables"] as JsonObject
            TABLES.associateWith { t -> (all[t] as? JsonArray).orEmpty().map { row -> (row as JsonObject).let { if (demo && t in DEMO_TABLES) marked(it) else it } } }
        }.getOrElse { throw Refused(Problem.UNREADABLE) }
        val createdAt = (p["createdAt"] as? JsonPrimitive)?.longOrNull ?: throw Refused(Problem.UNREADABLE)
        return Opened(tables, createdAt, demo)
    }

    /** Rows of [incoming] not already in [existing], matched by content because ids differ between installs. */
    fun fresh(existing: Tables, incoming: Tables): Tables = incoming.mapValues { (table, rows) ->
        val seen = existing[table].orEmpty().mapTo(HashSet(), ::key)
        rows.filter { seen.add(key(it)) }
    }

    // Payouts carry their own dedupe key, so a payout confirmed on one phone and pending in the backup is one payout.
    private fun key(row: JsonObject): String =
        row["dedupe"]?.let { "dedupe:$it" } ?: Canonical.encode(JsonObject(row - IGNORED))

    internal fun encrypt(plain: ByteArray, passphrase: CharArray, random: SecureRandom): ByteArray {
        val salt = ByteArray(SALT).also(random::nextBytes)
        val iv = ByteArray(IV).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER).put(MAGIC).put(VERSION.toByte()).putInt(ITERATIONS).put(salt).put(iv).array()
        return header + cipher(Cipher.ENCRYPT_MODE, passphrase, salt, ITERATIONS, iv, header).doFinal(plain)
    }

    internal fun decrypt(bytes: ByteArray, passphrase: CharArray): ByteArray {
        if (bytes.size < HEADER + TAG_BITS / 8 || !bytes.copyOf(MAGIC.size).contentEquals(MAGIC)) throw Refused(Problem.UNREADABLE)
        val head = ByteBuffer.wrap(bytes, MAGIC.size, HEADER - MAGIC.size)
        if (head.get().toInt() != VERSION) throw Refused(Problem.UNSUPPORTED)
        // Bounded so a crafted file can't stall the phone in the KDF.
        val iterations = head.int.takeIf { it in ITERATIONS..MAX_ITERATIONS } ?: throw Refused(Problem.UNREADABLE)
        val salt = ByteArray(SALT).also { head.get(it) }
        val iv = ByteArray(IV).also { head.get(it) }
        return try {
            cipher(Cipher.DECRYPT_MODE, passphrase, salt, iterations, iv, bytes.copyOf(HEADER)).doFinal(bytes, HEADER, bytes.size - HEADER)
        } catch (e: AEADBadTagException) {
            throw Refused(Problem.PASSPHRASE)
        }
    }

    // Set even when the column is missing: an absent flag would decode as real data.
    private fun marked(row: JsonObject) = JsonObject(row + ("demo" to JsonPrimitive(true)))

    private fun cipher(mode: Int, passphrase: CharArray, salt: ByteArray, iterations: Int, iv: ByteArray, aad: ByteArray): Cipher {
        val spec = PBEKeySpec(passphrase, salt, iterations, 256)
        val key = try {
            SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(TAG_BITS, iv))
            updateAAD(aad)
        }
    }
}
