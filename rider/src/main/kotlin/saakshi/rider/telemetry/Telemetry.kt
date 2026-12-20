package saakshi.rider.telemetry

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import saakshi.rider.BuildConfig
import java.io.File
import java.util.concurrent.Executors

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

    private val _hud = MutableStateFlow(false)
    val hud: StateFlow<Boolean> = _hud.asStateFlow()

    private var prefs: SharedPreferences? = null
    private var csv: File? = null
    private val throttle = Throttle(1_000)
    private val writer = Executors.newSingleThreadExecutor()

    fun attach(context: Context) {
        val sp = context.getSharedPreferences("telemetry", Context.MODE_PRIVATE)
        prefs = sp
        _hud.value = sp.getBoolean(HUD, false)
        forceCpu.value = sp.getBoolean(CPU, false)
        csv = File(context.filesDir, "telemetry/telemetry.csv")
    }

    fun setHud(on: Boolean) {
        _hud.value = on
        prefs?.edit { putBoolean(HUD, on) }
    }

    fun setForceCpu(on: Boolean) {
        forceCpu.value = on
        prefs?.edit { putBoolean(CPU, on) }
    }

    fun record(reading: Reading) {
        _latest.update { it + (reading.source to reading) }
        val file = csv ?: return
        if (!BuildConfig.TOOLS || !throttle.pass(reading.source, reading.time)) return
        val line = Csv.row(reading, Stats.latest.value)
        writer.execute { append(file, line) }
    }

    private fun append(file: File, line: String) {
        runCatching {
            if (file.length() > MAX_BYTES) file.renameTo(File(file.parentFile, "telemetry.old.csv"))
            if (!file.exists()) {
                file.parentFile?.mkdirs()
                file.writeText(Csv.HEADER + "\n")
            }
            file.appendText(line + "\n")
        }.onFailure { Log.w("Telemetry", "csv write failed", it) }
    }

    private const val HUD = "hud"
    private const val CPU = "forceCpu"
    private const val MAX_BYTES = 5L shl 20
}
