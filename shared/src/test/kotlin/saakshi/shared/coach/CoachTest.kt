package saakshi.shared.coach

import org.junit.Assert.assertEquals
import org.junit.Test
import saakshi.shared.model.IntegrityEvent
import saakshi.shared.model.IntegrityType
import saakshi.shared.scoring.Band
import saakshi.shared.scoring.IntegrityCounts
import saakshi.shared.scoring.Refusal
import saakshi.shared.scoring.Score
import saakshi.shared.scoring.Summary
import saakshi.shared.scoring.Week
import saakshi.shared.time.Ist
import java.time.LocalDate

class CoachTest {
    private val asOf = 1_800_000_000_000L
    private val hour = 3_600_000L
    private val from = LocalDate.of(2026, 9, 21)

    /** [pattern]: one char per period week, oldest first, the last is the current week; '1' = tracked shifts. */
    private fun score(
        pattern: String = "1".repeat(13),
        earn: Long = 500_000,
        cv: Int = 100,
        band: Band = Band.A,
        unwitnessed: Int = 0,
        teleports: Int = 0,
        mismatch: Int = 0,
    ): Score {
        val weeks = pattern.mapIndexed { i, c ->
            Week(from.plusWeeks(i.toLong()), if (c == '1') 600 else 0, 0, 0, if (c == '1') earn else 0, false, emptyList(), emptyList())
        }
        return Score(
            from = from,
            to = from.plusWeeks(pattern.length - 1L),
            weeks = weeks,
            summary = Summary(pattern.count { it == '1' }, earn, 1200, 60, 25_000, cv, band, unwitnessed),
            integrity = IntegrityCounts(0, teleports, mismatch),
            demo = false,
            integrityIds = emptyList(),
        )
    }

    private fun tips(
        score: Score,
        refusals: List<Refusal> = emptyList(),
        integrity: List<IntegrityEvent> = emptyList(),
        pending: Int = 0,
    ) = Coach.tips(score, refusals, integrity, pending, asOf)

    @Test fun readyWhenNothingToImprove() =
        assertEquals(listOf(Tip(TipCode.READY)), tips(score()))

    @Test fun fewWeeksAsksForBand() =
        assertEquals(listOf(Tip(TipCode.WEEKS_TO_BAND, listOf(3))), tips(score("1", band = Band.INSUFFICIENT, cv = 0)))

    @Test fun oldWeeksLeavingTheWindowCountAgain() {
        // Two covered weeks at the start of a full window drop out while the rider works; 4 more needed, not 2.
        assertEquals(listOf(Tip(TipCode.WEEKS_TO_BAND, listOf(4))), tips(score("1100000000000", band = Band.INSUFFICIENT, cv = 0)))
        assertEquals(listOf(Tip(TipCode.WEEKS_TO_BAND, listOf(1))), tips(score("1110", band = Band.INSUFFICIENT, cv = 0)))
    }

    @Test fun noHistoryAsksForFourWeeks() =
        assertEquals(
            listOf(Tip(TipCode.WEEKS_TO_BAND, listOf(4))),
            tips(score("0", band = Band.INSUFFICIENT, cv = 1000), listOf(Refusal.NO_HISTORY)),
        )

    @Test fun partialHistoryAsksForFull() =
        assertEquals(listOf(Tip(TipCode.READY), Tip(TipCode.WEEKS_TO_FULL, listOf(3))), tips(score("1".repeat(10))))

    @Test fun gapCountsUntilItLeavesTheWindow() {
        // 12 of 13 covered, the gap two weeks ago: only after 11 more weeks are all 13 covered.
        assertEquals(listOf(Tip(TipCode.READY), Tip(TipCode.WEEKS_TO_FULL, listOf(11))), tips(score("1111111111011")))
        assertEquals(listOf(Tip(TipCode.READY), Tip(TipCode.WEEKS_TO_FULL, listOf(2))), tips(score("1011111111111")))
    }

    @Test fun weeksUntilEdges() {
        assertEquals(0, Coach.weeksUntil(score().weeks, 13))
        assertEquals(1, Coach.weeksUntil(score("1111111111110").weeks, 13))
        assertEquals(4, Coach.weeksUntil(emptyList(), 4))
    }

    @Test fun unwitnessedWeeks() =
        assertEquals(listOf(Tip(TipCode.KEEP_TRACKING, listOf(2))), tips(score(unwitnessed = 2)))

    @Test fun bandBTowardsA() =
        assertEquals(listOf(Tip(TipCode.READY), Tip(TipCode.STEADY_TO_A, listOf(32, 25))), tips(score(cv = 312, band = Band.B)))

    @Test fun bandCTowardsBRoundsUp() =
        assertEquals(listOf(Tip(TipCode.STEADY_TO_B, listOf(51, 50))), tips(score(cv = 501, band = Band.C)))

    @Test fun noIncomeReplacesVariation() {
        assertEquals(listOf(Tip(TipCode.NO_INCOME)), tips(score(earn = 0, cv = 1000, band = Band.C)))
        assertEquals(listOf(Tip(TipCode.NO_INCOME)), tips(score(earn = -100, cv = 1000, band = Band.C)))
    }

    @Test fun pendingEntries() =
        assertEquals(listOf(Tip(TipCode.CONFIRM_PENDING, listOf(2))), tips(score(), pending = 2))

    @Test fun teleportsOrMismatchAskForGps() {
        val events = listOf(IntegrityEvent(1, asOf - hour, IntegrityType.TELEPORT))
        assertEquals(listOf(Tip(TipCode.KEEP_GPS, listOf(1, 0))), tips(score(), integrity = events))
        val mismatch = listOf(IntegrityEvent(2, asOf - hour, IntegrityType.MOTION_MISMATCH, minutes = 12))
        assertEquals(listOf(Tip(TipCode.KEEP_GPS, listOf(0, 12))), tips(score(), integrity = mismatch))
    }

    @Test fun demoOrOutOfPeriodIntegrityIgnored() {
        val events = listOf(
            IntegrityEvent(1, asOf - hour, IntegrityType.TELEPORT, demo = true),
            IntegrityEvent(2, asOf - hour, IntegrityType.MOTION_MISMATCH, minutes = 5, demo = true),
            IntegrityEvent(3, from.minusDays(30).toEpochDay() * 86_400_000L, IntegrityType.TELEPORT),
        )
        assertEquals(listOf(Tip(TipCode.READY)), tips(score(teleports = 2, mismatch = 5), integrity = events))
    }

    @Test fun mockWaitCountsHoursLeft() {
        val mock = listOf(
            IntegrityEvent(1, asOf - 5 * hour - 1, IntegrityType.MOCK_FIX),
            IntegrityEvent(2, asOf - hour, IntegrityType.MOCK_FIX, demo = true),
        )
        assertEquals(listOf(Tip(TipCode.MOCK_WAIT, listOf(19))), tips(score(), listOf(Refusal.MOCK_LOCATION_RECENT), mock))
    }

    @Test fun mockWaitSeesFixesBeforeThePeriod() {
        // A new rider's period starts this week; the gate still blocks on a fix from yesterday.
        val mock = listOf(IntegrityEvent(1, asOf - 20 * hour, IntegrityType.MOCK_FIX))
        val fresh = score().copy(from = Ist.date(asOf))
        assertEquals(Tip(TipCode.MOCK_WAIT, listOf(4)), tips(fresh, listOf(Refusal.MOCK_LOCATION_RECENT), mock).first())
    }

    @Test fun mockWaitIgnoredWithoutRefusal() {
        val old = listOf(IntegrityEvent(1, asOf - 30 * hour, IntegrityType.MOCK_FIX))
        assertEquals(listOf(Tip(TipCode.READY)), tips(score(), integrity = old))
    }

    @Test fun orderedAndCappedAtThree() {
        val all = tips(
            score("1".repeat(6), cv = 620, band = Band.C, unwitnessed = 1),
            listOf(Refusal.MOCK_LOCATION_RECENT, Refusal.PENDING_ENTRIES),
            listOf(IntegrityEvent(1, asOf - hour, IntegrityType.MOCK_FIX), IntegrityEvent(2, asOf - hour, IntegrityType.TELEPORT)),
            pending = 4,
        )
        assertEquals(
            listOf(
                Tip(TipCode.MOCK_WAIT, listOf(23)),
                Tip(TipCode.CONFIRM_PENDING, listOf(4)),
                Tip(TipCode.KEEP_GPS, listOf(1, 0)),
            ),
            all,
        )
    }

    @Test fun orderAfterBlockers() {
        val codes = tips(score("1".repeat(6), cv = 620, band = Band.C, unwitnessed = 1)).map { it.code }
        assertEquals(listOf(TipCode.KEEP_TRACKING, TipCode.STEADY_TO_B, TipCode.WEEKS_TO_FULL), codes)
    }

    @Test fun noIncomeBeforeGps() {
        val codes = tips(
            score("11", earn = 0, cv = 1000, band = Band.INSUFFICIENT),
            integrity = listOf(IntegrityEvent(1, asOf - hour, IntegrityType.TELEPORT)),
        ).map { it.code }
        assertEquals(listOf(TipCode.WEEKS_TO_BAND, TipCode.NO_INCOME, TipCode.KEEP_GPS), codes)
    }

    @Test fun readyLeadsGrowthTipsAndIsCapped() =
        assertEquals(
            listOf(Tip(TipCode.READY), Tip(TipCode.STEADY_TO_A, listOf(32, 25)), Tip(TipCode.WEEKS_TO_FULL, listOf(5))),
            tips(score("1".repeat(8), cv = 312, band = Band.B)),
        )

    @Test fun notReadyWhileAnythingBlocks() {
        val ready = score("1".repeat(8))
        fun codes(t: List<Tip>) = t.map { it.code }
        assertEquals(listOf(TipCode.CONFIRM_PENDING, TipCode.WEEKS_TO_FULL), codes(tips(ready, pending = 1)))
        assertEquals(listOf(TipCode.KEEP_TRACKING, TipCode.WEEKS_TO_FULL), codes(tips(score("1".repeat(8), unwitnessed = 1))))
        val gps = listOf(IntegrityEvent(1, asOf - hour, IntegrityType.TELEPORT))
        assertEquals(listOf(TipCode.KEEP_GPS, TipCode.WEEKS_TO_FULL), codes(tips(ready, integrity = gps)))
        assertEquals(listOf(TipCode.STEADY_TO_B, TipCode.WEEKS_TO_FULL), codes(tips(score("1".repeat(8), cv = 600, band = Band.C))))
        assertEquals(listOf(TipCode.WEEKS_TO_BAND), codes(tips(score("111", band = Band.INSUFFICIENT))))
        // Any gate refusal blocks READY on its own.
        assertEquals(listOf(TipCode.WEEKS_TO_FULL), codes(tips(ready, listOf(Refusal.PENDING_ENTRIES))))
    }
}
