package saakshi.rider.earnings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GemmaTest {
    @Test
    fun unloadsOnlyAfterTwoIdleMinutes() {
        assertFalse(idle(lastUse = 1_000, now = 1_000 + IDLE_MS - 1))
        assertTrue(idle(lastUse = 1_000, now = 1_000 + IDLE_MS))
    }

    @Test
    fun acceleratorOrder() {
        assertEquals(listOf(Accel.NPU, Accel.GPU, Accel.CPU), order(forceCpu = false))
        assertEquals(listOf(Accel.CPU), order(forceCpu = true))
        assertEquals(listOf(Accel.NPU, Accel.CPU), order(forceCpu = false, broken = setOf(Accel.GPU)))
        assertEquals(listOf(Accel.CPU), order(forceCpu = false, broken = setOf(Accel.NPU, Accel.GPU, Accel.CPU)))
    }

    @Test
    fun estimatesTokensPerSecond() {
        assertEquals(8, tokensPerSec("""{"kind":"PAYOUT","amount":"36"}""", 900))
        assertEquals(1000, tokensPerSec("abcd", 0))
    }
}
