package saakshi.rider.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import saakshi.shared.backup.Tables

/** Room rows to and from backup JSON (D53). A column missing from an older backup takes its Kotlin default. */
object Rows {
    // No nulls (canonical JSON has none); unknown columns from a newer app are dropped, not fatal.
    private val JSON = Json { encodeDefaults = true; explicitNulls = false; ignoreUnknownKeys = true }

    fun tables(segments: List<SegmentRow>, payouts: List<PayoutRow>, integrity: List<IntegrityRow>, consents: List<ConsentRow>): Tables =
        mapOf(
            "segments" to encode(SegmentRow.serializer(), segments),
            "payouts" to encode(PayoutRow.serializer(), payouts),
            "integrity" to encode(IntegrityRow.serializer(), integrity),
            "consents" to encode(ConsentRow.serializer(), consents),
        )

    /** Decoded and encoded again, so rows from an older backup compare equal to the same rows stored here. */
    fun normalised(t: Tables): Tables = tables(segments(t), payouts(t), integrity(t), consents(t))

    fun segments(t: Tables) = decode(SegmentRow.serializer(), t["segments"]).map { it.copy(id = 0) }
    fun payouts(t: Tables) = decode(PayoutRow.serializer(), t["payouts"]).map { it.copy(id = 0) }
    fun integrity(t: Tables) = decode(IntegrityRow.serializer(), t["integrity"]).map { it.copy(id = 0) }
    fun consents(t: Tables) = decode(ConsentRow.serializer(), t["consents"]).map { it.copy(id = 0) }

    private fun <T> encode(s: KSerializer<T>, rows: List<T>) = rows.map { JSON.encodeToJsonElement(s, it).jsonObject }

    private fun <T> decode(s: KSerializer<T>, rows: List<JsonObject>?) = rows.orEmpty().map { JSON.decodeFromJsonElement(s, it) }
}
