package saakshi.rider.passport

import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class QrTest {
    @Test
    fun dropsToLevelLAbove1200Chars() {
        assertEquals(ErrorCorrectionLevel.M, level("x".repeat(1_200)))
        assertEquals(ErrorCorrectionLevel.L, level("x".repeat(1_201)))
    }
}
