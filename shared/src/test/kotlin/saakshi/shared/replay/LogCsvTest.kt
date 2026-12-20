package saakshi.shared.replay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import saakshi.shared.shift.Fix
import saakshi.shared.shift.Heuristic
import saakshi.shared.shift.Motion
import saakshi.shared.shift.Resampler
import saakshi.shared.shift.Sample
import saakshi.shared.shift.Windower
import java.io.File

class LogCsvTest {
    @Test
    fun parsesRowsAndFixes() {
        val rows = LogCsv.parse(
            sequenceOf(
                LogCsv.HEADER,
                "1797481800123,0.12,9.71,0.33,0.01,-0.02,0.00,,,,STATIONARY,POCKET,",
                "1797481800143,0.15,9.69,0.31,0.01,-0.01,0.00,0.0,6.5,1,STATIONARY,POCKET,",
                "garbage",
                "",
            ),
        ).toList()
        assertEquals(2, rows.size)
        assertEquals(Sample(1797481800123, 0.12f, 9.71f, 0.33f, 0.01f, -0.02f, 0f), rows[0].sample)
        assertNull(rows[0].fix)
        assertEquals(Fix(1797481800143, 0f, 6.5f, true), rows[1].fix)
    }

    @Test
    fun demoRidePhasesClassify() {
        val lines = File("../ml/data/sample/demo-ride.csv").readLines()
        assertEquals(LogCsv.HEADER, lines.first())
        val labels = lines.drop(1).associate { l -> l.split(',').let { it[0].toLong() to it[10] } }
        val phaseStarts = labels.entries.zipWithNext().filter { (a, b) -> a.value != b.value }.map { it.second.key }
        fun phase(t: Long) = phaseStarts.count { it <= t }

        val resampler = Resampler()
        val windower = Windower()
        val heuristic = Heuristic()
        var speed: Float? = null
        val votes = HashMap<Int, MutableList<Motion>>()
        for (row in LogCsv.parse(lines.asSequence())) {
            row.fix?.let { speed = it.speedMps }
            for (s in resampler.push(row.sample)) {
                val w = windower.push(s, speed) ?: continue
                if (phase(w.start) == phase(w.end)) votes.getOrPut(phase(w.start)) { mutableListOf() } += heuristic.classify(w)
            }
        }
        val expected = listOf(Motion.VEHICLE, Motion.WALKING, Motion.STATIONARY, Motion.VEHICLE)
        assertEquals(expected.indices.toSet(), votes.keys)
        for ((phase, motions) in votes) {
            val majority = motions.groupingBy { it }.eachCount().maxBy { it.value }.key
            assertEquals("phase $phase", expected[phase], majority)
        }
    }
}
