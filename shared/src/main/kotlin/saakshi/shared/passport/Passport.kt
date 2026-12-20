package saakshi.shared.passport

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import saakshi.shared.scoring.Score
import java.util.Random

object Passport {
    private const val CROCKFORD = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    internal val JSON = Json { encodeDefaults = true }

    fun payload(score: Score, subject: String, id: String, issuedAt: Long, app: AppInfo): Payload = Payload(
        id = id,
        subject = subject,
        issuedAt = issuedAt,
        period = Period(score.from.toString(), score.to.toString()),
        summary = score.summary,
        integrity = score.integrity,
        demo = score.demo,
        app = app,
    )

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
