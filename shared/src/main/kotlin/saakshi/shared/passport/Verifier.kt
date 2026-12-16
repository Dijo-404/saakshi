package saakshi.shared.passport

import java.security.cert.X509Certificate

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
    fun verify(text: String, now: Long): Verdict = TODO()

    companion object {
        fun googleRoots(): List<X509Certificate> = TODO()
    }
}
