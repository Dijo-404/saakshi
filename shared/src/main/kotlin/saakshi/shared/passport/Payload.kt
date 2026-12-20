package saakshi.shared.passport

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import saakshi.shared.scoring.Expenses
import saakshi.shared.scoring.Fuel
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
    val expiresAt: Long? = null,
    val disclosure: Disclosure? = null,
    val expenses: Expenses? = null,
)

val Payload.band: Boolean get() = disclosure == Disclosure.BAND

// Each version has one exact field set; serialization alone would let optional fields drift between them.
internal fun Payload.wellFormed(): Boolean {
    val s = summary
    val exact = s.weeklyIncomeMedianPaise != null && s.earningsPerActiveHourPaise != null && s.weeklyIncomeBandPaise == null
    return when (v) {
        1 -> exact && expiresAt == null && disclosure == null && expenses == null
        // Only the validities the app offers, so a rogue build cannot sign a passport good for years.
        2 -> expiresAt != null && expiresAt - issuedAt in Passport.VALIDITY_DAYS.map { it * Passport.DAY_MS } &&
            expenses.let { it == null || it.fuelPaisePerKm in 1..Fuel.MAX_PAISE_PER_KM } && when (disclosure) {
            Disclosure.FULL -> exact && expenses.let { it == null || (it.weeklyNetMedianPaise != null && it.weeklyNetBandPaise == null) }
            Disclosure.BAND ->
                s.weeklyIncomeMedianPaise == null && s.earningsPerActiveHourPaise == null && s.weeklyIncomeBandPaise in Bands.ALL &&
                    expenses.let { it == null || (it.weeklyNetMedianPaise == null && it.weeklyNetBandPaise in Bands.ALL) }
            null -> false
        }
        else -> false
    }
}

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
