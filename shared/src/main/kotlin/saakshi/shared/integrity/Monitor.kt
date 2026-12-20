package saakshi.shared.integrity

import saakshi.shared.model.IntegrityEvent
import saakshi.shared.model.IntegrityType
import saakshi.shared.shift.Fix
import saakshi.shared.shift.Motion
import saakshi.shared.shift.metres

class Monitor(val demo: Boolean = false) {
    private enum class Mismatch(val minMs: Long) { MOVING_STILL(120_000), STILL_VEHICLE(300_000) }

    private var lastMock: Long? = null
    private var lastPlaced: Fix? = null
    private var mismatch: Mismatch? = null
    private var mismatchStart = 0L
    private var lastMismatchFix = 0L

    fun onFix(fix: Fix, motion: Motion?): List<IntegrityEvent> {
        val out = mutableListOf<IntegrityEvent>()
        if (fix.mock) {
            if (lastMock.let { it == null || fix.t - it > MOCK_GAP_MS }) out += event(fix.t, IntegrityType.MOCK_FIX)
            lastMock = fix.t
        }
        if (fix.lat != null && fix.lon != null) {
            lastPlaced?.let { if (teleport(it, fix)) out += event(fix.t, IntegrityType.TELEPORT) }
            lastPlaced = fix
        }
        val now = mismatchOf(fix, motion)
        if (now != mismatch) {
            close(fix.t)?.let(out::add)
            mismatch = now
            mismatchStart = fix.t
        }
        if (now != null) lastMismatchFix = fix.t
        return out
    }

    fun flush(now: Long): List<IntegrityEvent> = listOfNotNull(close(now)).also { mismatch = null }

    private fun close(end: Long): IntegrityEvent? {
        val kind = mismatch ?: return null
        // A fix gap is not evidence that the mismatch went on.
        val ms = minOf(end, lastMismatchFix + FIX_GAP_MS) - mismatchStart
        return if (ms >= kind.minMs) event(mismatchStart, IntegrityType.MOTION_MISMATCH, (ms / 60_000).toInt()) else null
    }

    private fun mismatchOf(fix: Fix, motion: Motion?): Mismatch? {
        val kmh = fix.speedMps * 3.6f
        return when {
            (motion == Motion.STATIONARY || motion == Motion.WALKING) && kmh >= 15 -> Mismatch.MOVING_STILL
            motion == Motion.VEHICLE && kmh < 2 && fix.accuracyM <= 20 -> Mismatch.STILL_VEHICLE
            else -> null
        }
    }

    private fun teleport(a: Fix, b: Fix): Boolean {
        val dt = b.t - a.t
        if (dt > 300_000 || a.accuracyM > 50 || b.accuracyM > 50) return false
        val m = metres(a.lat!!, a.lon!!, b.lat!!, b.lon!!)
        return m > a.accuracyM + b.accuracyM + 100 && m * 3600 > 150.0 * dt
    }


    private fun event(time: Long, type: IntegrityType, minutes: Int = 0) =
        IntegrityEvent(id = 0, time = time, type = type, minutes = minutes, demo = demo)

    private companion object {
        const val MOCK_GAP_MS = 120_000L
        const val FIX_GAP_MS = 60_000L
    }
}
