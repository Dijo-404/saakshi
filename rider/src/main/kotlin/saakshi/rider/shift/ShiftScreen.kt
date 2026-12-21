package saakshi.rider.shift

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import saakshi.rider.Graph
import saakshi.rider.R
import saakshi.rider.data.SegmentRow
import saakshi.rider.ui.Cta
import saakshi.rider.ui.Frame
import saakshi.rider.ui.Ghost
import saakshi.rider.ui.Link
import saakshi.rider.ui.Mark
import saakshi.rider.ui.Round
import saakshi.rider.ui.openSettings
import saakshi.shared.model.CaptureMode
import saakshi.shared.model.SegmentKind
import saakshi.shared.scoring.Scoring
import saakshi.shared.shift.Motion
import saakshi.shared.time.Ist
import java.time.Instant
import java.time.format.DateTimeFormatter

private const val DAY_MS = 86_400_000L
private val CLOCK = DateTimeFormatter.ofPattern("HH:mm").withZone(Ist.ZONE)

private sealed interface Entry {
    val start: Long
    val end: Long
}

private data class Seg(val row: SegmentRow) : Entry {
    override val start get() = row.start
    override val end get() = row.end
}

private data class Gap(override val start: Long, override val end: Long) : Entry

@Composable
fun ShiftScreen(graph: Graph) {
    var keep by rememberSaveable { mutableStateOf(false) }
    if (keep) KeepScreen { keep = false } else Shift(graph) { keep = true }
}

@Composable
private fun Shift(graph: Graph, onKeep: () -> Unit) {
    val context = LocalContext.current
    val running by ShiftService.running.collectAsState()
    val motion by ShiftService.motion.collectAsState()
    val liveGaps by ShiftService.gaps.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            // Tick on the minute, so the clock and the timeline change together.
            delay(60_000 - System.currentTimeMillis() % 60_000)
            now = System.currentTimeMillis()
        }
    }
    val shiftStart = remember(running, now) { graph.prefs.shiftStart }
    val killed = !running && shiftStart != 0L
    val mode = remember { graph.prefs.work.mode }
    val dayStart = Ist.startOf(Ist.date(now))
    val loaded by remember(dayStart) {
        flow<List<SegmentRow>?> { emitAll(graph.store.segments(dayStart, dayStart + DAY_MS)) }.flowOn(Dispatchers.IO)
    }.collectAsState(null)
    val segments = loaded.orEmpty()

    val notify = rememberLauncherForActivityResult(RequestPermission()) { ShiftService.start(context) }
    var denied by remember { mutableStateOf(false) }
    val locate = rememberLauncherForActivityResult(RequestMultiplePermissions()) { result ->
        val ok = result.values.any { it }
        denied = !ok
        if (ok && needsNotify(context)) notify.launch(Manifest.permission.POST_NOTIFICATIONS)
        else if (ok) ShiftService.start(context)
    }
    val begin = {
        when {
            !located(context) -> locate.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            needsNotify(context) -> notify.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> ShiftService.start(context)
        }
    }

    // With location off the shift gets no GPS, so speed and fake-location checks see nothing.
    var gpsOn by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        val manager = context.getSystemService(LocationManager::class.java)
        gpsOn = manager.isLocationEnabled
        // Also follow the quick-settings toggle, which does not pause the app.
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                gpsOn = manager.isLocationEnabled
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
        onPauseOrDispose { context.unregisterReceiver(receiver) }
    }

    val gaps = liveGaps.map { Gap(it.first, it.last) } +
        listOfNotNull(if (killed) Gap(graph.prefs.lastBeat.takeIf { it != 0L } ?: shiftStart, now) else null)
    val entries = (segments.map(::Seg) + gaps.filter { it.end > dayStart }).sortedBy { it.start }

    LazyColumn(
        Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            when {
                running -> {
                    // Counted in clock minutes, the same way as the timeline rows.
                    val minutes = (now / 60_000 - shiftStart / 60_000).coerceAtLeast(0)
                    Frame(Modifier.fillMaxWidth(), fill = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(stringResource(R.string.shift_duration, minutes / 60, minutes % 60), style = MaterialTheme.typography.headlineSmall)
                        motion?.let { Text(stringResource(R.string.shift_motion, stringResource(motionLabel(it)))) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Cta({ ShiftService.stop(context) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.shift_stop)) }
                }
                killed -> {
                    Text(stringResource(R.string.shift_killed), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.shift_killed_note))
                    Spacer(Modifier.height(8.dp))
                    Cta(begin, Modifier.fillMaxWidth()) { Text(stringResource(R.string.shift_resume)) }
                    Ghost({ ShiftService.stop(context) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.shift_stop)) }
                }
                else -> {
                    Cta(begin, Modifier.fillMaxWidth()) { Text(stringResource(R.string.shift_start)) }
                    if (mode == CaptureMode.VISITS) Text(stringResource(R.string.shift_visits_note))
                    if (mode == CaptureMode.PAYOUT_ONLY) Text(stringResource(R.string.shift_payout_only_note))
                    if (!located(context)) Text(stringResource(R.string.shift_why_location))
                    if (needsNotify(context)) Text(stringResource(R.string.shift_why_notify))
                    if (denied) Text(stringResource(R.string.shift_denied), color = MaterialTheme.colorScheme.error)
                }
            }
            if (!gpsOn && mode != CaptureMode.PAYOUT_ONLY) {
                Text(stringResource(R.string.shift_gps_off), color = MaterialTheme.colorScheme.error)
                Ghost({ context.openSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.shift_gps_turn_on))
                }
            }
            Link(onKeep) { Text(stringResource(R.string.keep_title)) }
        }
        item {
            val active = segments.filter { !it.provisional && SegmentKind.valueOf(it.kind) in Scoring.ACTIVE }
                .sumOf { (minOf(it.end, dayStart + DAY_MS) - maxOf(it.start, dayStart)) / 60_000 }
            Text(stringResource(R.string.shift_active_today, active / 60, active % 60), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Timeline(entries)
        }
        if (entries.isEmpty() && loaded != null) item { Text(stringResource(R.string.shift_empty)) }
        items(entries) { Line(it, mode == CaptureMode.VISITS) }
    }
}

@Composable
private fun Timeline(entries: List<Entry>) {
    if (entries.isEmpty()) return
    val from = entries.first().start
    Row(Modifier.fillMaxWidth().height(24.dp).border(1.dp, MaterialTheme.colorScheme.outline, Round).padding(2.dp).clip(RoundedCornerShape(11.dp))) {
        var cursor = from
        entries.forEach { e ->
            if (e.start > cursor) Spacer(Modifier.weight((e.start - cursor).toFloat()))
            val width = (e.end - maxOf(e.start, cursor)).coerceAtLeast(1)
            Box(Modifier.weight(width.toFloat()).height(24.dp).background(color(e)))
            cursor = maxOf(cursor, e.end)
        }
    }
}

@Composable
private fun Line(e: Entry, visits: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(12.dp).background(color(e), CircleShape))
        // Rounded like the clock times beside it, so 21:58–22:01 reads as 3 min.
        val minutes = (e.end / 60_000) - (e.start / 60_000)
        Column(Modifier.weight(1f)) {
            Text(stringResource(label(e, visits)), fontWeight = FontWeight.SemiBold)
            Text("${CLOCK.format(Instant.ofEpochMilli(e.start))}–${CLOCK.format(Instant.ofEpochMilli(e.end))}", style = MaterialTheme.typography.bodySmall)
        }
        Text(stringResource(R.string.shift_minutes, minutes))
        if (e is Seg && e.row.demo) Mark(stringResource(R.string.shift_demo))
    }
}

@Composable
private fun color(e: Entry): Color {
    val c = MaterialTheme.colorScheme
    if (e !is Seg) return c.error
    return when (SegmentKind.valueOf(e.row.kind)) {
        SegmentKind.RIDING -> c.primary
        SegmentKind.DROP_OFF -> c.tertiary
        SegmentKind.WAITING -> if (e.row.provisional) c.secondary.copy(alpha = 0.5f) else c.secondary
        SegmentKind.OFF_SHIFT -> c.surfaceVariant
        SegmentKind.AT_JOB -> c.secondary.copy(alpha = 0.5f)
    }
}

// VISITS: WAITING near a ride reads as "At a job". AT_JOB (still, no ride nearby) says it is not counted in hours.
private fun label(e: Entry, visits: Boolean): Int {
    if (e !is Seg) return R.string.shift_paused
    return when (SegmentKind.valueOf(e.row.kind)) {
        SegmentKind.RIDING -> R.string.shift_riding
        SegmentKind.DROP_OFF -> R.string.shift_drop_off
        SegmentKind.WAITING -> when {
            e.row.provisional -> R.string.shift_waiting_maybe
            visits -> R.string.shift_at_job
            else -> R.string.shift_waiting
        }
        SegmentKind.OFF_SHIFT -> R.string.shift_off
        SegmentKind.AT_JOB -> R.string.shift_at_job_still
    }
}

private fun motionLabel(m: Motion) = when (m) {
    Motion.VEHICLE -> R.string.shift_motion_vehicle
    Motion.WALKING -> R.string.shift_motion_walking
    Motion.STATIONARY -> R.string.shift_motion_still
}

internal fun granted(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

internal fun located(context: Context) =
    granted(context, Manifest.permission.ACCESS_FINE_LOCATION) || granted(context, Manifest.permission.ACCESS_COARSE_LOCATION)

private fun needsNotify(context: Context) =
    Build.VERSION.SDK_INT >= 33 && !granted(context, Manifest.permission.POST_NOTIFICATIONS)
