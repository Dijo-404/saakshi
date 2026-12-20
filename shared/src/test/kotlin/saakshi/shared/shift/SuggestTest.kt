package saakshi.shared.shift

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.shared.shift.Suggest.COOLDOWN_MS

class SuggestTest {
    private val t = 1_800_000_000_000L

    private fun now(enabled: Boolean = true, canRide: Boolean = true, running: Boolean = false, last: Long = 0L) =
        Suggest.now(enabled, canRide, running, last, t)

    @Test
    fun firstSuggestionPasses() = assertTrue(now())

    @Test
    fun settingOffBlocks() = assertFalse(now(enabled = false))

    @Test
    fun lenderRoleBlocks() = assertFalse(now(canRide = false))

    @Test
    fun runningShiftBlocks() = assertFalse(now(running = true))

    @Test
    fun cooldownBlocksUntilItEnds() {
        assertFalse(now(last = t))
        assertFalse(now(last = t - COOLDOWN_MS + 1))
        assertTrue(now(last = t - COOLDOWN_MS))
    }

    @Test
    fun clockSetBackwardsDoesNotMute() = assertTrue(now(last = t + 60_000))
}
