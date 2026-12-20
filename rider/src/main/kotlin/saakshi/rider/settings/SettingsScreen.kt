package saakshi.rider.settings

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import saakshi.rider.BuildConfig
import saakshi.rider.Graph
import saakshi.rider.R
import saakshi.rider.backup.BackupSection
import saakshi.rider.lender.Check
import saakshi.rider.logger.LogService
import saakshi.rider.logger.LoggerScreen
import saakshi.rider.models.ModelsScreen
import saakshi.rider.role.Lock
import saakshi.rider.role.NoLock
import saakshi.rider.role.Perm
import saakshi.rider.role.RolePicker
import saakshi.rider.shift.KeepScreen
import saakshi.rider.shift.ShiftService
import saakshi.rider.shift.Tile
import saakshi.rider.shift.Transitions
import saakshi.rider.sim.SimScreen
import saakshi.rider.telemetry.Telemetry
import saakshi.rider.ui.Cta
import saakshi.rider.ui.Dots
import saakshi.rider.ui.Ghost
import saakshi.rider.ui.Light
import saakshi.rider.ui.Link
import saakshi.rider.ui.Round
import saakshi.shared.scoring.Fuel
import saakshi.rider.role.Role as AppRole

private enum class Sub { LOGGER, KEEP, MODELS, SIM }

private val LANGUAGES = listOf(
    "en" to R.string.settings_lang_en,
    "ta" to R.string.settings_lang_ta,
    "hi" to R.string.settings_lang_hi,
)

@Composable
fun SettingsScreen(graph: Graph, role: AppRole, onRole: (AppRole) -> Unit, check: Check) {
    var sub by rememberSaveable { mutableStateOf<Sub?>(null) }
    val back = { sub = null }
    when (sub) {
        Sub.LOGGER -> {
            BackHandler(onBack = back)
            LoggerScreen(graph, back)
        }
        Sub.KEEP -> {
            BackHandler(onBack = back)
            KeepScreen(back)
        }
        Sub.MODELS -> ModelsScreen(back)
        Sub.SIM -> SimScreen(back)
        null -> Main(graph, role, onRole, check) { sub = it }
    }
}

@Composable
private fun Main(graph: Graph, role: AppRole, onRole: (AppRole) -> Unit, check: Check, open: (Sub) -> Unit) {
    var wiped by remember { mutableIntStateOf(0) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Languages(graph)
        Dots()
        Roles(role, onRole)
        AppLock(graph, role.can(Perm.RIDE))
        Dots()
        if (role.can(Perm.SIMULATE)) {
            Ghost({ open(Sub.SIM) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.sim_title)) }
        }
        if (BuildConfig.TOOLS && role.can(Perm.RIDE)) {
            Demo(graph)
            Dots()
            Tools()
            Dots()
        }
        if (role.can(Perm.RIDE)) {
            // Re-read after Delete my data, which clears the fuel rate and turns the suggestion off.
            key(wiped) {
                Work(graph)
                Dots()
                FuelRate(graph)
                SuggestShift(graph)
            }
            Dots()
            if (BuildConfig.LOGGER) {
                Ghost({ open(Sub.LOGGER) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_logger)) }
            }
            Ghost({ open(Sub.MODELS) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_models)) }
            Ghost({ open(Sub.KEEP) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_keep)) }
            if (Build.VERSION.SDK_INT >= 33) AddTile()
            Dots()
            BackupSection(graph, busy(graph))
            Dots()
            Delete(graph) { wiped++ }
        }
        if (role.can(Perm.VERIFY)) {
            Forget(check)
            ClearHistory(check, role.can(Perm.RIDE))
        }
    }
}

@Composable
private fun Roles(role: AppRole, onRole: (AppRole) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Text(stringResource(R.string.role_section), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.role_current, stringResource(role.label)))
    Ghost({ picking = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.role_switch)) }
    if (picking) RolePicker(role, onRole) { picking = false }
}

@Composable
private fun AppLock(graph: Graph, rider: Boolean) {
    val activity = LocalActivity.current
    var on by remember { mutableStateOf(graph.prefs.appLock) }
    var noLock by remember { mutableStateOf(false) }
    val confirmOff = stringResource(R.string.lock_confirm_off)
    if (noLock) NoLock { noLock = false }
    Toggle(R.string.lock_setting, on) { want ->
        val a = activity ?: return@Toggle
        when {
            want && !Lock.secure(a) -> noLock = true
            want -> { graph.prefs.appLock = true; on = true }
            else -> Lock.ask(a, confirmOff) { graph.prefs.appLock = false; on = false }
        }
    }
    Text(stringResource(if (rider) R.string.lock_setting_note else R.string.lock_setting_note_lender), style = MaterialTheme.typography.bodySmall)
}

@RequiresApi(33)
@Composable
private fun AddTile() {
    val context = LocalContext.current
    var added by remember { mutableStateOf(false) }
    val label = stringResource(R.string.tile_label)
    Ghost(
        {
            context.getSystemService(StatusBarManager::class.java).requestAddTileService(
                ComponentName(context, Tile::class.java),
                label,
                Icon.createWithResource(context, R.drawable.ic_shift),
                context.mainExecutor,
            ) { result ->
                added = result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                    result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
            }
        },
        Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.tile_add)) }
    Text(stringResource(if (added) R.string.tile_added else R.string.tile_add_note), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Forget(check: Check) {
    var done by remember { mutableStateOf(false) }
    Ghost({ check.forget(); done = true }, Modifier.fillMaxWidth(), enabled = !done) {
        Text(stringResource(R.string.lender_forget))
    }
    Text(stringResource(R.string.lender_forget_note), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun ClearHistory(check: Check, rider: Boolean) {
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    Ghost({ asking = true }, Modifier.fillMaxWidth(), enabled = !done) {
        Text(stringResource(R.string.history_clear))
    }
    Text(stringResource(if (done) R.string.history_cleared else if (rider) R.string.history_note else R.string.history_note_lender), style = MaterialTheme.typography.bodySmall)
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.history_clear)) },
            text = { Text(stringResource(if (rider) R.string.history_clear_confirm else R.string.history_clear_confirm_lender)) },
            confirmButton = {
                Link({
                    asking = false
                    scope.launch {
                        check.clearHistory()
                        done = true
                    }
                }) { Text(stringResource(R.string.history_clear_yes), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { Link({ asking = false }) { Text(stringResource(R.string.settings_cancel)) } },
        )
    }
}

@Composable
private fun Languages(graph: Graph) {
    val activity = LocalActivity.current
    val current = graph.prefs.language.ifEmpty { LocalConfiguration.current.locales[0].language }
    Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleMedium)
    LANGUAGES.forEach { (tag, name) ->
        Row(
            Modifier
                .fillMaxWidth()
                .selectable(tag == current, role = Role.RadioButton) {
                    activity?.let { Language.set(it, graph.prefs, tag) }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(tag == current, onClick = null)
            Text(stringResource(name), Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun Demo(graph: Graph) {
    val scope = rememberCoroutineScope()
    val replay by graph.replay.state.collectAsStateWithLifecycle()
    var loading by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }

    Text(stringResource(R.string.settings_demo), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.settings_demo_note), style = MaterialTheme.typography.bodySmall)
    if (replay.running) {
        // Above the button, so it is not hidden behind the tab bar.
        Text(stringResource(R.string.settings_replay_progress, replay.percent))
        LinearProgressIndicator(
            { replay.percent / 100f },
            Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
    Cta({ graph.replay.start(20) }, Modifier.fillMaxWidth(), enabled = !replay.running) {
        Text(stringResource(R.string.settings_replay))
    }
    Ghost(
        {
            loading = true
            scope.launch {
                graph.replay.loadHistory()
                loading = false
                loaded = true
            }
        },
        Modifier.fillMaxWidth(),
        enabled = !loading,
    ) { Text(stringResource(R.string.settings_history)) }
    if (loaded) Text(stringResource(R.string.settings_history_done))
}

@Composable
private fun Work(graph: Graph) {
    var current by remember { mutableStateOf(graph.prefs.work) }
    Text(stringResource(R.string.work_title), style = MaterialTheme.typography.titleMedium)
    WorkProfiles(current) {
        graph.prefs.work = it
        current = it
    }
    Text(stringResource(R.string.work_note), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun FuelRate(graph: Graph) {
    var text by rememberSaveable { mutableStateOf(Fuel.format(graph.prefs.fuelPaisePerKm)) }
    val parsed = Fuel.parse(text)
    Text(stringResource(R.string.payload_fuel_title), style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(
        text,
        { value ->
            text = value.take(8)
            Fuel.parse(text)?.let { graph.prefs.fuelPaisePerKm = it }
        },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.payload_fuel_setting)) },
        isError = parsed == null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
    Text(
        stringResource(if (parsed == null) R.string.payload_fuel_invalid else R.string.payload_fuel_setting_note),
        style = MaterialTheme.typography.bodySmall,
        color = if (parsed == null) MaterialTheme.colorScheme.error else Color.Unspecified,
    )
}

@Composable
private fun Tools() {
    val hud by Telemetry.hud.collectAsStateWithLifecycle()
    val cpu by Telemetry.forceCpu.collectAsStateWithLifecycle()
    Toggle(R.string.settings_hud, hud, set = Telemetry::setHud)
    Toggle(R.string.settings_force_cpu, cpu, set = Telemetry::setForceCpu)
}

@Composable
internal fun Toggle(@StringRes label: Int, on: Boolean, enabled: Boolean = true, set: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = set),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(on, onCheckedChange = null, enabled = enabled)
    }
}

/** A shift, replay or logger is writing rows. */
@Composable
private fun busy(graph: Graph): Boolean {
    val shift by ShiftService.running.collectAsStateWithLifecycle()
    val replay by graph.replay.state.collectAsStateWithLifecycle()
    val logging by LogService.running.collectAsStateWithLifecycle()
    return shift || replay.running || logging
}

@Composable
private fun Delete(graph: Graph, onWiped: () -> Unit) {
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val busy = busy(graph)

    Button(
        { asking = true },
        Modifier.fillMaxWidth(),
        enabled = !busy,
        shape = Round,
        colors = ButtonDefaults.buttonColors(containerColor = Light.error, contentColor = Color.White),
    ) { Text(stringResource(R.string.settings_delete)) }
    if (busy) Text(stringResource(R.string.settings_delete_busy), style = MaterialTheme.typography.bodySmall)
    if (done) Text(stringResource(R.string.settings_deleted))
    if (asking && !busy) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.settings_delete)) },
            text = { Text(stringResource(R.string.settings_delete_confirm)) },
            confirmButton = {
                Link({
                    asking = false
                    scope.launch {
                        graph.records.withLock {
                            withContext(Dispatchers.IO) {
                                graph.store.wipe()
                                graph.issuer.last.value = null
                                graph.signer.reset()
                                graph.prefs.wipe()
                                Transitions.sync(graph.app)
                                graph.app.cacheDir.resolve("share").deleteRecursively()
                                graph.app.filesDir.resolve("logs").deleteRecursively()
                                graph.app.filesDir.resolve("telemetry").deleteRecursively()
                                graph.app.filesDir.resolve("eval").deleteRecursively()
                            }
                        }
                        done = true
                        onWiped()
                    }
                }) { Text(stringResource(R.string.settings_delete_yes), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { Link({ asking = false }) { Text(stringResource(R.string.settings_cancel)) } },
        )
    }
}
