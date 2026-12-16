package saakshi.shared.shift

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

class HeuristicTest {
    private val rnd = Random(1)

    private fun window(speed: Float? = null, sample: (Int) -> Sample): Window {
        val w = Windower()
        return (0 until 125).firstNotNullOf { w.push(sample(it), speed) }
    }

    private fun noise(sigma: Double) = (rnd.nextDouble(-1.0, 1.0) * sigma * 1.7).toFloat()

    private val still = window { Sample(it * 40L, noise(0.05), 9.8f + noise(0.05), noise(0.05), noise(0.02), noise(0.02), noise(0.02)) }
    private val walk = window {
        val step = (3 * sin(2 * PI * 1.9 * it / 25)).toFloat()
        Sample(it * 40L, noise(0.3), 9.8f + step, noise(0.3), 0.8f * sin(it / 4f), noise(0.1), noise(0.1))
    }
    private val ride = window { Sample(it * 40L, noise(0.6), 9.8f + noise(0.6), noise(0.6), noise(0.12), noise(0.12), noise(0.12)) }

    @Test
    fun imuOnly() {
        val h = Heuristic()
        assertEquals(Motion.STATIONARY, h.classify(still))
        assertEquals(Motion.WALKING, h.classify(walk))
        assertEquals(Motion.VEHICLE, h.classify(ride))
    }

    @Test
    fun gnssSpeedMeansVehicle() {
        val h = Heuristic()
        assertEquals(Motion.VEHICLE, h.classify(Window(still.start, still.end, still.data, 6f)))
        assertEquals(Motion.STATIONARY, h.classify(Window(still.start, still.end, still.data, 0.5f)))
    }
}
