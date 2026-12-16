package saakshi.rider.voice

import org.junit.Assert.assertEquals
import org.junit.Test
import saakshi.rider.data.Inputs
import saakshi.shared.model.IntegrityEvent
import saakshi.shared.model.IntegrityType
import saakshi.shared.model.Payout
import saakshi.shared.model.PayoutKind
import saakshi.shared.model.Segment
import saakshi.shared.model.SegmentKind
import saakshi.shared.scoring.Refusal
import saakshi.shared.time.Ist
import saakshi.shared.voice.Intent
import java.time.LocalDateTime

class AnswersTest {
    private fun ist(month: Int, day: Int, hour: Int, minute: Int = 0) =
        LocalDateTime.of(2026, month, day, hour, minute).atZone(Ist.ZONE).toInstant().toEpochMilli()

    private val now = ist(12, 16, 10)

    private fun pay(id: Long, time: Long, paise: Long, kind: PayoutKind = PayoutKind.PAYOUT, demo: Boolean = false) =
        Payout(id, time, paise, kind, "com.quickbite.partner", demo)

    private fun inputs(
        segments: List<Segment> = emptyList(),
        payouts: List<Payout> = emptyList(),
        integrity: List<IntegrityEvent> = emptyList(),
    ) = Inputs(segments, payouts, integrity, emptyList())

    private val payouts = listOf(
        pay(1, ist(12, 16, 9), 124_050),
        pay(2, ist(12, 16, 0), 10_000, PayoutKind.TIP, demo = true),
        pay(3, ist(12, 16, 8), 2_000, PayoutKind.DEDUCTION),
        pay(4, ist(12, 15, 23, 59), 50_000, PayoutKind.INCENTIVE),
        pay(5, ist(12, 14, 0), 30_000),
        pay(6, ist(12, 13, 23, 59), 70_000),
        pay(7, ist(12, 1, 0), 5_000),
        pay(8, ist(11, 30, 23, 59), 90_000),
        pay(9, ist(12, 16, 11), 99_900),
    )

    private fun earned(intent: Intent) = Answers.answer(intent, inputs(payouts = payouts), now)

    @Test
    fun todayStartsAtIstMidnightAndSubtractsDeductions() =
        assertEquals(Answer.Earned(Intent.EARNINGS_TODAY, 124_050 + 10_000 - 2_000, demo = true), earned(Intent.EARNINGS_TODAY))

    @Test
    fun weekStartsMondayIst() =
        assertEquals(Answer.Earned(Intent.EARNINGS_WEEK, 132_050 + 50_000 + 30_000, demo = true), earned(Intent.EARNINGS_WEEK))

    @Test
    fun monthStartsOnTheFirstIst() =
        assertEquals(Answer.Earned(Intent.EARNINGS_MONTH, 212_050 + 70_000 + 5_000, demo = true), earned(Intent.EARNINGS_MONTH))

    @Test
    fun hoursCountActiveKindsClippedToWeekAndNow() {
        val segments = listOf(
            Segment(1, ist(12, 13, 23), ist(12, 14, 1), SegmentKind.RIDING),
            Segment(2, ist(12, 15, 9), ist(12, 15, 9, 30), SegmentKind.WAITING, demo = true),
            Segment(3, ist(12, 15, 10), ist(12, 15, 10, 15), SegmentKind.DROP_OFF),
            Segment(4, ist(12, 15, 12), ist(12, 15, 18), SegmentKind.OFF_SHIFT),
            Segment(5, ist(12, 16, 9, 30), ist(12, 16, 11), SegmentKind.RIDING),
            Segment(6, ist(12, 12, 9), ist(12, 12, 18), SegmentKind.RIDING),
        )
        assertEquals(Answer.Worked(60L + 30 + 15 + 30, demo = true), Answers.answer(Intent.HOURS_WEEK, inputs(segments = segments), now))
    }

    @Test
    fun passportNeedsHistory() =
        assertEquals(Answer.Passport(Refusal.NO_HISTORY), Answers.answer(Intent.PASSPORT_STATUS, inputs(), now))

    @Test
    fun passportReadyWithHistory() {
        val segments = listOf(Segment(1, ist(12, 15, 9), ist(12, 15, 11), SegmentKind.RIDING))
        assertEquals(Answer.Passport(null), Answers.answer(Intent.PASSPORT_STATUS, inputs(segments, payouts), now))
    }

    @Test
    fun passportRefusesAfterRecentMockLocation() {
        val segments = listOf(Segment(1, ist(12, 15, 9), ist(12, 15, 11), SegmentKind.RIDING))
        val mock = listOf(IntegrityEvent(1, ist(12, 16, 9), IntegrityType.MOCK_FIX))
        assertEquals(
            Answer.Passport(Refusal.MOCK_LOCATION_RECENT),
            Answers.answer(Intent.PASSPORT_STATUS, inputs(segments, payouts, mock), now),
        )
    }

    @Test
    fun demoPayoutsAreFlagged() {
        val demo = Answers.answer(Intent.EARNINGS_TODAY, inputs(payouts = listOf(pay(99, now - 60_000, 5_000, demo = true))), now)
        assertEquals(Answer.Earned(Intent.EARNINGS_TODAY, 5_000, demo = true), demo)
    }
}
