package saakshi.shared.time

import java.time.LocalDate
import java.time.ZoneId

object Ist {
    val ZONE: ZoneId = ZoneId.of("Asia/Kolkata")

    fun date(ms: Long): LocalDate = TODO()

    fun monday(date: LocalDate): LocalDate = TODO()

    fun startOf(date: LocalDate): Long = TODO()
}
