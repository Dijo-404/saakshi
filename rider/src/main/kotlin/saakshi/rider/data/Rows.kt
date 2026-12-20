package saakshi.rider.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import saakshi.shared.backup.Tables
import saakshi.shared.model.IntegrityType
import saakshi.shared.model.PayoutKind
import saakshi.shared.model.SegmentKind

/** Rows of every backed-up table, typed. */
data class Batch(
    val segments: List<SegmentRow> = emptyList(),
    val payouts: List<PayoutRow> = emptyList(),
    val integrity: List<IntegrityRow> = emptyList(),
    val consents: List<ConsentRow> = emptyList(),
)

/** Room rows to and from backup JSON, and the merge rules for a restore (D53). */
object Rows {
    // No nulls (canonical JSON has none); unknown columns from a newer app are dropped, not fatal.
    private val JSON = Json { encodeDefaults = true; explicitNulls = false; ignoreUnknownKeys = true }

    // Columns added after backups began: an older backup lacks them and they take their default. Any other missing column refuses the row.
    private val LATER = setOf("distanceM", "origin")

    fun tables(segments: List<SegmentRow>, payouts: List<PayoutRow>, integrity: List<IntegrityRow>, consents: List<ConsentRow>): Tables =
        mapOf(
            "segments" to encode(SegmentRow.serializer(), segments),
            "payouts" to encode(PayoutRow.serializer(), payouts),
            "integrity" to encode(IntegrityRow.serializer(), integrity),
            "consents" to encode(ConsentRow.serializer(), consents),
        )

    /**
     * A backup's rows as they will be stored: ids dropped, [demo] forced on every row that has the flag (an
     * unattested backup), and [origin] (the backup key's subject) kept on rows that came from no other backup.
     * Enum columns are checked here: the app calls valueOf on them later, and a bad value would crash it.
     */
    fun batch(t: Tables, demo: Boolean, origin: String) = Batch(
        segments = decode(SegmentRow.serializer(), t["segments"]).map {
            require(it.kind in SEGMENT_KINDS && it.end >= it.start && it.distanceM >= 0) { "segment" }
            it.copy(id = 0, demo = demo || it.demo, origin = it.origin.ifEmpty { origin })
        },
        payouts = decode(PayoutRow.serializer(), t["payouts"]).map {
            require(it.kind in PAYOUT_KINDS && it.status in STATUSES) { "payout" }
            it.copy(id = 0, demo = demo || it.demo, origin = it.origin.ifEmpty { origin })
        },
        integrity = decode(IntegrityRow.serializer(), t["integrity"]).map {
            require(it.type in INTEGRITY_TYPES) { "integrity" }
            it.copy(id = 0, demo = demo || it.demo, origin = it.origin.ifEmpty { origin })
        },
        consents = decode(ConsentRow.serializer(), t["consents"]).map { it.copy(id = 0) },
    )

    /**
     * What [incoming] adds to [stored]. A segment keeps only the time no stored (or earlier incoming) segment
     * covers; integrity events match on (type, time), payouts on (time, amount, kind, source), consents on content.
     */
    fun fresh(stored: Batch, incoming: Batch): Batch {
        val taken = stored.segments.mapTo(mutableListOf()) { it.start to it.end }
        val segments = incoming.segments.flatMap { s -> clip(s, taken).onEach { taken += it.start to it.end } }
        val paid = stored.payouts.mapTo(HashSet(), ::payoutKey)
        val seen = stored.integrity.mapTo(HashSet()) { it.type to it.time }
        val consented = stored.consents.mapTo(HashSet()) { it.copy(id = 0) }
        return Batch(
            segments,
            incoming.payouts.filter { paid.add(payoutKey(it)) },
            incoming.integrity.filter { seen.add(it.type to it.time) },
            incoming.consents.filter { consented.add(it.copy(id = 0)) },
        )
    }

    /** The parts of [s] outside every [taken] interval, distance split by time share; nothing if no time is left. */
    fun clip(s: SegmentRow, taken: List<Pair<Long, Long>>): List<SegmentRow> {
        val parts = mutableListOf<Pair<Long, Long>>()
        var t = s.start
        for ((a, b) in taken.filter { (a, b) -> a < s.end && b > s.start }.sortedBy { it.first }) {
            if (a > t) parts += t to a
            t = maxOf(t, b)
        }
        if (t < s.end) parts += t to s.end
        // Cumulative shares, as in Scoring, so the parts of one segment never exceed its distance.
        fun share(x: Long) = s.distanceM * (x - s.start) / (s.end - s.start)
        return parts.map { (a, b) -> if (a == s.start && b == s.end) s else s.copy(start = a, end = b, distanceM = share(b) - share(a)) }
    }

    private fun payoutKey(p: PayoutRow) = listOf(p.time, p.amountPaise, p.kind, p.sourcePkg)

    private val SEGMENT_KINDS = SegmentKind.entries.map { it.name }.toSet()
    private val PAYOUT_KINDS = PayoutKind.entries.map { it.name }.toSet()
    private val INTEGRITY_TYPES = IntegrityType.entries.map { it.name }.toSet()
    private val STATUSES = setOf(PayoutRow.PENDING, PayoutRow.CONFIRMED, PayoutRow.REJECTED)

    private fun <T> encode(s: KSerializer<T>, rows: List<T>) = rows.map { JSON.encodeToJsonElement(s, it).jsonObject }

    private fun <T> decode(s: KSerializer<T>, rows: List<JsonObject>?): List<T> {
        val d = s.descriptor
        // Nullable columns are left out when null, so only they and LATER may be absent.
        val required = (0 until d.elementsCount).filterNot { d.getElementDescriptor(it).isNullable }.map(d::getElementName).toSet() - "id" - LATER
        return rows.orEmpty().map { row ->
            require(row.keys.containsAll(required)) { "missing ${required - row.keys}" }
            JSON.decodeFromJsonElement(s, row)
        }
    }
}
