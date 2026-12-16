package saakshi.rider.telemetry

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class Sample(val cpuPercent: Int?, val batteryTenthsC: Int?, val thermal: Int, val headroom: Float)

object Stats {
    private val _latest = MutableStateFlow<Sample?>(null)
    val latest: StateFlow<Sample?> = _latest.asStateFlow()

    suspend fun sample(context: Context) {
        val power = context.getSystemService(PowerManager::class.java)
        val hz = Os.sysconf(OsConstants._SC_CLK_TCK)
        val cores = Runtime.getRuntime().availableProcessors()
        val stat = File("/proc/self/stat")
        var prevTicks = ticks(stat.readText())
        var prevMs = SystemClock.elapsedRealtime()
        try {
            while (true) {
                delay(2_000)
                val now = SystemClock.elapsedRealtime()
                val t = ticks(stat.readText())
                val battery = ContextCompat.registerReceiver(
                    context, null, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
                )?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)?.takeIf { it != Int.MIN_VALUE }
                _latest.value = Sample(
                    cpuPercent(t - prevTicks, now - prevMs, hz, cores),
                    battery,
                    power.currentThermalStatus,
                    if (Build.VERSION.SDK_INT >= 30) power.getThermalHeadroom(10) else Float.NaN,
                )
                prevTicks = t
                prevMs = now
            }
        } finally {
            _latest.value = null
        }
    }

    // comm (field 2) may contain spaces and ')', so count fields after the last ')'; utime and stime are fields 14 and 15.
    fun ticks(stat: String): Long {
        val f = stat.substring(stat.lastIndexOf(')') + 2).split(' ')
        return f[11].toLong() + f[12].toLong()
    }

    fun cpuPercent(ticks: Long, wallMs: Long, hz: Long, cores: Int): Int? {
        if (wallMs <= 0 || hz <= 0 || cores <= 0) return null
        return (ticks * 100_000 / (hz * wallMs * cores)).toInt()
    }
}
