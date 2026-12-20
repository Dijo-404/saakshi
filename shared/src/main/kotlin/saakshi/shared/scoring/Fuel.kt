package saakshi.shared.scoring

object Fuel {
    const val MAX_PAISE_PER_KM = 10_000L
    private val RATE = Regex("""\d{1,3}(?:\.\d{1,2})?""")

    /** Rupees per km typed by the rider → paise, by string, never through a float. 0 = off; null = not a rate. */
    fun parse(text: String): Long? {
        val t = text.trim().removePrefix("₹").trim()
        if (t.isEmpty()) return 0
        if (!RATE.matches(t)) return null
        val paise = t.substringBefore('.').toLong() * 100 + t.substringAfter('.', "").padEnd(2, '0').toLong()
        return paise.takeIf { it <= MAX_PAISE_PER_KM }
    }

    fun format(paise: Long): String = if (paise <= 0) "" else "${paise / 100}.${(paise % 100).toString().padStart(2, '0')}"

    fun paise(distanceM: Long, paisePerKm: Long): Long = distanceM * paisePerKm / 1000

    /** Medians over the same weeks as income (activeMin > 0), lower median. Null when no rate is set. */
    fun expenses(weeks: List<Week>, paisePerKm: Long): Expenses? {
        if (paisePerKm <= 0) return null
        val covered = weeks.filter { it.activeMin > 0 }
        return Expenses(
            fuelPaisePerKm = paisePerKm,
            weeklyDistanceMedianM = median(covered.map { it.distanceM }),
            weeklyFuelMedianPaise = median(covered.map { paise(it.distanceM, paisePerKm) }),
            weeklyNetMedianPaise = median(covered.map { it.earningsPaise - paise(it.distanceM, paisePerKm) }),
        )
    }

    private fun median(xs: List<Long>): Long = xs.sorted().getOrElse((xs.size - 1) / 2) { 0 }
}
