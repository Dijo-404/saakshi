package saakshi.rider.shift

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionRequest
import com.google.android.gms.location.ActivityTransitionResult
import com.google.android.gms.location.DetectedActivity
import saakshi.rider.R
import saakshi.rider.graph
import saakshi.rider.role.Perm
import saakshi.rider.role.Role
import saakshi.rider.settings.Language
import saakshi.rider.telemetry.Reading
import saakshi.rider.telemetry.Telemetry
import saakshi.shared.shift.Suggest

/** Suggests a shift when Play services sees the rider start riding (D54). It never starts one by itself. */
object Transitions {
    const val START = "saakshi.rider.shift.SUGGEST_START"
    const val DISMISS = "saakshi.rider.shift.SUGGEST_DISMISS"
    const val TRANSITION = "saakshi.rider.shift.TRANSITION"
    private const val CHANNEL = "suggest"
    private const val NOTIFICATION = 3
    private const val TAG = "Transitions"
    private val TYPES = mapOf(DetectedActivity.IN_VEHICLE to "vehicle", DetectedActivity.ON_BICYCLE to "bicycle")

    val permissions: Array<String>
        get() = if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(Manifest.permission.ACTIVITY_RECOGNITION, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            arrayOf(Manifest.permission.ACTIVITY_RECOGNITION)
        }

    fun available(context: Context) =
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

    fun permitted(context: Context) = permissions.all { granted(context, it) }

    /** Registers or removes the transition updates to match the setting, the role and the permissions. */
    fun sync(context: Context) {
        val want = wanted(context)
        // A suggestion still on screen must not start a shift after the setting or the role changed.
        if (!want) cancel(context)
        if (!available(context)) return
        // Without the permission Play services has already dropped the updates, and both calls would throw.
        if (!granted(context, Manifest.permission.ACTIVITY_RECOGNITION)) return
        val client = ActivityRecognition.getClient(context)
        try {
            val task = if (want && permitted(context)) {
                val request = ActivityTransitionRequest(TYPES.keys.map {
                    ActivityTransition.Builder().setActivityType(it)
                        .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER).build()
                })
                client.requestActivityTransitionUpdates(request, updates(context))
            } else {
                client.removeActivityTransitionUpdates(updates(context))
            }
            task.addOnFailureListener { Log.w(TAG, "transition update failed", it) }
        } catch (e: SecurityException) {
            Log.w(TAG, "activity recognition refused", e)
        }
    }

    fun wake(context: Context, result: ActivityTransitionResult) {
        val enters = result.transitionEvents.filter {
            it.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER && it.activityType in TYPES
        }
        // Each wake-up goes to the telemetry CSV, for an on-device battery measurement later.
        enters.forEach {
            val lag = (SystemClock.elapsedRealtimeNanos() - it.elapsedRealTimeNanos) / 1_000_000
            Telemetry.record(Reading("wake_${TYPES[it.activityType]}", lag, "play"))
        }
        if (enters.isEmpty()) return
        val prefs = context.graph.prefs
        val now = System.currentTimeMillis()
        if (Suggest.now(prefs.suggestShift, canRide(context), ShiftService.running.value, prefs.lastSuggest, now) && notify(context)) {
            prefs.lastSuggest = now
        }
    }

    /** The setting is on and the role rides: checked again on the Start shift tap, as the notification may be stale. */
    fun wanted(context: Context) = context.graph.prefs.suggestShift && canRide(context)

    private fun canRide(context: Context) = (context.graph.prefs.role ?: Role.RIDER).can(Perm.RIDE)

    fun cancel(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION)

    private fun notify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && !granted(context, Manifest.permission.POST_NOTIFICATIONS)) return false
        val nm = context.getSystemService(NotificationManager::class.java)
        // Below API 33 the app language is applied per context, as in MainActivity.
        val text = Language.wrap(context)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, text.getString(R.string.suggest_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.let { PendingIntent.getActivity(context, NOTIFICATION, it, PendingIntent.FLAG_IMMUTABLE) }
        // Without location the shift can't start in the background, so the tap opens the Shift tab instead.
        val located = granted(context, Manifest.permission.ACCESS_FINE_LOCATION) || granted(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        val start = if (located) action(context, START) else open
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(text.getString(R.string.suggest_title))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setTimeoutAfter(Suggest.COOLDOWN_MS)
            .addAction(0, text.getString(R.string.suggest_start), start)
            .addAction(0, text.getString(R.string.suggest_not_now), action(context, DISMISS))
            .build()
        nm.notify(NOTIFICATION, notification)
        return true
    }

    private fun action(context: Context, name: String) = PendingIntent.getBroadcast(
        context, 0, Intent(context, TransitionReceiver::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE,
    )

    // Mutable: Play services adds the transition result to it.
    private fun updates(context: Context) = PendingIntent.getBroadcast(
        context, 0, Intent(context, TransitionReceiver::class.java).setAction(TRANSITION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

/** Not exported: transition results come through our own PendingIntent, and boot broadcasts come from the system. */
class TransitionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> Transitions.sync(context)
            // A notification tap, so the location foreground service may start from here.
            Transitions.START -> {
                Transitions.cancel(context)
                if (Transitions.wanted(context)) ShiftService.start(context)
            }
            Transitions.DISMISS -> Transitions.cancel(context)
            Transitions.TRANSITION -> ActivityTransitionResult.extractResult(intent)?.let { Transitions.wake(context, it) }
        }
    }
}
