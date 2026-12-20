package saakshi.shared.shift

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

fun metres(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val p1 = Math.toRadians(lat1)
    val p2 = Math.toRadians(lat2)
    val dp = p2 - p1
    val dl = Math.toRadians(lon2 - lon1)
    val h = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
    return 2 * 6_371_000 * asin(sqrt(h))
}

/** Distance between accepted fixes. Coordinates are held only until the next fix; nothing is stored. */
class Odometer {
    private var anchor: Fix? = null

    /** Whole metres since the last accepted fix; [teleport] is the integrity monitor's verdict on this fix. */
    fun step(fix: Fix, teleport: Boolean): Long {
        if (fix.mock || fix.accuracyM > MAX_ACCURACY_M) return 0
        val prev = anchor
        if (teleport || prev == null || fix.t <= prev.t) {
            anchor = fix
            return 0
        }
        if (fix.lat == null || fix.lon == null || prev.lat == null || prev.lon == null) {
            // Replay logs keep no coordinates (rule 4): speed over the time since the last fix stands in.
            anchor = fix
            if (fix.speedMps < MIN_SPEED_MPS) return 0
            return (fix.speedMps * minOf(fix.t - prev.t, MAX_GAP_MS) / 1000.0).roundToLong()
        }
        val m = metres(prev.lat, prev.lon, fix.lat, fix.lon)
        // Inside the fix's own error it is jitter; keeping the anchor lets slow movement still add up.
        if (m < fix.accuracyM) return 0
        anchor = fix
        // The monitor only judges jumps within 5 min; a step faster than a bike can go is never distance.
        if (m * 3600 > MAX_KMH * (fix.t - prev.t)) return 0
        return m.roundToLong()
    }

    companion object {
        const val MAX_ACCURACY_M = 50f
        const val MAX_GAP_MS = 60_000L
        const val MAX_KMH = 150.0

        // GPS speed noise while standing still stays below this.
        const val MIN_SPEED_MPS = 0.5f
    }
}
