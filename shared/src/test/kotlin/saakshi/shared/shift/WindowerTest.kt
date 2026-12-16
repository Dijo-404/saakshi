package saakshi.shared.shift

import org.junit.Assert.assertEquals
import org.junit.Test

class WindowerTest {
    @Test
    fun sizeStrideAndChannels() {
        val w = Windower()
        val windows = (0 until 125 + 62 * 2).mapNotNull { i ->
            w.push(Sample(i * 40L, 3f, 4f, 0f, 0f, 0f, i.toFloat()), speedMps = i.toFloat())
        }
        assertEquals(3, windows.size)
        assertEquals(listOf(0L, 62 * 40L, 124 * 40L), windows.map { it.start })
        assertEquals(listOf(124 * 40L, 186 * 40L, 248 * 40L), windows.map { it.end })
        val last = windows.last()
        assertEquals(8, last.data.size)
        assertEquals(125, last.data[0].size)
        assertEquals(5f, last.data[6][0], 1e-6f)
        assertEquals(124f, last.data[7][0], 1e-6f)
        assertEquals(248f, last.data[5][124], 1e-6f)
        assertEquals(248f, last.speedMps)
    }
}
