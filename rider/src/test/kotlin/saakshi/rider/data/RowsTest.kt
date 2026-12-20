package saakshi.rider.data

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.shared.backup.Backup
import saakshi.shared.passport.Canonical

class RowsTest {
    private val segment = SegmentRow(id = 9, start = 1, end = 2, kind = "RIDING", speedKmh = 20, fixes = 3, distanceM = 1500)
    private val payout = PayoutRow(id = 4, time = 5, amountPaise = 124050, kind = "PAYOUT", sourcePkg = "in.zomato", demo = true, dedupe = "x")
    private val event = IntegrityRow(id = 1, time = 6, type = "MOCK_FIX")
    private val consent = ConsentRow(id = 2, passportId = "PSP-1", action = ConsentRow.SHOWN_QR, time = 7)

    @Test
    fun everyColumnRoundTripsWithNewIds() {
        val t = Rows.tables(listOf(segment), listOf(payout), listOf(event), listOf(consent))
        assertEquals(listOf(segment.copy(id = 0)), Rows.segments(t))
        assertEquals(listOf(payout.copy(id = 0)), Rows.payouts(t))
        assertEquals(listOf(event.copy(id = 0)), Rows.integrity(t))
        assertEquals(listOf(consent.copy(id = 0)), Rows.consents(t))
        // Canonical JSON has no nulls: unset columns are left out.
        assertFalse("accuracyM" in t.getValue("segments").single())
        t.values.flatten().forEach(Canonical::encode)
    }

    @Test
    fun missingColumnsTakeDefaults() {
        val old = JsonObject(mapOf("start" to JsonPrimitive(1), "end" to JsonPrimitive(2), "kind" to JsonPrimitive("RIDING"), "extra" to JsonPrimitive(5)))
        val row = Rows.segments(mapOf("segments" to listOf(old))).single()
        assertEquals(SegmentRow(start = 1, end = 2, kind = "RIDING"), row)
    }

    @Test
    fun everyEntityColumnIsWritten() {
        val full = Rows.tables(listOf(segment.copy(accuracyM = 8)), listOf(payout), listOf(event), listOf(consent.copy(note = "n")))
        val serializers = mapOf(
            "segments" to SegmentRow.serializer().descriptor,
            "payouts" to PayoutRow.serializer().descriptor,
            "integrity" to IntegrityRow.serializer().descriptor,
            "consents" to ConsentRow.serializer().descriptor,
        )
        serializers.forEach { (table, d) ->
            assertEquals(table, (0 until d.elementsCount).map(d::getElementName).toSet(), full.getValue(table).single().keys)
        }
        assertEquals(JsonPrimitive(1500), full.getValue("segments").single()["distanceM"])
    }

    @Test
    fun preDistanceBackupRestoresZeroDistance() {
        val old = JsonObject(mapOf("start" to JsonPrimitive(1), "end" to JsonPrimitive(2), "kind" to JsonPrimitive("RIDING"), "speedKmh" to JsonPrimitive(20), "fixes" to JsonPrimitive(3)))
        assertEquals(0L, Rows.segments(mapOf("segments" to listOf(old))).single().distanceM)
    }

    @Test
    fun olderBackupMatchesStoredRows() {
        val stored = Rows.tables(listOf(segment.copy(id = 50, distanceM = 0)), emptyList(), emptyList(), emptyList())
        val old = JsonObject(mapOf("start" to JsonPrimitive(1), "end" to JsonPrimitive(2), "kind" to JsonPrimitive("RIDING"), "speedKmh" to JsonPrimitive(20), "fixes" to JsonPrimitive(3)))
        val fresh = Backup.fresh(stored, Rows.normalised(mapOf("segments" to listOf(old))))
        assertTrue(fresh.getValue("segments").isEmpty())
    }

    @Test
    fun unknownKindsRefused() {
        fun seg(kind: String) = JsonObject(mapOf("start" to JsonPrimitive(1), "end" to JsonPrimitive(2), "kind" to JsonPrimitive(kind)))
        assertThrows(IllegalArgumentException::class.java) { Rows.normalised(mapOf("segments" to listOf(seg("FLYING")))) }
        val bad = Rows.tables(emptyList(), listOf(payout.copy(status = "PAID")), emptyList(), emptyList())
        assertThrows(IllegalArgumentException::class.java) { Rows.normalised(bad) }
        val type = Rows.tables(emptyList(), emptyList(), listOf(event.copy(type = "X")), emptyList())
        assertThrows(IllegalArgumentException::class.java) { Rows.normalised(type) }
    }
}
