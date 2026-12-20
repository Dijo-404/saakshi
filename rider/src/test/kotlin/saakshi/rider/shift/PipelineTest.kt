package saakshi.rider.shift

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.rider.data.IntegrityRow
import saakshi.rider.data.SegmentRow
import saakshi.shared.replay.LogCsv
import saakshi.shared.shift.Heuristic
import saakshi.shared.shift.Sample
import java.io.File

class PipelineTest {
    private class FakeSink : Sink {
        var from = 0L
        var rows = emptyList<SegmentRow>()
        val integrity = ArrayList<IntegrityRow>()

        override suspend fun integrity(rows: List<IntegrityRow>) {
            integrity += rows
        }

        override suspend fun segments(from: Long, demo: Boolean, rows: List<SegmentRow>) {
            this.from = from
            this.rows = rows
        }
    }

    @Test
    fun demoRideGivesRidingDropOffAndWaiting() = runBlocking {
        val sink = FakeSink()
        val pipeline = Pipeline(Heuristic(), sink, demo = true)
        val rows = File("../ml/data/sample/demo-ride.csv").useLines { LogCsv.parse(it).toList() }
        rows.forEachIndexed { i, row ->
            row.fix?.let(pipeline::fix)
            pipeline.sample(row.sample)
            if (i % 5_000 == 0) pipeline.save()
        }
        pipeline.close(rows.last().sample.t)

        val kinds = sink.rows.map { it.kind }
        assertEquals(listOf("RIDING", "DROP_OFF", "WAITING", "RIDING"), kinds)
        assertTrue(sink.rows.all { it.demo && !it.provisional })
        assertEquals(sink.rows.first().start, sink.from)
        val ride = sink.rows.first()
        assertTrue(ride.fixes > 0 && ride.speedKmh!! >= 8)
        assertTrue(sink.integrity.none { it.type == "MOCK_FIX" })
        // No coordinates in the log, so distance comes from speed: a few km over the two rides, at most a boundary fix while waiting.
        val riding = sink.rows.filter { it.kind == "RIDING" }.sumOf { it.distanceM }
        assertTrue("$riding", riding in 2_000..8_000)
        assertTrue(sink.rows.single { it.kind == "WAITING" }.distanceM < 60)
    }

    @Test
    fun sensorGapIsNotBridged() = runBlocking {
        val sink = FakeSink()
        val pipeline = Pipeline(Heuristic(), sink, demo = false)
        val gapEnd = 60_000L + 30 * 60_000L
        val times = (0 until 1_500).map { it * 40L } + (0 until 250).map { gapEnd + it * 40L }
        times.forEach { pipeline.sample(Sample(it, 0f, 9.8f, 0f, 0f, 0f, 0f)) }
        pipeline.close(times.last())

        assertTrue(sink.rows.isNotEmpty())
        assertTrue(sink.rows.none { it.start < gapEnd && it.end > 60_000L })
    }
}
