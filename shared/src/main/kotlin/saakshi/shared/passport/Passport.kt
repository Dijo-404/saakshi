package saakshi.shared.passport

import kotlinx.serialization.json.JsonObject
import saakshi.shared.scoring.Score
import java.util.Random

object Passport {
    fun payload(score: Score, subject: String, id: String, issuedAt: Long, app: AppInfo): Payload = TODO()

    fun json(payload: Payload): JsonObject = TODO()

    fun seal(payload: Payload, signer: Signer, withChain: Boolean): Envelope = TODO()

    fun newId(random: Random): String = TODO()
}
