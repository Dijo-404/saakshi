package saakshi.shared.passport

import java.math.BigInteger
import java.security.PrivateKey
import java.security.PublicKey

internal object Certs {
    private const val ECDSA_SHA256 = "1.2.840.10045.4.3.2"

    fun keyDescription(
        level: Int = Attestation.TEE,
        challenge: ByteArray = ByteArray(32) { it.toByte() },
        pkg: String = Fixtures.PKG,
        digest: ByteArray = Fixtures.certDigest,
    ): ByteArray {
        val appId = seq(
            set(seq(octets(pkg.toByteArray()), int(1))),
            set(octets(digest)),
        )
        return seq(
            int(300), enumerated(level), int(300), enumerated(level),
            octets(challenge), octets(ByteArray(0)),
            seq(tlv(byteArrayOf(0xbf.toByte(), 0x85.toByte(), 0x45), octets(appId))),
            seq(),
        )
    }

    fun cert(subject: PublicKey, issuer: PrivateKey, name: String, extension: ByteArray? = null): ByteArray {
        val extensions = extension?.let { listOf(tlv(0xa3, seq(seq(oid(Attestation.OID), octets(it))))) }.orEmpty()
        val tbs = seq(
            tlv(0xa0, int(2)),
            int(name.hashCode().toLong() and 0x7fffffff),
            seq(oid(ECDSA_SHA256)),
            name("Saakshi Test Root"),
            seq(tlv(0x17, "250101000000Z".toByteArray()), tlv(0x17, "491231235959Z".toByteArray())),
            name(name),
            subject.encoded,
            *extensions.toTypedArray(),
        )
        return seq(tbs, seq(oid(ECDSA_SHA256)), tlv(0x03, byteArrayOf(0) + Fixtures.sign(issuer, tbs)))
    }

    fun tlv(tag: Int, vararg parts: ByteArray) = tlv(byteArrayOf(tag.toByte()), *parts)

    private fun tlv(tag: ByteArray, vararg parts: ByteArray): ByteArray {
        val body = parts.fold(ByteArray(0)) { acc, b -> acc + b }
        val n = body.size
        val length = when {
            n < 0x80 -> byteArrayOf(n.toByte())
            n < 0x100 -> byteArrayOf(0x81.toByte(), n.toByte())
            else -> byteArrayOf(0x82.toByte(), (n shr 8).toByte(), n.toByte())
        }
        return tag + length + body
    }

    fun seq(vararg parts: ByteArray) = tlv(0x30, *parts)
    private fun set(vararg parts: ByteArray) = tlv(0x31, *parts)
    fun octets(bytes: ByteArray) = tlv(0x04, bytes)
    private fun int(v: Long) = tlv(0x02, BigInteger.valueOf(v).toByteArray())
    private fun enumerated(v: Int) = tlv(0x0a, BigInteger.valueOf(v.toLong()).toByteArray())
    private fun name(cn: String) = seq(set(seq(oid("2.5.4.3"), tlv(0x0c, cn.toByteArray()))))

    private fun oid(dotted: String): ByteArray {
        val arcs = dotted.split('.').map { it.toLong() }
        val body = mutableListOf((arcs[0] * 40 + arcs[1]).toByte())
        for (arc in arcs.drop(2)) {
            val groups = generateSequence(arc) { it shr 7 }.takeWhile { it > 0 }.map { (it and 0x7f).toInt() }.toList().ifEmpty { listOf(0) }
            groups.reversed().forEachIndexed { i, g -> body += (if (i < groups.size - 1) g or 0x80 else g).toByte() }
        }
        return tlv(0x06, body.toByteArray())
    }
}
