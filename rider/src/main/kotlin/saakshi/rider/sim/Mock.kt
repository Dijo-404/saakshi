package saakshi.rider.sim

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// Tester-only fake GPS, so the fake-location block can be shown without a third-party app.
object Mock {
    private const val GPS = LocationManager.GPS_PROVIDER
    private const val LAT = 12.9716
    private const val LON = 77.5946

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on

    /** False when Saakshi is not the mock location app in Developer options. */
    fun start(context: Context): Boolean {
        if (_on.value) return true
        val lm = context.getSystemService(LocationManager::class.java)
        try {
            add(lm)
            lm.setTestProviderEnabled(GPS, true)
        } catch (e: SecurityException) {
            return false
        } catch (e: IllegalArgumentException) {
            return false
        }
        _on.value = true
        job = scope.launch {
            while (isActive) {
                val _ = runCatching { lm.setTestProviderLocation(GPS, fix()) }
                delay(1_000)
            }
        }
        return true
    }

    fun stop(context: Context) {
        job?.cancel()
        job = null
        if (!_on.value) return
        _on.value = false
        val _ = runCatching { context.getSystemService(LocationManager::class.java).removeTestProvider(GPS) }
    }

    private fun add(lm: LocationManager) {
        if (Build.VERSION.SDK_INT >= 31) {
            lm.addTestProvider(
                GPS,
                ProviderProperties.Builder()
                    .setHasAltitudeSupport(true)
                    .setHasSpeedSupport(true)
                    .setHasBearingSupport(true)
                    .setAccuracy(ProviderProperties.ACCURACY_FINE)
                    .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                    .build(),
            )
        } else {
            // The constants are compile-time ints, so they work below API 31 too.
            @Suppress("DEPRECATION", "InlinedApi")
            lm.addTestProvider(GPS, false, false, false, false, true, true, true, ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_FINE)
        }
    }

    private fun fix() = Location(GPS).apply {
        latitude = LAT
        longitude = LON
        accuracy = 5f
        time = System.currentTimeMillis()
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
    }
}
