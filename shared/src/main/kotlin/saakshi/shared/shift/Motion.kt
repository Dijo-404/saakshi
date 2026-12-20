package saakshi.shared.shift

import saakshi.shared.model.SegmentKind

enum class Motion { VEHICLE, WALKING, STATIONARY }

data class Sample(
    val t: Long,
    val ax: Float,
    val ay: Float,
    val az: Float,
    val gx: Float,
    val gy: Float,
    val gz: Float,
)

data class Fix(
    val t: Long,
    val speedMps: Float,
    val accuracyM: Float,
    val mock: Boolean,
    val lat: Double? = null,
    val lon: Double? = null,
)

class Window(
    val start: Long,
    val end: Long,
    val data: Array<FloatArray>,
    val speedMps: Float?,
)

data class Span(
    val start: Long,
    val end: Long,
    val motion: Motion,
    val speedKmh: Int? = null,
    val accuracyM: Int? = null,
    val fixes: Int = 0,
    val distanceM: Long = 0,
)

data class Piece(val span: Span, val kind: SegmentKind, val provisional: Boolean)

interface Classifier {
    val name: String
    fun classify(window: Window): Motion
}
