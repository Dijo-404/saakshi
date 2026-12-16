package saakshi.shared.passport

import saakshi.shared.scoring.Band
import saakshi.shared.scoring.IntegrityCounts
import saakshi.shared.scoring.Score
import saakshi.shared.scoring.Summary
import java.io.File
import java.security.KeyFactory
import java.security.KeyPair
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.time.LocalDate

internal object Fixtures {
    val dir = File("test-vectors")
    val keyA by lazy { key("test-key") }
    val keyB by lazy { key("wrong-key") }
    val certDigest: ByteArray = Crypto.sha256("saakshi-test-release-cert".toByteArray())
    const val ISSUED_AT = 1797483600000L
    const val ID = "PSP-7Q2K9M"
    const val PKG = "in.saakshi.rider"
    val app = AppInfo(PKG, "0.2.0")

    fun score(demo: Boolean = false) = Score(
        from = LocalDate.of(2026, 9, 21),
        to = LocalDate.of(2026, 12, 17),
        weeks = emptyList(),
        summary = Summary(12, 540000, 3120, 74, 10384, 312, Band.B, 0),
        integrity = IntegrityCounts(0, 1, 14),
        demo = demo,
        integrityIds = emptyList(),
    )

    fun payload(demo: Boolean = false, key: KeyPair = keyA) =
        Passport.payload(score(demo), Crypto.subject(key.public.encoded), ID, ISSUED_AT, app)

    fun sign(key: PrivateKey, data: ByteArray): ByteArray =
        Signature.getInstance("SHA256withECDSA").run { initSign(key); update(data); sign() }

    fun vector(name: String) = File(dir, name).readText()

    private fun key(name: String): KeyPair {
        val factory = KeyFactory.getInstance("EC")
        return KeyPair(
            factory.generatePublic(X509EncodedKeySpec(B64.dec(vector("$name.pub.b64").trim()))),
            factory.generatePrivate(PKCS8EncodedKeySpec(B64.dec(vector("$name.pk8.b64").trim()))),
        )
    }
}

internal class SoftSigner(private val pair: KeyPair, override val chain: List<ByteArray> = emptyList()) : Signer {
    override val publicKey: ByteArray get() = pair.public.encoded

    override fun sign(data: ByteArray): ByteArray = Fixtures.sign(pair.private, data)
}
