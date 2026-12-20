package saakshi.shared.passport

import java.io.ByteArrayInputStream
import java.security.GeneralSecurityException
import java.security.PublicKey
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Date

enum class Status { VALID, UNVERIFIED, INVALID }

enum class Reason {
    UNREADABLE,
    UNSUPPORTED,
    TAMPERED,
    SUBJECT,
    CHAIN,
    KEY_MISMATCH,
    APP,
    SECURITY_LEVEL,
    BOOT_STATE,
    CHALLENGE,
    NOT_ATTESTED,
    CERT_NOT_PINNED,
}

data class Verdict(
    val status: Status,
    val reason: Reason? = null,
    val payload: Payload? = null,
    val subject: String? = null,
    val attestedNow: Boolean = false,
    val demo: Boolean = false,
    val stale: Boolean = false,
)

class Verifier(
    private val roots: List<X509Certificate>,
    private val pkg: String,
    private val certDigests: List<ByteArray>,
    private val known: (String) -> Boolean,
) {
    private val anchors = roots.mapNotNull { root -> runCatching { root.publicKey.encoded to root }.getOrNull() }

    fun verify(text: String, now: Long): Verdict {
        val envelope = try {
            Codec.read(text)
        } catch (e: Exception) {
            return Verdict(Status.INVALID, Reason.UNREADABLE)
        }
        val payload = runCatching { Passport.JSON.decodeFromJsonElement(Payload.serializer(), envelope.p) }.getOrNull()
        if (payload == null || payload.v != 1 || Passport.json(payload) != envelope.p) {
            return Verdict(Status.INVALID, Reason.UNSUPPORTED)
        }
        val base = Verdict(
            status = Status.INVALID,
            payload = payload,
            subject = payload.subject,
            demo = payload.demo,
            stale = now - payload.issuedAt > STALE_MS,
        )
        val k = runCatching { B64.dec(envelope.k) }.getOrNull()
        val sig = runCatching { B64.dec(envelope.s) }.getOrNull()
        if (k == null || sig == null || !Crypto.verify(k, Canonical.encode(envelope.p).toByteArray(), sig)) {
            return base.copy(reason = Reason.TAMPERED)
        }
        if (payload.subject != Crypto.subject(k)) return base.copy(reason = Reason.SUBJECT)
        val chained = envelope.chain.isNotEmpty()
        if (chained) attest(envelope.chain, k, now)?.let { return base.copy(reason = it) }
        return when {
            chained && certDigests.isNotEmpty() -> base.copy(status = Status.VALID, attestedNow = true)
            chained -> base.copy(status = Status.UNVERIFIED, reason = Reason.CERT_NOT_PINNED)
            known(payload.subject) -> base.copy(status = Status.VALID)
            else -> base.copy(status = Status.UNVERIFIED, reason = Reason.NOT_ATTESTED)
        }
    }

    /** The passport's key rules for other signed files (backups, D53): an attested chain, this app, pinned cert. */
    fun genuine(k: ByteArray, chain: List<String>, now: Long): Reason? = when {
        chain.isEmpty() -> Reason.NOT_ATTESTED
        else -> attest(chain, k, now) ?: Reason.CERT_NOT_PINNED.takeIf { certDigests.isEmpty() }
    }

    private fun attest(chain: List<String>, k: ByteArray, now: Long): Reason? {
        val certs = try {
            chain.map { cert(B64.dec(it)) }
        } catch (e: Exception) {
            return Reason.CHAIN
        }
        if (certs.size < 2 || certs.zipWithNext().any { (cert, issuer) -> !signedBy(cert, issuer.publicKey) }) return Reason.CHAIN
        val anchor = anchors.firstOrNull { it.first.contentEquals(certs.last().publicKey.encoded) }?.second ?: return Reason.CHAIN
        // Devices may carry an expired copy of a re-issued Google root, so the root is judged by our pinned copy.
        if ((certs.subList(1, certs.size - 1) + anchor).any { !issuer(it, now) }) return Reason.CHAIN
        val leaf = certs.first()
        if (!leaf.publicKey.encoded.contentEquals(k)) return Reason.KEY_MISMATCH
        val extension = leaf.getExtensionValue(Attestation.OID) ?: return Reason.NOT_ATTESTED
        val description = try {
            Attestation.parse(Der.one(extension).content)
        } catch (e: Exception) {
            return Reason.CHAIN
        }
        return when {
            !hardware(description.securityLevel) || !hardware(description.keySecurityLevel) -> Reason.SECURITY_LEVEL
            !description.locked || description.bootState != Attestation.VERIFIED -> Reason.BOOT_STATE
            description.challenge.size != 32 -> Reason.CHALLENGE
            pkg !in description.packages -> Reason.APP
            certDigests.isNotEmpty() && description.digests.none { d -> certDigests.any { it.contentEquals(d) } } -> Reason.APP
            else -> null
        }
    }

    companion object {
        private const val STALE_MS = 30L * 24 * 60 * 60 * 1000
        private const val END = "-----END CERTIFICATE-----"

        fun googleRoots(): List<X509Certificate> {
            val pem = Verifier::class.java.getResourceAsStream("/passport/roots/google.pem")!!.use { it.readBytes().decodeToString() }
            // Runtimes without ML-DSA may fail to parse the PQC root; it could not anchor a chain there anyway.
            return pem.split(END).filter { it.isNotBlank() }.mapNotNull { runCatching { cert((it + END).toByteArray()) }.getOrNull() }
        }

        private fun cert(bytes: ByteArray): X509Certificate =
            CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(bytes)) as X509Certificate

        private fun hardware(level: Int) = level == Attestation.TEE || level == Attestation.STRONGBOX

        // The leaf is exempt: attestation leaves often carry odd validity dates.
        private fun issuer(cert: X509Certificate, now: Long): Boolean =
            cert.basicConstraints >= 0 &&
                cert.keyUsage.let { it == null || it.getOrElse(5) { false } } &&
                cert.getExtensionValue(Attestation.OID) == null &&
                runCatching { cert.checkValidity(Date(now)) }.isSuccess

        private fun signedBy(cert: X509Certificate, key: PublicKey): Boolean = try {
            cert.verify(key)
            true
        } catch (e: GeneralSecurityException) {
            false
        }
    }
}
