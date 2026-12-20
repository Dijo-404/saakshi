package saakshi.rider.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class DepthTest {
    private val half = Vec(0.7f, 1f, 0.1f)

    @Test
    fun frontFacesCameraAtRest() {
        val s = slab(half, 0f, 0f)
        assertEquals(setOf(face(2, false)), s.faces)
        assertEquals(12, s.edges.size)
        assertEquals(4, s.edges.count { it.seen })
    }

    @Test
    fun halfTurnShowsTheBack() {
        val s = slab(half, PI.toFloat(), 0f)
        assertTrue(face(2, true) in s.faces)
        assertFalse(face(2, false) in s.faces)
    }

    @Test
    fun turnedAndTippedShowsThreeFaces() {
        val s = slab(half, 0.6f, -0.3f)
        assertEquals(3, s.faces.size)
        assertEquals(9, s.edges.count { it.seen })
    }
}
