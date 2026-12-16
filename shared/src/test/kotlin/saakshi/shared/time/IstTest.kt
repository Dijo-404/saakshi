package saakshi.shared.time

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class IstTest {
    @Test
    fun dateFollowsIstMidnight() {
        assertEquals(LocalDate.of(2026, 12, 15), Ist.date(Instant.parse("2026-12-15T18:29:59Z").toEpochMilli()))
        assertEquals(LocalDate.of(2026, 12, 16), Ist.date(Instant.parse("2026-12-15T18:30:00Z").toEpochMilli()))
    }

    @Test
    fun mondayOfWeek() {
        assertEquals(LocalDate.of(2026, 12, 14), Ist.monday(LocalDate.of(2026, 12, 14)))
        assertEquals(LocalDate.of(2026, 12, 14), Ist.monday(LocalDate.of(2026, 12, 20)))
    }

    @Test
    fun startOfDayIsIstMidnight() {
        assertEquals(Instant.parse("2026-12-15T18:30:00Z").toEpochMilli(), Ist.startOf(LocalDate.of(2026, 12, 16)))
    }
}
