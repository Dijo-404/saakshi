package saakshi.shared.shift

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.shared.shift.Motion.STATIONARY
import saakshi.shared.shift.Motion.VEHICLE
import saakshi.shared.shift.Motion.WALKING

class SmootherTest {
    private fun window(i: Int) = Window(i * 2_500L, i * 2_500L + 5_000, emptyArray(), null)

    private fun run(smoother: Smoother, motions: List<Motion>): List<Span> =
        motions.flatMapIndexed { i, m -> smoother.push(window(i), m) }

    @Test
    fun steadyMotionStaysOpen() {
        val smoother = Smoother()
        assertNull(smoother.open())
        assertEquals(emptyList<Span>(), run(smoother, List(20) { VEHICLE }))
        assertEquals(Span(0, 52_500, VEHICLE), smoother.open())
        assertEquals(listOf(Span(0, 52_500, VEHICLE)), smoother.flush())
        assertNull(smoother.open())
    }

    @Test
    fun singleWindowIsVotedOut() {
        val smoother = Smoother()
        val motions = List(10) { VEHICLE } + WALKING + List(10) { VEHICLE }
        assertEquals(emptyList<Span>(), run(smoother, motions))
        assertEquals(listOf(Span(0, 55_000, VEHICLE)), smoother.flush())
    }

    @Test
    fun runShorterThanMinimumIsAbsorbed() {
        val smoother = Smoother()
        val motions = List(20) { VEHICLE } + List(8) { WALKING } + List(20) { VEHICLE }
        assertEquals(emptyList<Span>(), run(smoother, motions))
        assertEquals(listOf(Span(0, 122_500, VEHICLE)), smoother.flush())
    }

    @Test
    fun longChangeClosesSpan() {
        val smoother = Smoother()
        val closed = run(smoother, List(30) { VEHICLE } + List(30) { STATIONARY })
        assertEquals(1, closed.size)
        val riding = closed.single()
        assertEquals(VEHICLE, riding.motion)
        assertEquals(0L, riding.start)
        val rest = smoother.flush().single()
        assertEquals(STATIONARY, rest.motion)
        assertEquals(riding.end, rest.start)
        assertEquals(152_500L, rest.end)
        assertTrue(rest.end - rest.start >= 30_000)
    }
}
