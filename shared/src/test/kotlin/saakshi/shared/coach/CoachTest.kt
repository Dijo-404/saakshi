package saakshi.shared.coach

import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals
import saakshi.shared.model.IntegrityEvent
import saakshi.shared.model.IntegrityType
import saakshi.shared.scoring.Band
import saakshi.shared.scoring.IntegrityCounts
import saakshi.shared.scoring.Refusal
import saakshi.shared.scoring.Score
import saakshi.shared.scoring.Summary

class CoachTest {
    private val asOf = 1_800_000_000_000L
    private val hour = 3_600_000L

    private fun score(
        weeks: Int = 13,
        cv: Int = 100,
        band: Band = Band.A,
        unwitnessed: Int = 0,
        teleports: Int = 0,
        mismatch: Int = 0,
    ) = Score(
        from = LocalDate.of(2026, 9, 21),
        to = LocalDate.of(2026, 12, 20),
        weeks = emptyList(),
        summary = Summary(weeks, 500_000, 1200, 60, 25_000, cv, band, unwitnessed),
        integrity = IntegrityCounts(0, teleports, mismatch),
        demo = false,
        integrityIds = emptyList(),
    )

    private fun tips(
        score: Score,
        refusals: List<Refusal> = emptyList(),
        integrity: List<IntegrityEvent> = emptyList(),
        pending: Int = 0,
    ) = Coach.tips(score, refusals, integrity, pending, asOf)

    @Test fun readyWhenNothingToImprove() =
        assertEquals(listOf(Tip(TipCode.READY)), tips(score()))

    @Test fun fewWeeksAsksForBand() =
        assertEquals(listOf(Tip(TipCode.WEEKS_TO_BAND, listOf(3))), tips(score(weeks = 1, band = Band.INSUFFICIENT, cv = 0)))

    @Test fun noHistoryAsksForFourWeeks() =
        assertEquals(
            listOf(Tip(TipCode.WEEKS_TO_BAND, listOf(4))),
            tips(score(weeks = 0, band = Band.INSUFFICIENT, cv = 1000), listOf(Refusal.NO_HISTORY)),
        )

    @Test fun partialHistoryAsksForFull() =
        assertEquals(listOf(Tip(TipCode.WEEKS_TO_FULL, listOf(3))), tips(score(weeks = 10)))

    @Test fun unwitnessedWeeks() =
        assertEquals(listOf(Tip(TipCode.KEEP_TRACKING, listOf(2))), tips(score(unwitnessed = 2)))

    @Test fun bandBTowardsA() =
        assertEquals(listOf(Tip(TipCode.STEADY_TO_A, listOf(32, 25))), tips(score(cv = 312, band = Band.B)))

    @Test fun bandCTowardsBRoundsUp() =
        assertEquals(listOf(Tip(TipCode.STEADY_TO_B, listOf(51, 50))), tips(score(cv = 501, band = Band.C)))

    @Test fun pendingEntries() =
        assertEquals(listOf(Tip(TipCode.CONFIRM_PENDING, listOf(2))), tips(score(), pending = 2))

    @Test fun teleportsOrMismatchAskForGps() {
        assertEquals(listOf(Tip(TipCode.KEEP_GPS, listOf(1, 0))), tips(score(teleports = 1)))
        assertEquals(listOf(Tip(TipCode.KEEP_GPS, listOf(0, 12))), tips(score(mismatch = 12)))
    }

    @Test fun mockWaitCountsHoursLeft() {
        val mock = listOf(
            IntegrityEvent(1, asOf - 5 * hour - 1, IntegrityType.MOCK_FIX),
            IntegrityEvent(2, asOf - hour, IntegrityType.MOCK_FIX, demo = true),
        )
        assertEquals(listOf(Tip(TipCode.MOCK_WAIT, listOf(19))), tips(score(), listOf(Refusal.MOCK_LOCATION_RECENT), mock))
    }

    @Test fun mockWaitIgnoredWithoutRefusal() {
        val old = listOf(IntegrityEvent(1, asOf - 30 * hour, IntegrityType.MOCK_FIX))
        assertEquals(listOf(Tip(TipCode.READY)), tips(score(), integrity = old))
    }

    @Test fun orderedAndCappedAtThree() {
        val all = tips(
            score(weeks = 6, cv = 620, band = Band.C, unwitnessed = 1, teleports = 2),
            listOf(Refusal.MOCK_LOCATION_RECENT, Refusal.PENDING_ENTRIES),
            listOf(IntegrityEvent(1, asOf - hour, IntegrityType.MOCK_FIX)),
            pending = 4,
        )
        assertEquals(
            listOf(
                Tip(TipCode.MOCK_WAIT, listOf(23)),
                Tip(TipCode.CONFIRM_PENDING, listOf(4)),
                Tip(TipCode.KEEP_GPS, listOf(2, 0)),
            ),
            all,
        )
    }

    @Test fun orderAfterBlockers() {
        val codes = tips(score(weeks = 6, cv = 620, band = Band.C, unwitnessed = 1)).map { it.code }
        assertEquals(listOf(TipCode.KEEP_TRACKING, TipCode.STEADY_TO_B, TipCode.WEEKS_TO_FULL), codes)
    }
}
