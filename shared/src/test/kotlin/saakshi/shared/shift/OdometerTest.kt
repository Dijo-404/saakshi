package saakshi.shared.shift

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OdometerTest {
    // 0.001° of latitude is about 111 m.
    private fun fix(t: Long, lat: Double, acc: Float = 5f, mock: Boolean = false, speed: Float = 0f) =
        Fix(t * 1000, speed, acc, mock, lat, 80.0)

    @Test
    fun sumsHaversineBetweenFixes() {
        val o = Odometer()
        assertEquals(0L, o.step(fix(0, 13.000), false))
        assertEquals(111L, o.step(fix(10, 13.001), false))
        assertEquals(222L, o.step(fix(20, 13.003), false))
        assertEquals(111L, metres(13.0, 80.0, 13.001, 80.0).toLong())
    }

    @Test
    fun skipsPoorMockAndTeleportFixes() {
        val o = Odometer()
        o.step(fix(0, 13.000), false)
        assertEquals(0L, o.step(fix(10, 13.010, acc = 51f), false))
        assertEquals(0L, o.step(fix(20, 13.020, mock = true), false))
        assertEquals(1_112L, o.step(fix(30, 13.010), false))
        // A jump is not distance, but riding on from the new place is.
        assertEquals(0L, o.step(fix(40, 14.000), true))
        assertEquals(111L, o.step(fix(50, 14.001), false))
    }

    @Test
    fun impossibleSpeedIsNotDistanceEvenAfterLongGaps() {
        val o = Odometer()
        o.step(fix(0, 13.0), false)
        // 111 km in 10 min, past the monitor's 5-minute teleport window.
        assertEquals(0L, o.step(fix(600, 14.0), false))
        assertEquals(111L, o.step(fix(610, 14.001), false))
        // 11 km in 10 min (67 km/h) is a plausible gap in GPS and counts as a straight line.
        assertEquals(11_119L, o.step(fix(1210, 14.101), false))
    }

    @Test
    fun jitterInsideAccuracyWaitsForRealMovement() {
        val o = Odometer()
        o.step(fix(0, 13.0000), false)
        assertEquals(0L, o.step(fix(10, 13.0001, acc = 20f), false))
        assertEquals(0L, o.step(fix(20, 13.00015, acc = 20f), false))
        assertEquals(33L, o.step(fix(30, 13.0003, acc = 20f), false))
    }

    @Test
    fun withoutCoordinatesUsesSpeedOverTime() {
        val o = Odometer()
        o.step(Fix(0, 7f, 5f, false), false)
        assertEquals(35L, o.step(Fix(5_000, 7f, 5f, false), false))
        // Long gaps count at most a minute.
        assertEquals(420L, o.step(Fix(605_000, 7f, 5f, false), false))
        assertEquals(0L, o.step(Fix(605_000, 7f, 5f, false), false))
        // Standing still: speed noise is not distance, and the next ride counts only its own interval.
        assertEquals(0L, o.step(Fix(610_000, 0.3f, 15f, false), false))
        assertEquals(0L, o.step(Fix(670_000, 0.2f, 15f, false), false))
        assertEquals(25L, o.step(Fix(675_000, 5f, 5f, false), false))
    }

    @Test
    fun replayRideHasPlausibleDistance() {
        val o = Odometer()
        val total = (0 until 144).sumOf { o.step(Fix(it * 5_000L, 7f, 5f, false), false) }
        assertTrue("$total", total in 4_000..6_000)
    }
}
