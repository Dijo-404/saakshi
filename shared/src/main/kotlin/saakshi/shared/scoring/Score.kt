package saakshi.shared.scoring

import kotlinx.serialization.Serializable
import java.time.LocalDate

enum class Band { A, B, C, INSUFFICIENT }

/** A rupee range in paise: min inclusive, max exclusive; an open end is omitted, never null in JSON. */
@Serializable
data class Bounds(val min: Long? = null, val max: Long? = null)

// The two exact money fields are null only in a passport that shows a band instead (passport.md).
@Serializable
data class Summary(
    val weeksCovered: Int,
    val weeklyIncomeMedianPaise: Long? = null,
    val weeklyActiveMinMedian: Int,
    val daysWorkedTotal: Int,
    val earningsPerActiveHourPaise: Long? = null,
    val cvPermille: Int,
    val stabilityBand: Band,
    val unwitnessedWeeks: Int,
    val weeklyIncomeBandPaise: Bounds? = null,
)

@Serializable
data class Expenses(
    val fuelPaisePerKm: Long,
    val weeklyDistanceMedianM: Long,
    val weeklyFuelMedianPaise: Long,
    val weeklyNetMedianPaise: Long? = null,
    val weeklyNetBandPaise: Bounds? = null,
)

@Serializable
data class IntegrityCounts(
    val mockFixes: Int,
    val teleports: Int,
    val motionMismatchMin: Int,
)

data class Week(
    val monday: LocalDate,
    val activeMin: Int,
    val ridingMin: Int,
    val daysWorked: Int,
    val earningsPaise: Long,
    val unwitnessed: Boolean,
    val segmentIds: List<Long>,
    val payoutIds: List<Long>,
    val distanceM: Long = 0,
)

data class Score(
    val from: LocalDate,
    val to: LocalDate,
    val weeks: List<Week>,
    val summary: Summary,
    val integrity: IntegrityCounts,
    val demo: Boolean,
    val integrityIds: List<Long>,
    val expenses: Expenses? = null,
)

enum class Refusal { MOCK_LOCATION_RECENT, NO_HISTORY, PENDING_ENTRIES }
