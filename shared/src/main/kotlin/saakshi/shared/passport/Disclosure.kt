package saakshi.shared.passport

import kotlinx.serialization.Serializable
import saakshi.shared.scoring.Bounds

@Serializable
enum class Disclosure { FULL, BAND }

/** Weekly income bands a BAND passport may carry: rupees, min inclusive, max exclusive. */
object Bands {
    private val EDGES = listOf(2_000L, 3_000, 4_000, 5_000, 6_000, 8_000, 10_000, 15_000).map { it * 100 }

    val ALL: List<Bounds> = (listOf<Long?>(null) + EDGES).zip(EDGES + listOf<Long?>(null)) { lo, hi -> Bounds(lo, hi) }

    fun of(paise: Long): Bounds = ALL.first { it.max == null || paise < it.max }
}
