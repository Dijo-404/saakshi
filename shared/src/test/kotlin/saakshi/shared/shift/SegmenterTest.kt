package saakshi.shared.shift

import org.junit.Assert.assertEquals
import org.junit.Test
import saakshi.shared.model.SegmentKind
import saakshi.shared.model.SegmentKind.AT_JOB
import saakshi.shared.model.SegmentKind.DROP_OFF
import saakshi.shared.model.SegmentKind.OFF_SHIFT
import saakshi.shared.model.SegmentKind.RIDING
import saakshi.shared.model.SegmentKind.WAITING
import saakshi.shared.shift.Motion.STATIONARY
import saakshi.shared.shift.Motion.VEHICLE
import saakshi.shared.shift.Motion.WALKING

class SegmenterTest {
    private val min = 60_000L

    private fun spans(vararg parts: Triple<Motion, Int, Int?>): List<Span> {
        var t = 0L
        return parts.map { (motion, minutes, kmh) ->
            Span(t, t + minutes * min, motion, speedKmh = kmh).also { t = it.end }
        }
    }

    private fun kinds(spans: List<Span>, open: Boolean = false): List<SegmentKind> =
        Segmenter.label(spans, open).map { it.kind }

    private fun v(minutes: Int, kmh: Int? = 25) = Triple(VEHICLE, minutes, kmh)
    private fun w(minutes: Int) = Triple(WALKING, minutes, null)
    private fun s(minutes: Int) = Triple(STATIONARY, minutes, null)

    @Test
    fun vehicleRules() {
        assertEquals(listOf(RIDING, OFF_SHIFT, RIDING, RIDING, OFF_SHIFT), kinds(spans(v(20), s(50), v(30, null), v(10, 5), v(11, 5))))
    }

    @Test
    fun dropOffNearRiding() {
        assertEquals(listOf(RIDING, DROP_OFF, RIDING), kinds(spans(v(20), w(5), v(20))))
        assertEquals(listOf(RIDING, OFF_SHIFT, RIDING), kinds(spans(v(20), w(16), v(20))))
        assertEquals(listOf(OFF_SHIFT, DROP_OFF, RIDING), kinds(spans(s(60), w(10), v(20))))
        assertEquals(listOf(RIDING, OFF_SHIFT, OFF_SHIFT), kinds(spans(v(20), s(4), w(10))))
        assertEquals(listOf(RIDING, WAITING, DROP_OFF, RIDING), kinds(spans(v(20), s(3), w(10), v(20))))
    }

    @Test
    fun waitingBetweenRides() {
        assertEquals(listOf(RIDING, WAITING, RIDING), kinds(spans(v(20), s(45), v(20))))
        assertEquals(listOf(RIDING, OFF_SHIFT, RIDING), kinds(spans(v(20), s(46), v(20))))
        assertEquals(listOf(RIDING, OFF_SHIFT, OFF_SHIFT, RIDING), kinds(spans(v(20), w(46), s(10), v(20))))
        assertEquals(listOf(RIDING, WAITING, OFF_SHIFT, RIDING), kinds(spans(v(20), s(10), w(20), v(20))))
    }

    @Test
    fun trailingStationaryIsProvisionalOnlyWhileOpen() {
        val ride = spans(v(20), s(20))
        assertEquals(listOf(RIDING to false, OFF_SHIFT to false), Segmenter.label(ride, open = false).map { it.kind to it.provisional })
        assertEquals(listOf(RIDING to false, WAITING to true), Segmenter.label(ride, open = true).map { it.kind to it.provisional })
        assertEquals(listOf(RIDING to false, OFF_SHIFT to false), Segmenter.label(spans(v(20), s(46)), open = true).map { it.kind to it.provisional })
        assertEquals(listOf(OFF_SHIFT to false), Segmenter.label(spans(s(10)), open = true).map { it.kind to it.provisional })
    }

    @Test
    fun stillTimeCountsForVisitsAndOnlineWork() {
        // A 2 h job at a home, and an online worker at a desk with no ride at all.
        assertEquals(listOf(RIDING, AT_JOB, RIDING), Segmenter.label(spans(v(20), s(120), v(20)), open = false, stillIsWork = true).map { it.kind })
        assertEquals(listOf(AT_JOB to false), Segmenter.label(spans(s(90)), open = false, stillIsWork = true).map { it.kind to it.provisional })
        assertEquals(listOf(AT_JOB to false, AT_JOB to true), Segmenter.label(spans(w(5), s(90)), open = true, stillIsWork = true).map { it.kind to it.provisional })
        assertEquals(listOf(OFF_SHIFT), kinds(spans(s(90))))
    }

    @Test
    fun onePiecePerSpan() {
        val input = spans(v(20), w(2), s(5), v(10))
        assertEquals(input, Segmenter.label(input, open = false).map { it.span })
    }
}
