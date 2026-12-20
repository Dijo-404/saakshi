package saakshi.rider.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import saakshi.shared.backup.Tables
import saakshi.shared.model.IntegrityType
import saakshi.shared.model.PayoutKind
import saakshi.shared.model.SegmentKind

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

    // Enum columns checked here: the app calls valueOf on them later, and a bad value would crash it.
    fun segments(t: Tables) = decode(SegmentRow.serializer(), t["segments"]).map {
        require(it.kind in SEGMENT_KINDS && it.end >= it.start) { "segment" }
        it.copy(id = 0)
    }

    fun payouts(t: Tables) = decode(PayoutRow.serializer(), t["payouts"]).map {
        require(it.kind in PAYOUT_KINDS && it.status in STATUSES) { "payout" }
        it.copy(id = 0)
    }

    fun integrity(t: Tables) = decode(IntegrityRow.serializer(), t["integrity"]).map {
        require(it.type in INTEGRITY_TYPES) { "integrity" }
        it.copy(id = 0)
    }

    fun consents(t: Tables) = decode(ConsentRow.serializer(), t["consents"]).map { it.copy(id = 0) }

    private val SEGMENT_KINDS = SegmentKind.entries.map { it.name }.toSet()
    private val PAYOUT_KINDS = PayoutKind.entries.map { it.name }.toSet()
    private val INTEGRITY_TYPES = IntegrityType.entries.map { it.name }.toSet()
    private val STATUSES = setOf(PayoutRow.PENDING, PayoutRow.CONFIRMED, PayoutRow.REJECTED)

    private fun <T> encode(s: KSerializer<T>, rows: List<T>) = rows.map { JSON.encodeToJsonElement(s, it).jsonObject }

    private fun <T> decode(s: KSerializer<T>, rows: List<JsonObject>?) = rows.orEmpty().map { JSON.decodeFromJsonElement(s, it) }
}
