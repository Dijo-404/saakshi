package saakshi.shared.loan

import saakshi.shared.scoring.Band
import java.math.BigInteger

enum class NoGuide { NO_INCOME, FEW_WEEKS, ALL_UNWITNESSED, TOO_LARGE }

sealed interface Guide {
    data class Ok(
        val monthlyIncomePaise: Long,
        val sharePermille: Int,
        val maxEmiPaise: Long,
        val principalPaise: Long,
    ) : Guide

    data class None(val reason: NoGuide) : Guide
}

// Lender guide only, never signed: docs/scoring.md "Loan affordability guide".
object Afford {
    const val MAX_WEEKLY_PAISE = 1_000_000_000_000L
    private val MONTHS_RATE = BigInteger.valueOf(120_000) // bps per year -> monthly rate denominator

    fun bandShare(band: Band): Int = when (band) {
        Band.A -> 400
        Band.B -> 300
        Band.C -> 200
        Band.INSUFFICIENT -> 0
    }

    fun guide(
        weeklyIncomePaise: Long,
        band: Band,
        weeksCovered: Int,
        unwitnessedWeeks: Int,
        tenureMonths: Int,
        annualRateBps: Int,
    ): Guide {
        require(tenureMonths in 1..600) { "tenure $tenureMonths" }
        require(annualRateBps in 0..100_000) { "rate $annualRateBps" }
        if (weeklyIncomePaise <= 0) return Guide.None(NoGuide.NO_INCOME)
        if (weeklyIncomePaise > MAX_WEEKLY_PAISE) return Guide.None(NoGuide.TOO_LARGE)
        if (band == Band.INSUFFICIENT || weeksCovered < 4) return Guide.None(NoGuide.FEW_WEEKS)
        val witnessed = weeksCovered - unwitnessedWeeks.coerceIn(0, weeksCovered)
        if (witnessed == 0) return Guide.None(NoGuide.ALL_UNWITNESSED)
        val share = bandShare(band) * witnessed / weeksCovered
        val monthly = weeklyIncomePaise * 52 / 12
        val emi = monthly * share / 1000
        return Guide.Ok(monthly, share, emi, principal(emi, tenureMonths, annualRateBps))
    }

    /** Largest principal an EMI repays: P = E((1+r)^n - 1) / (r(1+r)^n), r = bps/120000, floored to whole rupees. */
    fun principal(emiPaise: Long, months: Int, annualRateBps: Int): Long {
        val e = BigInteger.valueOf(emiPaise)
        val exact = if (annualRateBps == 0) e * BigInteger.valueOf(months.toLong()) else {
            val b = BigInteger.valueOf(annualRateBps.toLong())
            val dn = MONTHS_RATE.pow(months)
            val nn = (MONTHS_RATE + b).pow(months)
            e * (nn - dn) * MONTHS_RATE / (b * nn)
        }
        return exact.toLong() / 100 * 100
    }
}
