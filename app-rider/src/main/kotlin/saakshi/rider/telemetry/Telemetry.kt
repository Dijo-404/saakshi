package saakshi.rider.telemetry

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Reading(
    val source: String,
    val latencyMs: Long,
    val accelerator: String,
    val tokensPerSec: Int? = null,
    val time: Long = System.currentTimeMillis(),
)

object Telemetry {
    val forceCpu = MutableStateFlow(false)

    private val _latest = MutableStateFlow<Map<String, Reading>>(emptyMap())
    val latest: StateFlow<Map<String, Reading>> = _latest.asStateFlow()

    fun record(reading: Reading) {
        _latest.value = _latest.value + (reading.source to reading)
    }
}
