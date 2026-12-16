package saakshi.shared.passport

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import saakshi.shared.scoring.IntegrityCounts
import saakshi.shared.scoring.Summary

@Serializable
data class Period(val from: String, val to: String)

@Serializable
data class AppInfo(val pkg: String, val ver: String)

@Serializable
data class Payload(
    val v: Int = 1,
    val id: String,
    val subject: String,
    val issuedAt: Long,
    val period: Period,
    val summary: Summary,
    val integrity: IntegrityCounts,
    val demo: Boolean,
    val app: AppInfo,
)

data class Envelope(
    val p: JsonObject,
    val s: String,
    val k: String,
    val chain: List<String> = emptyList(),
)

interface Signer {
    val publicKey: ByteArray
    val chain: List<ByteArray>
    fun sign(data: ByteArray): ByteArray
}
