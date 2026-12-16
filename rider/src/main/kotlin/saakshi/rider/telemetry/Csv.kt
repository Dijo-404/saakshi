package saakshi.rider.telemetry

import java.util.Locale

object Csv {
    const val HEADER = "time,source,latency_ms,accelerator,tokens_per_s,cpu_pct,battery_c,thermal_status"

    fun row(r: Reading, s: Sample?): String = listOf(
        r.time,
        r.source,
        r.latencyMs,
        r.accelerator,
        r.tokensPerSec ?: "",
        s?.cpuPercent ?: "",
        s?.batteryTenthsC?.let { String.format(Locale.ROOT, "%.1f", it / 10.0) } ?: "",
        s?.thermal ?: "",
    ).joinToString(",")
}

class Throttle(private val gapMs: Long) {
    private val last = HashMap<String, Long>()

    @Synchronized
    fun pass(source: String, time: Long): Boolean {
        val prev = last[source]
        if (prev != null && time - prev < gapMs) return false
        last[source] = time
        return true
    }
}
