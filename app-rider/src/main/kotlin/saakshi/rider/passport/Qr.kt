package saakshi.rider.passport

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

fun level(text: String): ErrorCorrectionLevel = if (text.length > 1_200) ErrorCorrectionLevel.L else ErrorCorrectionLevel.M

fun qr(text: String): Bitmap? {
    val matrix = try {
        QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.ERROR_CORRECTION to level(text), EncodeHintType.MARGIN to 2))
    } catch (e: WriterException) {
        return null
    }
    val pixels = IntArray(matrix.width * matrix.height) { if (matrix[it % matrix.width, it / matrix.width]) Color.BLACK else Color.WHITE }
    return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
}
