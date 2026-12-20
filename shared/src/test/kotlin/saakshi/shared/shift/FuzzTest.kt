package saakshi.shared.shift

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Unordered, overlapping, empty or inverted spans with any speed never make the segmenter throw. */
class FuzzTest {
    private fun time(r: Random) = when (r.nextInt(6)) {
        0 -> Long.MIN_VALUE / 2
        1 -> Long.MAX_VALUE / 2
        else -> r.nextLong(0, 4 * 3_600_000L)
    }

    @Test
    fun randomSpansNeverThrow() {
        val r = Random(5)
        repeat(20_000) {
            val spans = List(r.nextInt(30)) {
                val start = time(r)
                Span(
                    start = start,
                    end = if (r.nextBoolean()) time(r) else start + r.nextLong(3_600_000L),
                    motion = Motion.entries[r.nextInt(Motion.entries.size)],
                    speedKmh = if (r.nextBoolean()) null else r.nextInt(-10, 200),
                )
            }
            val open = r.nextBoolean()
            val pieces = Segmenter.label(spans, open)
            assertEquals(spans, pieces.map { it.span })
            assertTrue(pieces.dropLast(1).none { it.provisional })
        }
    }
}
