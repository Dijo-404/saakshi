package saakshi.rider.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import saakshi.rider.BuildConfig
import saakshi.rider.Graph
import saakshi.rider.R
import saakshi.rider.logger.LogService
import saakshi.rider.logger.LoggerScreen
import saakshi.rider.models.ModelsScreen
import saakshi.rider.shift.KeepScreen
import saakshi.rider.shift.ShiftService
import saakshi.rider.telemetry.Telemetry

private enum class Sub { LOGGER, KEEP, MODELS }

private val LANGUAGES = listOf(
    "en" to R.string.settings_lang_en,
    "ta" to R.string.settings_lang_ta,
    "hi" to R.string.settings_lang_hi,
)

@Composable
fun SettingsScreen(graph: Graph) {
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
        null -> Main(graph) { sub = it }
    }
}

@Composable
private fun Main(graph: Graph, open: (Sub) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Languages(graph)
        HorizontalDivider()
        if (BuildConfig.TOOLS) {
            Demo(graph)
            HorizontalDivider()
            Tools()
            HorizontalDivider()
        }
        if (BuildConfig.LOGGER) {
            OutlinedButton({ open(Sub.LOGGER) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_logger)) }
        }
        OutlinedButton({ open(Sub.MODELS) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_models)) }
        OutlinedButton({ open(Sub.KEEP) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_keep)) }
        HorizontalDivider()
        Delete(graph)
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
    Button({ graph.replay.start(20) }, Modifier.fillMaxWidth(), enabled = !replay.running) {
        Text(stringResource(R.string.settings_replay))
    }
    if (replay.running) {
        LinearProgressIndicator({ replay.percent / 100f }, Modifier.fillMaxWidth())
        Text(stringResource(R.string.settings_replay_progress, replay.percent))
    }
    OutlinedButton(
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
private fun Tools() {
    val hud by Telemetry.hud.collectAsStateWithLifecycle()
    val cpu by Telemetry.forceCpu.collectAsStateWithLifecycle()
    Toggle(R.string.settings_hud, hud, Telemetry::setHud)
    Toggle(R.string.settings_force_cpu, cpu, Telemetry::setForceCpu)
}

@Composable
private fun Toggle(@StringRes label: Int, on: Boolean, set: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = set),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(on, onCheckedChange = null)
    }
}

@Composable
private fun Delete(graph: Graph) {
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val shift by ShiftService.running.collectAsStateWithLifecycle()
    val replay by graph.replay.state.collectAsStateWithLifecycle()
    val logging by LogService.running.collectAsStateWithLifecycle()
    val busy = shift || replay.running || logging

    Button(
        { asking = true },
        Modifier.fillMaxWidth(),
        enabled = !busy,
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
    ) { Text(stringResource(R.string.settings_delete)) }
    if (busy) Text(stringResource(R.string.settings_delete_busy), style = MaterialTheme.typography.bodySmall)
    if (done) Text(stringResource(R.string.settings_deleted))
    if (asking && !busy) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.settings_delete)) },
            text = { Text(stringResource(R.string.settings_delete_confirm)) },
            confirmButton = {
                TextButton({
                    asking = false
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            graph.store.wipe()
                            graph.signer.reset()
                            graph.prefs.wipe()
                            graph.app.cacheDir.resolve("share").deleteRecursively()
                            graph.app.filesDir.resolve("logs").deleteRecursively()
                            graph.app.filesDir.resolve("telemetry").deleteRecursively()
                        }
                        done = true
                    }
                }) { Text(stringResource(R.string.settings_delete_yes), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.settings_cancel)) } },
        )
    }
}
