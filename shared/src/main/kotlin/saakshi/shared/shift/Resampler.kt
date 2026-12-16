package saakshi.shared.shift

class Resampler(val hz: Int = 25) {
    private var prev: Sample? = null
    private var origin = 0L
    private var index = 0L

    fun push(sample: Sample): List<Sample> {
        val p = prev
        if (p == null || sample.t - p.t > MAX_GAP_MS) {
            prev = sample
            origin = sample.t
            index = 1
            return listOf(sample)
        }
        if (sample.t <= p.t) return emptyList()
        val out = ArrayList<Sample>()
        while (gridTime() <= sample.t) {
            out += lerp(p, sample, gridTime())
            index++
        }
        prev = sample
        return out
    }

    private fun gridTime() = origin + index * 1000 / hz

    private fun lerp(a: Sample, b: Sample, t: Long): Sample {
        val f = (t - a.t).toFloat() / (b.t - a.t)
        fun mix(x: Float, y: Float) = x + (y - x) * f
        return Sample(t, mix(a.ax, b.ax), mix(a.ay, b.ay), mix(a.az, b.az), mix(a.gx, b.gx), mix(a.gy, b.gy), mix(a.gz, b.gz))
    }

    private companion object {
        // Bridging a longer sensor pause would invent motion that never happened.
        const val MAX_GAP_MS = 1_000L
    }
}
