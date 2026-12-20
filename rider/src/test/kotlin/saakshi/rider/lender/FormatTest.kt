package saakshi.rider.lender

import org.junit.Assert.assertTrue
import org.junit.Test

class FormatTest {
    @Test
    fun istDateUsesIndianTime() {
        val date = istDate(1797483600000)
        assertTrue(date, date.startsWith("17 ") && date.endsWith(" 2026"))
    }
}
