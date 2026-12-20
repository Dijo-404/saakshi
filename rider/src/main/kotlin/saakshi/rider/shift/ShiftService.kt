package saakshi.rider.shift

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import saakshi.rider.BuildConfig
import saakshi.rider.R
import saakshi.rider.graph
import saakshi.rider.telemetry.Stats
import saakshi.shared.model.CaptureMode
import saakshi.shared.shift.Fix
import saakshi.shared.shift.Motion
import saakshi.shared.shift.Sample

class ShiftService : LifecycleService(), SensorEventListener {
    private val work = Dispatchers.Default.limitedParallelism(1)
    private val samples = ArrayList<Sample>()
    private val fixes = ArrayList<Fix>()
    private val gyro = FloatArray(3)
    private var pipeline: Pipeline? = null
    private var loop: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var gpsMs = 0L
    private var lastSample = 0L

    private val gps = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            @Suppress("DEPRECATION")
            val mock = if (Build.VERSION.SDK_INT >= 31) location.isMock else location.isFromMockProvider
            fixes += Fix(location.time, location.speed, location.accuracy, mock, location.latitude, location.longitude)
        }

        // Abstract before API 30; a missing override crashes Android 10.
        @Deprecated("API 29")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == STOP) finish() else if (loop == null) begin()
        return START_NOT_STICKY
    }

    private fun begin() {
        try {
            ServiceCompat.startForeground(this, NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (e: IllegalStateException) {
            stopSelf()
            return
        } catch (e: SecurityException) {
            stopSelf()
            return
        }
        val prefs = graph.prefs
        val now = System.currentTimeMillis()
        if (prefs.shiftStart == 0L) prefs.shiftStart = now
        else if (prefs.lastBeat != 0L && now - prefs.lastBeat > GAP_MS) addGap(prefs.lastBeat, now)
        prefs.lastBeat = now

        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "saakshi:shift").apply { acquire() }
        val sensors = getSystemService(SensorManager::class.java)
        listOf(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE).forEach { type ->
            sensors.getDefaultSensor(type)?.let { sensors.registerListener(this, it, SAMPLE_US, LATENCY_US) }
        }
        requestGps(null)
        _running.value = true

        loop = lifecycleScope.launch {
            val p = withContext(work) { Pipeline(graph, demo = false) }
            pipeline = p
            launch { p.motion.collect { _motion.value = it; requestGps(it) } }
            if (BuildConfig.TOOLS) launch { Stats.sample(this@ShiftService) }
            launch {
                while (true) {
                    getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification())
                    delay(60_000)
                }
            }
            while (true) {
                delay(BATCH_MS)
                feed(p, open = true)
            }
        }
    }

    private fun finish() {
        lifecycleScope.launch {
            loop?.cancelAndJoin()
            release()
            pipeline?.let { withContext(NonCancellable) { feed(it, open = false) } }
            graph.prefs.shiftStart = 0
            graph.prefs.lastBeat = 0
            _gaps.value = emptyList()
            _running.value = false
            stopSelf()
        }
    }

    private suspend fun feed(p: Pipeline, open: Boolean) {
        val batch = samples.toList().also { samples.clear() }
        val located = fixes.toList().also { fixes.clear() }
        if (batch.isNotEmpty()) graph.prefs.lastBeat = System.currentTimeMillis()
        withContext(work) {
            located.forEach(p::fix)
            batch.forEach(p::sample)
            if (open) p.save() else p.close(System.currentTimeMillis())
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
            event.values.copyInto(gyro, endIndex = 3)
            return
        }
        val t = System.currentTimeMillis() - (SystemClock.elapsedRealtimeNanos() - event.timestamp) / 1_000_000
        if (lastSample != 0L && t - lastSample > GAP_MS) addGap(lastSample, t)
        lastSample = t
        val v = event.values
        samples += Sample(t, v[0], v[1], v[2], gyro[0], gyro[1], gyro[2])
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

    private fun requestGps(motion: Motion?) {
        // PAYOUT_ONLY picked mid-shift: drop GPS at the next motion change too, not only at shift start.
        val ms = if (graph.prefs.work.mode == CaptureMode.PAYOUT_ONLY) 0L else if (motion == Motion.VEHICLE) 10_000L else 60_000L
        if (ms == gpsMs) return
        gpsMs = ms
        val lm = getSystemService(LocationManager::class.java)
        lm.removeUpdates(gps)
        if (ms == 0L) return
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, ms, 0f, gps, mainLooper)
        } catch (e: SecurityException) {
            gpsMs = 0
        }
    }

    private fun release() {
        getSystemService(SensorManager::class.java).unregisterListener(this)
        getSystemService(LocationManager::class.java).removeUpdates(gps)
        gpsMs = 0
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    override fun onDestroy() {
        release()
        _running.value = false
        _motion.value = null
        super.onDestroy()
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.shift_channel), NotificationManager.IMPORTANCE_LOW))
        val minutes = ((System.currentTimeMillis() - graph.prefs.shiftStart) / 60_000).coerceAtLeast(0)
        val open = packageManager.getLaunchIntentForPackage(packageName)
            ?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(getString(R.string.shift_on, minutes / 60, minutes % 60))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    companion object {
        const val GAP_MS = 120_000L
        private const val STOP = "saakshi.rider.shift.STOP"
        private const val CHANNEL = "shift"
        private const val NOTIFICATION = 1
        private const val SAMPLE_US = 40_000
        private const val LATENCY_US = 10_000_000
        private const val BATCH_MS = 10_000L

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running.asStateFlow()

        private val _motion = MutableStateFlow<Motion?>(null)
        val motion: StateFlow<Motion?> = _motion.asStateFlow()

        private val _gaps = MutableStateFlow<List<LongRange>>(emptyList())
        val gaps: StateFlow<List<LongRange>> = _gaps.asStateFlow()

        private fun addGap(from: Long, to: Long) = _gaps.update { it + listOf(from..to) }

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, ShiftService::class.java))
            } catch (e: IllegalStateException) {
                Log.w("ShiftService", "background start refused", e)
            }
        }

        fun stop(context: Context) {
            context.startService(Intent(context, ShiftService::class.java).setAction(STOP))
        }
    }
}
