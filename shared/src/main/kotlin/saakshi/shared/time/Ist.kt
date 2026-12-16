package saakshi.shared.time

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

object Ist {
    val ZONE: ZoneId = ZoneId.of("Asia/Kolkata")

    fun date(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZONE).toLocalDate()

    fun monday(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun startOf(date: LocalDate): Long = date.atStartOfDay(ZONE).toInstant().toEpochMilli()
}
