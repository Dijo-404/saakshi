package saakshi.shared.scoring

import kotlinx.serialization.Serializable
import java.time.LocalDate

enum class Band { A, B, C, INSUFFICIENT }

@Serializable
data class Summary(
    val weeksCovered: Int,
    val weeklyIncomeMedianPaise: Long,
    val weeklyActiveMinMedian: Int,
    val daysWorkedTotal: Int,
    val earningsPerActiveHourPaise: Long,
    val cvPermille: Int,
    val stabilityBand: Band,
    val unwitnessedWeeks: Int,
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
)

data class Score(
    val from: LocalDate,
    val to: LocalDate,
    val weeks: List<Week>,
    val summary: Summary,
    val integrity: IntegrityCounts,
    val demo: Boolean,
    val integrityIds: List<Long>,
)

enum class Refusal { MOCK_LOCATION_RECENT, NO_HISTORY, PENDING_ENTRIES }
