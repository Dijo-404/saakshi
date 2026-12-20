package saakshi.rider.lender

import saakshi.rider.R
import saakshi.rider.earnings.rupees
import saakshi.shared.scoring.Bounds
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

fun km(metres: Long): String = "${metres / 1000}.${metres % 1000 / 100}"

fun range(b: Bounds, str: (Int, Array<out Any>) -> String): String {
    val (min, max) = b
    return when {
        min == null -> str(R.string.payload_band_below, arrayOf(rupees(max ?: 0)))
        max == null -> str(R.string.payload_band_above, arrayOf(rupees(min)))
        else -> str(R.string.payload_band_range, arrayOf(rupees(min), rupees(max)))
    }
}

fun money(exact: Long?, band: Bounds?, str: (Int, Array<out Any>) -> String): String =
    band?.let { range(it, str) } ?: rupees(exact ?: 0)

fun istDate(epochMs: Long): String = ist("d MMM yyyy", epochMs)

fun istTime(epochMs: Long): String = ist("d MMM yyyy, HH:mm 'IST'", epochMs)

fun ist(pattern: String, epochMs: Long): String =
    DateTimeFormatter.ofPattern(pattern).withZone(ZoneId.of("Asia/Kolkata")).format(Instant.ofEpochMilli(epochMs))
