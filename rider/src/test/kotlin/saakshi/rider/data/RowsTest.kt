package saakshi.rider.data

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.shared.passport.Canonical

class RowsTest {
    private val segment = SegmentRow(id = 9, start = 1, end = 2, kind = "RIDING", speedKmh = 20, fixes = 3, distanceM = 1500)
    private val payout = PayoutRow(id = 4, time = 5, amountPaise = 124050, kind = "PAYOUT", sourcePkg = "in.zomato", demo = true, dedupe = "x")
    private val event = IntegrityRow(id = 1, time = 6, type = "MOCK_FIX")
    private val consent = ConsentRow(id = 2, passportId = "PSP-1", action = ConsentRow.SHOWN_QR, time = 7)
    private val key = "BACKUPKEYSUBJECT"

    private fun all() = Rows.tables(listOf(segment), listOf(payout), listOf(event), listOf(consent))

    // A row as an older app wrote it: every column of its time, nothing added later.
    private fun oldSegment(vararg drop: String) = JsonObject(
        mapOf(
            "start" to JsonPrimitive(1), "end" to JsonPrimitive(2), "kind" to JsonPrimitive("RIDING"), "provisional" to JsonPrimitive(false),
            "speedKmh" to JsonPrimitive(20), "fixes" to JsonPrimitive(3), "demo" to JsonPrimitive(false), "id" to JsonPrimitive(77),
        ) - drop.toSet(),
    )

    private fun seg(start: Long, end: Long, distanceM: Long = 0) = SegmentRow(start = start, end = end, kind = "RIDING", distanceM = distanceM)

    @Test
    fun everyColumnRoundTripsWithNewIdsAndOrigin() {
        val b = Rows.batch(all(), demo = false, origin = key)
        assertEquals(listOf(segment.copy(id = 0, origin = key)), b.segments)
        assertEquals(listOf(payout.copy(id = 0, origin = key)), b.payouts)
        assertEquals(listOf(event.copy(id = 0, origin = key)), b.integrity)
        assertEquals(listOf(consent.copy(id = 0)), b.consents)
        // Canonical JSON has no nulls: unset columns are left out.
        assertFalse("accuracyM" in all().getValue("segments").single())
        all().values.flatten().forEach(Canonical::encode)
    }

    @Test
    fun originFromAnEarlierBackupIsKept() {
        val t = Rows.tables(listOf(segment.copy(origin = "FIRSTPHONESUBJCT")), emptyList(), emptyList(), emptyList())
        assertEquals("FIRSTPHONESUBJCT", Rows.batch(t, false, key).segments.single().origin)
    }

    @Test
    fun unattestedBackupForcesDemoOnEveryRow() {
        val t = Rows.tables(listOf(segment, segment.copy(start = 5, end = 6)), listOf(payout.copy(demo = false)), listOf(event), listOf(consent))
        val b = Rows.batch(t, demo = true, origin = key)
        assertTrue(b.segments.all { it.demo } && b.payouts.all { it.demo } && b.integrity.all { it.demo })
        assertEquals(PayoutRow.PENDING, b.payouts.single().status)
        // An attested backup keeps each row's own flag.
        val kept = Rows.batch(t, demo = false, origin = key)
        assertEquals(listOf(false), kept.payouts.map { it.demo })
    }

    @Test
    fun missingColumnsAreRefused() {
        listOf("demo", "provisional", "fixes", "kind").forEach { col ->
            assertThrows(col, IllegalArgumentException::class.java) { Rows.batch(mapOf("segments" to listOf(oldSegment(col))), true, key) }
        }
        val payoutNoDemo = JsonObject(all().getValue("payouts").single() - "demo")
        assertThrows(IllegalArgumentException::class.java) { Rows.batch(mapOf("payouts" to listOf(payoutNoDemo)), true, key) }
        val eventNoDemo = JsonObject(all().getValue("integrity").single() - "demo")
        assertThrows(IllegalArgumentException::class.java) { Rows.batch(mapOf("integrity" to listOf(eventNoDemo)), true, key) }
    }

    @Test
    fun laterAndNullableColumnsMayBeMissing() {
        // No distanceM, origin or accuracyM: written before those existed, or null.
        val row = Rows.batch(mapOf("segments" to listOf(oldSegment())), false, key).segments.single()
        assertEquals(SegmentRow(start = 1, end = 2, kind = "RIDING", speedKmh = 20, fixes = 3, origin = key), row)
        assertEquals(0L, row.distanceM)
        assertEquals(0L, row.id)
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
    fun unknownKindsRefused() {
        assertThrows(IllegalArgumentException::class.java) {
            Rows.batch(mapOf("segments" to listOf(JsonObject(oldSegment() + ("kind" to JsonPrimitive("FLYING"))))), false, key)
        }
        val bad = Rows.tables(emptyList(), listOf(payout.copy(status = "PAID")), emptyList(), emptyList())
        assertThrows(IllegalArgumentException::class.java) { Rows.batch(bad, false, key) }
        val type = Rows.tables(emptyList(), emptyList(), listOf(event.copy(type = "X")), emptyList())
        assertThrows(IllegalArgumentException::class.java) { Rows.batch(type, false, key) }
    }

    @Test
    fun clipKeepsOnlyUncoveredTime() {
        val s = seg(0, 100, distanceM = 1000)
        assertEquals(listOf(s), Rows.clip(s, emptyList()))
        assertEquals(listOf(s), Rows.clip(s, listOf(100L to 200L, -50L to 0L)))
        assertEquals(emptyList<SegmentRow>(), Rows.clip(s, listOf(-1L to 101L)))
        assertEquals(emptyList<SegmentRow>(), Rows.clip(s, listOf(0L to 60L, 50L to 100L)))
        val parts = Rows.clip(s, listOf(30L to 40L, 70L to 80L))
        assertEquals(listOf(0L to 30L, 40L to 70L, 80L to 100L), parts.map { it.start to it.end })
        assertEquals(listOf(300L, 300L, 200L), parts.map { it.distanceM })
        // Integer shares never add up to more than the whole.
        val odd = Rows.clip(seg(0, 3, distanceM = 10), listOf(1L to 2L))
        assertEquals(listOf(3L, 4L), odd.map { it.distanceM })
        assertTrue(odd.sumOf { it.distanceM } <= 10)
        assertEquals(emptyList<SegmentRow>(), Rows.clip(seg(5, 5), emptyList()))
    }

    @Test
    fun restoringTheSameBackupTwiceAddsNothing() {
        val t = Rows.tables(
            listOf(seg(0, 100, 500), seg(100, 200, 700)),
            listOf(payout, payout.copy(time = 9, dedupe = "y")),
            listOf(event, event.copy(time = 8, type = "TELEPORT")),
            listOf(consent),
        )
        val first = Rows.fresh(Batch(), Rows.batch(t, false, key))
        assertEquals(Rows.batch(t, false, key), first)
        assertEquals(Batch(), Rows.fresh(first, Rows.batch(t, false, key)))
    }

    @Test
    fun payoutsAndEventsDedupeByTheirFields() {
        val stored = Batch(payouts = listOf(payout.copy(id = 50, status = PayoutRow.CONFIRMED, dedupe = "local")), integrity = listOf(event.copy(id = 51, minutes = 3)))
        val incoming = Rows.batch(
            Rows.tables(
                emptyList(),
                listOf(payout.copy(dedupe = "other"), payout.copy(amountPaise = 1), payout.copy(kind = "TIP"), payout.copy(sourcePkg = "in.swiggy")),
                listOf(event, event.copy(type = "TELEPORT")),
                emptyList(),
            ),
            false, key,
        )
        val fresh = Rows.fresh(stored, incoming)
        assertEquals(listOf(1L to "PAYOUT", 124050L to "TIP", 124050L to "PAYOUT"), fresh.payouts.map { it.amountPaise to it.kind })
        assertEquals(listOf("TELEPORT"), fresh.integrity.map { it.type })
    }

    @Test
    fun backupRecordedInParallelWithLocalShifts() {
        // This phone recorded 09:00-10:00 and 11:00-12:00; the old phone, the same morning, 08:30-11:30.
        val h = 3_600_000L
        val local = Batch(segments = listOf(seg(9 * h, 10 * h, 9_000).copy(id = 1), seg(11 * h, 12 * h, 9_000).copy(id = 2, provisional = true)))
        val incoming = Rows.batch(Rows.tables(listOf(seg(8 * h + h / 2, 11 * h + h / 2, 18_000), seg(13 * h, 14 * h, 4_000)), emptyList(), emptyList(), emptyList()), false, key)
        val fresh = Rows.fresh(local, incoming)
        assertEquals(listOf(8 * h + h / 2 to 9 * h, 10 * h to 11 * h, 13 * h to 14 * h), fresh.segments.map { it.start to it.end })
        assertEquals(listOf(3_000L, 6_000L, 4_000L), fresh.segments.map { it.distanceM })
        assertTrue(fresh.segments.all { it.origin == key && it.id == 0L })
        // Restoring it again after the first restore adds nothing.
        assertEquals(Batch(), Rows.fresh(local.copy(segments = local.segments + fresh.segments), incoming))
    }
}
