package saakshi.shared.integrity

import org.junit.Assert.assertEquals
import org.junit.Test
import saakshi.shared.model.IntegrityEvent
import saakshi.shared.model.IntegrityType
import saakshi.shared.shift.Fix
import saakshi.shared.shift.Motion

class MonitorTest {
    private fun fix(t: Long, kmh: Float = 0f, acc: Float = 10f, mock: Boolean = false, lat: Double? = null, lon: Double? = null) =
        Fix(t, kmh / 3.6f, acc, mock, lat, lon)

    private fun Monitor.feed(fixes: List<Fix>, motion: Motion?) = fixes.flatMap { onFix(it, motion) }

    @Test
    fun mockFixOncePerEpisode() {
        val monitor = Monitor(demo = true)
        val events = monitor.feed(listOf(0L, 30_000, 60_000, 120_000, 241_000, 260_000).map { fix(it, mock = true) }, null)
        assertEquals(
            listOf(
                IntegrityEvent(0, 0, IntegrityType.MOCK_FIX, demo = true),
                IntegrityEvent(0, 241_000, IntegrityType.MOCK_FIX, demo = true),
            ),
            events,
        )
    }

    @Test
    fun slowGpsMockFixesAreOneEpisode() {
        val events = Monitor().feed(listOf(0L, 61_000, 122_000).map { fix(it, mock = true) }, null)
        assertEquals(listOf(IntegrityEvent(0, 0, IntegrityType.MOCK_FIX)), events)
    }

    @Test
    fun teleportNeedsAccuracyDistanceSpeedAndNoGap() {
        val jump = Monitor().feed(listOf(fix(0, lat = 13.0, lon = 80.0), fix(10_000, lat = 13.05, lon = 80.0)), null)
        assertEquals(listOf(IntegrityEvent(0, 10_000, IntegrityType.TELEPORT)), jump)

        val blurry = Monitor().feed(listOf(fix(0, acc = 60f, lat = 13.0, lon = 80.0), fix(10_000, lat = 13.05, lon = 80.0)), null)
        assertEquals(emptyList<IntegrityEvent>(), blurry)

        val afterGap = Monitor().feed(listOf(fix(0, lat = 13.0, lon = 80.0), fix(301_000, lat = 13.5, lon = 80.0)), null)
        assertEquals(emptyList<IntegrityEvent>(), afterGap)

        val riding = Monitor().feed(listOf(fix(0, lat = 13.0, lon = 80.0), fix(10_000, lat = 13.001, lon = 80.0)), null)
        assertEquals(emptyList<IntegrityEvent>(), riding)

        val noCoordinates = Monitor().feed(listOf(fix(0), fix(10_000)), null)
        assertEquals(emptyList<IntegrityEvent>(), noCoordinates)
    }

    @Test
    fun movingWhileModelSaysStill() {
        val monitor = Monitor()
        val events = monitor.feed(listOf(fix(0, kmh = 20f), fix(60_000, kmh = 20f), fix(150_000, kmh = 20f)), Motion.STATIONARY) +
            monitor.onFix(fix(200_000, kmh = 20f), Motion.VEHICLE)
        assertEquals(listOf(IntegrityEvent(0, 0, IntegrityType.MOTION_MISMATCH, minutes = 3)), events)
    }

    @Test
    fun shortMismatchIsIgnored() {
        val monitor = Monitor()
        val events = monitor.feed(listOf(fix(0, kmh = 20f), fix(60_000, kmh = 20f)), Motion.WALKING) +
            monitor.onFix(fix(110_000, kmh = 3f), Motion.WALKING)
        assertEquals(emptyList<IntegrityEvent>(), events)
    }

    @Test
    fun stillVehicleClosedByFlush() {
        val monitor = Monitor(demo = true)
        val stuck = monitor.feed((0..36).map { fix(it * 10_000L, kmh = 1f) }, Motion.VEHICLE)
        assertEquals(emptyList<IntegrityEvent>(), stuck)
        assertEquals(listOf(IntegrityEvent(0, 0, IntegrityType.MOTION_MISMATCH, minutes = 6, demo = true)), monitor.flush(375_000))
        assertEquals(emptyList<IntegrityEvent>(), monitor.flush(500_000))
    }

    @Test
    fun stillVehicleNeedsGoodAccuracy() {
        val monitor = Monitor()
        monitor.feed((0..36).map { fix(it * 10_000L, kmh = 1f, acc = 30f) }, Motion.VEHICLE)
        assertEquals(emptyList<IntegrityEvent>(), monitor.flush(375_000))
    }

    @Test
    fun fixGapDoesNotStretchMismatch() {
        val monitor = Monitor()
        assertEquals(emptyList<IntegrityEvent>(), monitor.onFix(fix(0, kmh = 1f), Motion.VEHICLE))
        assertEquals(emptyList<IntegrityEvent>(), monitor.flush(40 * 60_000L))
    }
}
