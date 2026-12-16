package saakshi.rider.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvTest {
    @Test
    fun formatsRowWithAndWithoutStats() {
        val r = Reading("llm", 840, "gpu", 12, time = 1_000)
        assertEquals("1000,llm,840,gpu,12,23,31.5,1", Csv.row(r, Sample(23, 315, 1, 0.4f)))
        assertEquals("1000,classifier,3,cnn-npu,,,,", Csv.row(Reading("classifier", 3, "cnn-npu", time = 1_000), null))
        assertEquals(Csv.HEADER.count { it == ',' }, Csv.row(r, null).count { it == ',' })
    }

    @Test
    fun throttlesEachSourceToOneRowPerSecond() {
        val t = Throttle(1_000)
        assertTrue(t.pass("classifier", 0))
        assertFalse(t.pass("classifier", 999))
        assertTrue(t.pass("llm", 500))
        assertTrue(t.pass("classifier", 1_000))
        assertFalse(t.pass("classifier", 1_500))
    }
}
