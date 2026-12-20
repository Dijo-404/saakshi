package saakshi.shared.passport

import saakshi.shared.scoring.Band
import saakshi.shared.scoring.Expenses
import saakshi.shared.scoring.IntegrityCounts
import saakshi.shared.scoring.Restored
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

    // 30 days earlier, so the 7-day expired vector already reads EXPIRED on a real clock (from 24 Nov 2026).
    const val OLD_ISSUED_AT = ISSUED_AT - 30 * Passport.DAY_MS
    const val ID = "PSP-7Q2K9M"
    const val PKG = "in.saakshi.rider"
    val app = AppInfo(PKG, "0.2.0")

    fun score(demo: Boolean = false, expenses: Expenses? = null, restored: Restored? = null) = Score(
        from = LocalDate.of(2026, 9, 21),
        to = LocalDate.of(2026, 12, 17),
        weeks = emptyList(),
        summary = Summary(12, 540000, 3120, 74, 10384, 312, Band.B, 0),
        integrity = IntegrityCounts(0, 1, 14),
        demo = demo,
        integrityIds = emptyList(),
        expenses = expenses,
        restored = restored,
    )

    // Two restored weeks from one other key (keyB's subject).
    val restored by lazy { Restored(2, listOf(Crypto.subject(keyB.public.encoded))) }

    // 52 km a week at ₹3.50/km.
    val fuel = Expenses(fuelPaisePerKm = 350, weeklyDistanceMedianM = 52_000, weeklyFuelMedianPaise = 18_200, weeklyNetMedianPaise = 521_800)

    /** The v1 payload the committed v1 vectors were made from. */
    fun payload(demo: Boolean = false, key: KeyPair = keyA): Payload {
        val s = score(demo)
        return Payload(
            v = 1,
            id = ID,
            subject = Crypto.subject(key.public.encoded),
            issuedAt = ISSUED_AT,
            period = Period(s.from.toString(), s.to.toString()),
            summary = s.summary,
            integrity = s.integrity,
            demo = demo,
            app = app,
        )
    }

    fun payloadV2(
        disclosure: Disclosure = Disclosure.FULL,
        days: Int = 30,
        demo: Boolean = false,
        expenses: Expenses? = fuel,
        key: KeyPair = keyA,
        restored: Restored? = null,
        issuedAt: Long = ISSUED_AT,
    ): Payload {
        val shift = (ISSUED_AT - issuedAt) / Passport.DAY_MS
        val s = score(demo, expenses, restored).let { it.copy(from = it.from.minusDays(shift), to = it.to.minusDays(shift)) }
        return Passport.payload(s, Crypto.subject(key.public.encoded), ID, issuedAt, app, days, disclosure)
    }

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
