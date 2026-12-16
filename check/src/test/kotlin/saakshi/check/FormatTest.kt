package saakshi.check

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatTest {
    @Test
    fun rupeesUsesIndianGroupingAndKeepsPaise() {
        assertEquals("₹0", rupees(0))
        assertEquals("₹42", rupees(4200))
        assertEquals("₹1,240.50", rupees(124050))
        assertEquals("₹5,400", rupees(540000))
        assertEquals("₹1,00,000.05", rupees(10000005))
        assertEquals("₹12,34,56,789", rupees(123456789_00))
        assertEquals("-₹75", rupees(-7500))
    }

    @Test
    fun istDateUsesIndianTime() {
        val date = istDate(1797483600000)
        assertTrue(date, date.startsWith("17 ") && date.endsWith(" 2026"))
    }

    @Test
    fun pinsAcceptCommasColonsAndEmpty() {
        assertEquals(0, pins("").size)
        assertEquals(0, pins(" , ").size)
        val two = pins("0A:ff:10, 0102")
        assertArrayEquals(byteArrayOf(0x0a, 0xff.toByte(), 0x10), two[0])
        assertArrayEquals(byteArrayOf(1, 2), two[1])
    }
}
