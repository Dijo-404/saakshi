package saakshi.shared.loan

import org.junit.Assert.assertEquals
import org.junit.Test
import saakshi.shared.scoring.Band

class AffordTest {
    private fun g(
        weekly: Long = 500_000,
        band: Band = Band.A,
        weeks: Int = 13,
        unwitnessed: Int = 0,
        months: Int = 12,
        bps: Int = 2400,
    ) = Afford.guide(weekly, band, weeks, unwitnessed, months, bps)

    @Test fun bandA() = assertEquals(Guide.Ok(2_166_666, 400, 866_666, 9_165_200), g())

    @Test fun bandB() = assertEquals(Guide.Ok(2_166_666, 300, 649_999, 3_640_900), g(band = Band.B, months = 6))

    @Test fun bandC() = assertEquals(200, (g(band = Band.C) as Guide.Ok).sharePermille)

    @Test fun insufficient() = assertEquals(Guide.None(NoGuide.FEW_WEEKS), g(band = Band.INSUFFICIENT, weeks = 3))

    @Test fun fewWeeksEvenIfBandSaysOtherwise() = assertEquals(Guide.None(NoGuide.FEW_WEEKS), g(weeks = 0))

    @Test fun zeroIncome() = assertEquals(Guide.None(NoGuide.NO_INCOME), g(weekly = 0))

    @Test fun negativeIncome() = assertEquals(Guide.None(NoGuide.NO_INCOME), g(weekly = -1))

    @Test fun absurdIncome() = assertEquals(Guide.None(NoGuide.TOO_LARGE), g(weekly = Afford.MAX_WEEKLY_PAISE + 1))

    @Test fun unwitnessedScalesShare() {
        val ok = g(unwitnessed = 3) as Guide.Ok
        assertEquals(307, ok.sharePermille)
        assertEquals(665_166, ok.maxEmiPaise)
    }

    @Test fun unwitnessedClamped() = assertEquals(Guide.None(NoGuide.ALL_UNWITNESSED), g(weeks = 5, unwitnessed = 9))

    @Test fun rateZero() = assertEquals(10_399_900, (g(bps = 0) as Guide.Ok).principalPaise)

    @Test fun longerTenure() = assertEquals(17_359_600, Afford.principal(866_666, 24, 1800))

    @Test fun roundsDownToRupees() = assertEquals(0, Afford.principal(100, 1, 1200))

    @Test(expected = IllegalArgumentException::class)
    fun badTenure() { g(months = 0) }

    @Test(expected = IllegalArgumentException::class)
    fun badRate() { g(bps = -1) }
}
