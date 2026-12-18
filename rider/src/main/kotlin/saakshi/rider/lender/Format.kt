package saakshi.rider.lender

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

fun rupees(paise: Long): String {
    val sign = if (paise < 0) "-" else ""
    val abs = Math.abs(paise)
    val whole = (abs / 100).toString()
    val grouped = if (whole.length <= 3) whole else {
        val head = whole.dropLast(3)
        head.reversed().chunked(2).joinToString(",").reversed() + "," + whole.takeLast(3)
    }
    val fraction = abs % 100
    return sign + "₹" + grouped + if (fraction == 0L) "" else "." + fraction.toString().padStart(2, '0')
}

fun istDate(epochMs: Long): String = ist("d MMM yyyy", epochMs)

fun istTime(epochMs: Long): String = ist("d MMM yyyy, HH:mm 'IST'", epochMs)

fun ist(pattern: String, epochMs: Long): String =
    DateTimeFormatter.ofPattern(pattern).withZone(ZoneId.of("Asia/Kolkata")).format(Instant.ofEpochMilli(epochMs))
