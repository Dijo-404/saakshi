package saakshi.rider.earnings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test
    fun parsesRupeeTextToPaise() {
        assertEquals(25_000L, paise("250"))
        assertEquals(124_050L, paise("1240.50"))
        assertEquals(124_050L, paise(" ₹1,240.5 "))
        assertEquals(5L, paise("0.05"))
        assertEquals(MAX_PAISE, paise("50000"))
    }

    @Test
    fun rejectsBadAmounts() {
        listOf("", "0", "0.00", "50000.01", "12.345", "-5", "1e3", "abc", "1.2.3", ".5").forEach {
            assertNull(it, paise(it))
        }
    }

    @Test
    fun formatsWithIndianGrouping() {
        assertEquals("₹0", rupees(0))
        assertEquals("₹999", rupees(99_900))
        assertEquals("₹1,240.50", rupees(124_050))
        assertEquals("₹12,34,567.05", rupees(123_456_705))
        assertEquals("-₹45", rupees(-4_500))
        assertEquals("₹42", rupees(4_200))
        assertEquals("₹5,400", rupees(540_000))
        assertEquals("₹1,00,000.05", rupees(10_000_005))
        assertEquals("₹12,34,56,789", rupees(12_345_678_900))
    }
}
