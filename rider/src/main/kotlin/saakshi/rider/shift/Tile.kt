package saakshi.rider.shift

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.os.Build
import android.service.quicksettings.TileService
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import saakshi.rider.MainActivity
import saakshi.rider.R
import saakshi.rider.graph
import saakshi.rider.role.Perm
import saakshi.rider.role.Role
import saakshi.rider.settings.Language
import saakshi.rider.ui.Tab
import saakshi.shared.shift.Toggle
import android.service.quicksettings.Tile as QsTile

// Quick Settings shift tile (D52). Taps go through Trampoline, so the location service starts from a visible activity.
class Tile : TileService() {
    private var scope: CoroutineScope? = null

    // Below API 33 the app language is applied per context, as in MainActivity.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Language.wrap(newBase))
    }

    override fun onStartListening() {
        super.onStartListening()
        scope?.cancel()
        scope = MainScope().apply { launch { ShiftService.running.collect(::show) } }
    }

    override fun onStopListening() {
        scope?.cancel()
        scope = null
        super.onStopListening()
    }

    private fun show(running: Boolean) {
        val tile = qsTile ?: return
        val state = Toggle.state(rider(this), running)
        tile.state = when (state) {
            Toggle.State.UNAVAILABLE -> QsTile.STATE_UNAVAILABLE
            Toggle.State.ACTIVE -> QsTile.STATE_ACTIVE
            Toggle.State.INACTIVE -> QsTile.STATE_INACTIVE
        }
        tile.label = getString(R.string.tile_label)
        // Null when unavailable, so the system's own "Unavailable" shows instead of a shift state.
        tile.subtitle = if (state == Toggle.State.UNAVAILABLE) null else getString(if (running) R.string.tile_on else R.string.tile_off)
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun(::open) else open()
    }

    // The Intent form is only reached below API 34, where it is still the supported call.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open() {
        val intent = Intent(this, Trampoline::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        // Runs in the app scope on every shift start and end, so a refusal on an odd ROM must not crash the app.
        fun refresh(context: Context) {
            try {
                requestListeningState(context, ComponentName(context, Tile::class.java))
            } catch (e: RuntimeException) {
                Log.w("Tile", "refresh refused", e)
            }
        }

        // Same rule as MainActivity: installs set up before roles existed were riders.
        fun rider(context: Context): Boolean {
            val prefs = context.graph.prefs
            return prefs.onboarded && (prefs.role ?: Role.RIDER).can(Perm.RIDE) && prefs.riderReady
        }
    }
}

/** Transparent, no-history: starts or ends the shift the same way the Shift tab does, then finishes. */
class Trampoline : Activity() {
    override fun onResume() {
        super.onResume()
        // In onResume, not onCreate: the app is in the foreground, so Android 14+ lets the location service start.
        val action = Toggle.tap(
            rider = Tile.rider(this),
            running = ShiftService.running.value,
            located = located(this),
            gpsOn = getSystemService(LocationManager::class.java).isLocationEnabled,
        )
        when (action) {
            Toggle.Action.OPEN_APP -> startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Toggle.Action.OPEN_SHIFT -> openShift()
            Toggle.Action.START -> ShiftService.start(this)
            Toggle.Action.START_AND_SHOW -> {
                ShiftService.start(this)
                openShift()
            }
            Toggle.Action.STOP -> ShiftService.stop(this)
        }
        finish()
    }

    private fun openShift() = startActivity(
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(MainActivity.SHOW_TAB, Tab.SHIFT.name),
    )
}
