package saakshi.shared.shift

import org.junit.Assert.assertEquals
import org.junit.Test

class ResamplerTest {
    private fun s(t: Long, v: Float) = Sample(t, v, 0f, 0f, 0f, 0f, v)

    @Test
    fun fiftyHzToUniformTwentyFive() {
        val r = Resampler()
        val out = (0 until 50).flatMap { r.push(s(1_000 + it * 20L, it.toFloat())) }
        assertEquals((0 until 25).map { 1_000 + it * 40L }, out.map { it.t })
        assertEquals((0 until 25).map { it * 2f }, out.map { it.ax })
    }

    @Test
    fun interpolatesBetweenJitteredSamples() {
        val r = Resampler()
        r.push(s(0, 0f))
        val out = r.push(s(100, 10f))
        assertEquals(listOf(40L, 80L), out.map { it.t })
        assertEquals(4f, out[0].ax, 1e-6f)
        assertEquals(8f, out[1].gz, 1e-6f)
    }

    @Test
    fun dropsDuplicatesAndRestartsAfterGap() {
        val r = Resampler()
        r.push(s(0, 0f))
        assertEquals(emptyList<Sample>(), r.push(s(0, 5f)))
        assertEquals(listOf(5_000L), r.push(s(5_000, 1f)).map { it.t })
        assertEquals(listOf(5_040L), r.push(s(5_050, 1f)).map { it.t })
    }
}
