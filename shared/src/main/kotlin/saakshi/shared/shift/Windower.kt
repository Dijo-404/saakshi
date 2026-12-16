package saakshi.shared.shift

import kotlin.math.sqrt

class Windower(val size: Int = 125, val stride: Int = 62) {
    private val buffer = ArrayDeque<Sample>(size)
    private var sinceLast = 0

    fun push(sample: Sample, speedMps: Float?): Window? {
        if (buffer.size == size) buffer.removeFirst()
        buffer.addLast(sample)
        sinceLast++
        if (buffer.size < size || sinceLast < stride) return null
        sinceLast = 0
        val data = Array(CHANNELS) { FloatArray(size) }
        buffer.forEachIndexed { i, s ->
            data[0][i] = s.ax
            data[1][i] = s.ay
            data[2][i] = s.az
            data[3][i] = s.gx
            data[4][i] = s.gy
            data[5][i] = s.gz
            data[6][i] = sqrt(s.ax * s.ax + s.ay * s.ay + s.az * s.az)
            data[7][i] = sqrt(s.gx * s.gx + s.gy * s.gy + s.gz * s.gz)
        }
        return Window(buffer.first().t, buffer.last().t, data, speedMps)
    }

    private companion object {
        const val CHANNELS = 8
    }
}
