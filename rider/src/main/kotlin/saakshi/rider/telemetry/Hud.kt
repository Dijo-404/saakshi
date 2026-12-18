package saakshi.rider.telemetry

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import saakshi.rider.R

private val SOURCES = listOf("classifier", "llm", "stt")

@Composable
fun Hud(modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { Stats.sample(context) } }

    val latest by Telemetry.latest.collectAsStateWithLifecycle()
    val stats by Stats.latest.collectAsStateWithLifecycle()
    val cpu by Telemetry.forceCpu.collectAsStateWithLifecycle()
    val dash = stringResource(R.string.hud_none)
    val style = MaterialTheme.typography.labelSmall

    Surface(
        modifier.fillMaxWidth().padding(8.dp),
        color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.8f),
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = MaterialTheme.shapes.small,
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            SOURCES.forEach { source ->
                val r = latest[source]
                Text(
                    if (r == null) stringResource(R.string.hud_source_none, source, dash)
                    else stringResource(R.string.hud_source, source, r.latencyMs, r.accelerator),
                    style = style,
                )
            }
            Text(stringResource(R.string.hud_tokens, latest["llm"]?.tokensPerSec?.toString() ?: dash), style = style)
            val s = stats
            Text(
                stringResource(
                    R.string.hud_device,
                    s?.cpuPercent?.toString() ?: dash,
                    s?.batteryTenthsC?.let { "%.1f".format(it / 10.0) } ?: dash,
                    s?.thermal?.toString() ?: dash,
                    s?.headroom?.takeUnless { it.isNaN() }?.let { "%.2f".format(it) } ?: dash,
                ),
                style = style,
            )
            Row(
                Modifier.fillMaxWidth().toggleable(cpu, role = Role.Switch, onValueChange = Telemetry::setForceCpu),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.hud_force_cpu), style = style)
                Spacer(Modifier.weight(1f))
                Switch(cpu, onCheckedChange = null)
            }
        }
    }
}
