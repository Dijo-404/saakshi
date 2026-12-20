package saakshi.rider.logger

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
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
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import saakshi.rider.R
import saakshi.shared.replay.LogCsv
import java.io.File
import java.io.Writer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Label { VEHICLE, WALKING, STATIONARY }
enum class Position { POCKET, HOLDER, BAG, HAND }
enum class Vehicle { BIKE, SCOOTER, AUTO_CAR, BUS }

data class Session(val phoneId: String, val person: String, val notes: String)

class LogService : Service(), SensorEventListener {
    private val thread = HandlerThread("logger").apply { start() }
    private val handler = Handler(thread.looper)
    private val gyro = FloatArray(3)
    private var out: Writer? = null
    private var gps: String = ",,"
    private var count = 0L
    private var wakeLock: PowerManager.WakeLock? = null

    private val location = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            @Suppress("DEPRECATION")
            val mock = if (Build.VERSION.SDK_INT >= 31) location.isMock else location.isFromMockProvider
            gps = "${location.speed},${location.accuracy},${if (mock) 1 else 0}"
        }

        // Abstract before API 30; a missing override crashes Android 10.
        @Deprecated("API 29")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (out != null || intent == null) return START_NOT_STICKY
        try {
            ServiceCompat.startForeground(this, NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (e: IllegalStateException) {
            stopSelf()
            return START_NOT_STICKY
        } catch (e: SecurityException) {
            stopSelf()
            return START_NOT_STICKY
        }
        val session = Session(
            intent.getStringExtra(PHONE).orEmpty(), intent.getStringExtra(PERSON).orEmpty(), intent.getStringExtra(NOTES).orEmpty(),
        )
        val name = "${session.phoneId.replace(UNSAFE, "-")}_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}"
        val dir = dir(this).apply { mkdirs() }
        File(dir, "$name.json").writeText(
            JSONObject()
                .put("phoneId", session.phoneId)
                .put("model", "${Build.MANUFACTURER} ${Build.MODEL}")
                .put("android", Build.VERSION.SDK_INT)
                .put("person", session.person)
                .put("notes", session.notes)
                .toString(2),
        )
        out = File(dir, "$name.csv").bufferedWriter(bufferSize = 64 * 1024).apply { write(LogCsv.HEADER + "\n") }
        count = 0
        _rows.value = 0

        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "saakshi:logger").apply { acquire() }
        val sensors = getSystemService(SensorManager::class.java)
        listOf(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE).forEach { type ->
            sensors.getDefaultSensor(type)?.let { sensors.registerListener(this, it, SAMPLE_US, handler) }
        }
        try {
            getSystemService(LocationManager::class.java)
                .requestLocationUpdates(LocationManager.GPS_PROVIDER, GPS_MS, 0f, location, thread.looper)
        } catch (e: SecurityException) {
            Log.w(TAG, "no location permission; logging IMU only", e)
        }
        _running.value = true
        return START_NOT_STICKY
    }

    // Runs on the logger thread, as does the location listener, so `gps` and `out` need no locking.
    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
            event.values.copyInto(gyro, endIndex = 3)
            return
        }
        val w = out ?: return
        val t = System.currentTimeMillis() - (SystemClock.elapsedRealtimeNanos() - event.timestamp) / 1_000_000
        val a = event.values
        val label = _label.value
        val vehicle = if (label == Label.VEHICLE) _vehicle.value.name else ""
        w.write("$t,${a[0]},${a[1]},${a[2]},${gyro[0]},${gyro[1]},${gyro[2]},$gps,$label,${_position.value},$vehicle\n")
        gps = ",,"
        if (++count % 50 == 0L) _rows.value = count
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

    override fun onDestroy() {
        getSystemService(SensorManager::class.java).unregisterListener(this)
        getSystemService(LocationManager::class.java).removeUpdates(location)
        wakeLock?.takeIf { it.isHeld }?.release()
        handler.post {
            out?.close()
            out = null
        }
        thread.quitSafely()
        _running.value = false
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.logger_title), NotificationManager.IMPORTANCE_LOW))
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(getString(R.string.logger_on))
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val TAG = "LogService"
        private val UNSAFE = Regex("[^A-Za-z0-9-]")
        private const val PHONE = "phoneId"
        private const val PERSON = "person"
        private const val NOTES = "notes"
        private const val CHANNEL = "logger"
        private const val NOTIFICATION = 2
        private const val SAMPLE_US = 20_000
        private const val GPS_MS = 5_000L

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running.asStateFlow()

        private val _rows = MutableStateFlow(0L)
        val rows: StateFlow<Long> = _rows.asStateFlow()

        private val _label = MutableStateFlow(Label.STATIONARY)
        val label: StateFlow<Label> = _label.asStateFlow()

        private val _position = MutableStateFlow(Position.POCKET)
        val position: StateFlow<Position> = _position.asStateFlow()

        private val _vehicle = MutableStateFlow(Vehicle.BIKE)
        val vehicle: StateFlow<Vehicle> = _vehicle.asStateFlow()

        fun label(v: Label) { _label.value = v }
        fun position(v: Position) { _position.value = v }
        fun vehicle(v: Vehicle) { _vehicle.value = v }

        fun dir(context: Context) = File(context.filesDir, "logs")

        fun start(context: Context, session: Session) {
            val intent = Intent(context, LogService::class.java)
                .putExtra(PHONE, session.phoneId).putExtra(PERSON, session.person).putExtra(NOTES, session.notes)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "background start refused", e)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LogService::class.java))
        }
    }
}
