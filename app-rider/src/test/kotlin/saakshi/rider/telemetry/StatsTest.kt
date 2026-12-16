package saakshi.rider.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatsTest {
    private val before = "4321 (saakshi rider) S 1 4321 0 0 -1 4194624 9000 0 0 0 1200 300 0 0 10 -10 40 0 123 0 0"
    private val after = "4321 (saakshi rider) S 1 4321 0 0 -1 4194624 9100 0 0 0 1280 340 0 0 10 -10 40 0 123 0 0"

    @Test
    fun readsUtimePlusStimeEvenWithSpacesAndParensInComm() {
        assertEquals(1500L, Stats.ticks(before))
        assertEquals(1500L, Stats.ticks(before.replace("(saakshi rider)", "(a) b (c))")))
    }

    @Test
    fun cpuPercentIsTicksOverWallTimeAndCores() {
        val ticks = Stats.ticks(after) - Stats.ticks(before)
        assertEquals(15, Stats.cpuPercent(ticks, 2_000, 100, 4))
        assertEquals(60, Stats.cpuPercent(ticks, 2_000, 100, 1))
        assertNull(Stats.cpuPercent(ticks, 0, 100, 4))
    }
}
