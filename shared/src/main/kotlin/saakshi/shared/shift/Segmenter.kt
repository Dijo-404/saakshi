package saakshi.shared.shift

import saakshi.shared.model.SegmentKind

object Segmenter {
    private const val MIN = 60_000L

    /** [stillIsWork]: VISITS and PAYOUT_ONLY profiles. Their other time inside a shift is AT_JOB, not OFF_SHIFT: shown as work, but no motion backs it, so it adds no active minutes. */
    fun label(spans: List<Span>, open: Boolean, stillIsWork: Boolean = false): List<Piece> {
        val riding = spans.map { it.motion == Motion.VEHICLE && (it.speedKmh == null || it.speedKmh >= 8 || it.length() <= 10 * MIN) }
        val prevEnd = arrayOfNulls<Long>(spans.size)
        val nextStart = arrayOfNulls<Long>(spans.size)
        var seen: Long? = null
        for (i in spans.indices) {
            prevEnd[i] = seen
            if (riding[i]) seen = spans[i].end
        }
        seen = null
        for (i in spans.indices.reversed()) {
            nextStart[i] = seen
            if (riding[i]) seen = spans[i].start
        }
        return spans.mapIndexed { i, s ->
            val after = prevEnd[i]?.let { s.start - it }
            val before = nextStart[i]?.let { it - s.end }
            val waiting = s.motion == Motion.STATIONARY && s.length() <= 45 * MIN && after != null && after <= 45 * MIN
            when {
                riding[i] -> Piece(s, SegmentKind.RIDING, false)
                s.motion == Motion.WALKING && s.length() <= 15 * MIN &&
                    ((after != null && after <= 3 * MIN) || (before != null && before <= 3 * MIN)) ->
                    Piece(s, SegmentKind.DROP_OFF, false)
                waiting && before != null && before <= 45 * MIN -> Piece(s, SegmentKind.WAITING, false)
                waiting && open && i == spans.lastIndex -> Piece(s, SegmentKind.WAITING, true)
                stillIsWork -> Piece(s, SegmentKind.AT_JOB, open && i == spans.lastIndex)
                else -> Piece(s, SegmentKind.OFF_SHIFT, false)
            }
        }
    }

    private fun Span.length() = end - start
}
