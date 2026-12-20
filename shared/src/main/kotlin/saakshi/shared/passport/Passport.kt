package saakshi.shared.passport

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import saakshi.shared.scoring.Score
import java.util.Random

object Passport {
    private const val CROCKFORD = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    const val DAY_MS = 86_400_000L
    val VALIDITY_DAYS = listOf(7, 30, 90)
    internal val JSON = Json { encodeDefaults = true; explicitNulls = false }

    /** A v2 payload. BAND swaps every exact income figure for its band, so none can be read back. */
    fun payload(
        score: Score,
        subject: String,
        id: String,
        issuedAt: Long,
        app: AppInfo,
        validDays: Int = 30,
        disclosure: Disclosure = Disclosure.FULL,
    ): Payload {
        require(validDays in VALIDITY_DAYS) { "validity must be one of $VALIDITY_DAYS days" }
        val band = disclosure == Disclosure.BAND
        val s = score.summary
        return Payload(
            v = 2,
            id = id,
            subject = subject,
            issuedAt = issuedAt,
            expiresAt = issuedAt + validDays * DAY_MS,
            disclosure = disclosure,
            period = Period(score.from.toString(), score.to.toString()),
            summary = if (!band) s else s.copy(
                weeklyIncomeMedianPaise = null,
                earningsPerActiveHourPaise = null,
                weeklyIncomeBandPaise = Bands.of(s.weeklyIncomeMedianPaise ?: 0),
            ),
            expenses = score.expenses?.let { e ->
                if (!band) e else e.copy(weeklyNetMedianPaise = null, weeklyNetBandPaise = Bands.of(e.weeklyNetMedianPaise ?: 0))
            },
            integrity = score.integrity,
            demo = score.demo,
            app = app,
            restored = score.restored,
        )
    }

    fun json(payload: Payload): JsonObject = JSON.encodeToJsonElement(Payload.serializer(), payload).jsonObject

    fun seal(payload: Payload, signer: Signer, withChain: Boolean): Envelope = seal(json(payload), signer, withChain)

    fun seal(p: JsonObject, signer: Signer, withChain: Boolean): Envelope =
        Envelope(
            p = p,
            s = B64.enc(signer.sign(Canonical.encode(p).toByteArray())),
            k = B64.enc(signer.publicKey),
            chain = if (withChain) signer.chain.map(B64::enc) else emptyList(),
        )

    fun newId(random: Random): String = "PSP-" + (1..6).map { CROCKFORD[random.nextInt(32)] }.joinToString("")
}
