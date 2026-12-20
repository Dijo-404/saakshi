package saakshi.shared.passport

import java.io.ByteArrayInputStream
import java.security.GeneralSecurityException
import java.security.PublicKey
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Date

enum class Status { VALID, UNVERIFIED, EXPIRED, INVALID }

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
    FUTURE,
}

data class Verdict(
    val status: Status,
    val reason: Reason? = null,
    val payload: Payload? = null,
    val subject: String? = null,
    val attestedNow: Boolean = false,
    val demo: Boolean = false,
    val stale: Boolean = false,
) {
    /** Only a VALID file whose chain passed at the scan proves the key for later QR-only scans; EXPIRED never does. */
    val provesKey: Boolean get() = status == Status.VALID && attestedNow
}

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
        if (payload == null || !payload.wellFormed() || Passport.json(payload) != envelope.p) {
            return Verdict(Status.INVALID, Reason.UNSUPPORTED)
        }
        val base = Verdict(
            status = Status.INVALID,
            payload = payload,
            subject = payload.subject,
            demo = payload.demo,
            stale = payload.v == 1 && now - payload.issuedAt > STALE_MS,
        )
        val k = runCatching { B64.dec(envelope.k) }.getOrNull()
        val sig = runCatching { B64.dec(envelope.s) }.getOrNull()
        if (k == null || sig == null || !Crypto.verify(k, Canonical.encode(envelope.p).toByteArray(), sig)) {
            return base.copy(reason = Reason.TAMPERED)
        }
        if (payload.subject != Crypto.subject(k)) return base.copy(reason = Reason.SUBJECT)
        val chained = envelope.chain.isNotEmpty()
        // issuedAt is signer-chosen, so it may stand in for the scan time only while an unexpired v2 passport bounds it.
        val unexpired = payload.expiresAt.let { it != null && now <= it }
        val chainedNow = chained && attest(envelope.chain, k, now) == null
        if (chained && !chainedNow) {
            attest(envelope.chain, k, now, payload.issuedAt.takeIf { unexpired })?.let { return base.copy(reason = it) }
        }
        // The rider's offline clock sets issuedAt; a clock set ahead would push the validity window into the future.
        if (payload.issuedAt > now + SKEW_MS) return base.copy(reason = Reason.FUTURE)
        val attested = chained && certDigests.isNotEmpty()
        val unproven = when {
            attested -> null
            chained -> Reason.CERT_NOT_PINNED
            known(payload.subject) -> null
            else -> Reason.NOT_ATTESTED
        }
        // Checked last, so a forged or broken passport is INVALID rather than merely expired; the reason keeps the key state.
        val expired = payload.expiresAt.let { it != null && now > it }
        return when {
            expired -> base.copy(status = Status.EXPIRED, reason = unproven, attestedNow = attested && chainedNow)
            unproven == null -> base.copy(status = Status.VALID, attestedNow = attested && chainedNow)
            else -> base.copy(status = Status.UNVERIFIED, reason = unproven)
        }
    }

    /**
     * The passport's key rules for other signed files (backups, D53): an attested chain, this app, pinned cert.
     * Certificate dates are judged at [now]; [signedAt] may stand in only after a certificate has since expired.
     */
    fun genuine(k: ByteArray, chain: List<String>, now: Long, signedAt: Long? = null): Reason? = when {
        chain.isEmpty() -> Reason.NOT_ATTESTED
        else -> attest(chain, k, now, signedAt) ?: Reason.CERT_NOT_PINNED.takeIf { certDigests.isEmpty() }
    }

    // A pass at an earlier [signedAt] after a fail at [now] can only mean a certificate expired in between.
    private fun attest(chain: List<String>, k: ByteArray, now: Long, signedAt: Long?): Reason? {
        val reason = attest(chain, k, now)
        return if (reason == Reason.CHAIN && signedAt != null && signedAt <= now) attest(chain, k, signedAt) else reason
    }

    private fun attest(chain: List<String>, k: ByteArray, at: Long): Reason? {
        val certs = try {
            chain.map { cert(B64.dec(it)) }
        } catch (e: Exception) {
            return Reason.CHAIN
        }
        if (certs.size < 2 || certs.zipWithNext().any { (cert, issuer) -> !signedBy(cert, issuer.publicKey) }) return Reason.CHAIN
        val anchor = anchors.firstOrNull { it.first.contentEquals(certs.last().publicKey.encoded) }?.second ?: return Reason.CHAIN
        // Devices may carry an expired copy of a re-issued Google root, so the root is judged by our pinned copy.
        if ((certs.subList(1, certs.size - 1) + anchor).any { !issuer(it, at) }) return Reason.CHAIN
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
        const val SKEW_MS = 24L * 60 * 60 * 1000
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
        private fun issuer(cert: X509Certificate, at: Long): Boolean =
            cert.basicConstraints >= 0 &&
                cert.keyUsage.let { it == null || it.getOrElse(5) { false } } &&
                cert.getExtensionValue(Attestation.OID) == null &&
                runCatching { cert.checkValidity(Date(at)) }.isSuccess

        private fun signedBy(cert: X509Certificate, key: PublicKey): Boolean = try {
            cert.verify(key)
            true
        } catch (e: GeneralSecurityException) {
            false
        }
    }
}
