package saakshi.rider.sim

import android.annotation.SuppressLint
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import saakshi.rider.R
import saakshi.rider.earnings.sampleBankSms
import saakshi.rider.earnings.saveBankSms
import saakshi.rider.graph
import saakshi.rider.ui.Cta
import saakshi.rider.ui.Dots
import saakshi.rider.ui.Ghost
import saakshi.rider.ui.Link
import saakshi.rider.ui.openSettings

@SuppressLint("MissingPermission")
@Composable
fun SimScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val poster = remember { Poster(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val graph = context.graph
    var allowed by remember { mutableStateOf(poster.allowed()) }
    var sending by remember { mutableStateOf(false) }
    val send = { s: Sample ->
        if (poster.allowed()) {
            poster.send(s)
            Toast.makeText(context, R.string.sim_sent, Toast.LENGTH_SHORT).show()
        }
    }
    BackHandler(onBack = onBack)
    LifecycleResumeEffect(Unit) {
        allowed = poster.allowed()
        onPauseOrDispose {}
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Link(onBack) { Text(stringResource(R.string.sim_back)) }
        Text(stringResource(R.string.sim_title), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.sim_intro))
        FakeLocation()
        if (!allowed) {
            Cta(
                {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                },
                Modifier.fillMaxWidth().height(72.dp),
            ) { Text(stringResource(R.string.sim_allow_notifications)) }
            return@Column
        }
        Cta({ send(poster.samples.first { it.id == "n01" }) }, Modifier.fillMaxWidth().height(72.dp)) {
            Text(stringResource(R.string.sim_send_sample))
        }
        Ghost(
            {
                sending = true
                scope.launch {
                    poster.samples.forEach { send(it); delay(1_000) }
                    sending = false
                }
            },
            Modifier.fillMaxWidth(),
            enabled = !sending,
        ) { Text(stringResource(if (sending) R.string.sim_sending else R.string.sim_send_all)) }
        Ghost(
            {
                scope.launch {
                    val result = withContext(Dispatchers.IO) { saveBankSms(graph, sampleBankSms(System.currentTimeMillis()), demo = true) }
                    Toast.makeText(context, result, Toast.LENGTH_SHORT).show()
                }
            },
            Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.sim_send_bank)) }
        Text(stringResource(R.string.sim_bank_why), style = MaterialTheme.typography.bodySmall)
        Dots()
        LazyColumn {
            items(poster.samples, key = { it.id }) { s ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${s.id} · ${platform(s.pkg)}", style = MaterialTheme.typography.labelMedium)
                        Text(s.title, fontWeight = FontWeight.Bold)
                        Text(s.text, style = MaterialTheme.typography.bodySmall)
                    }
                    Link({ send(s) }) { Text(stringResource(R.string.sim_send)) }
                }
            }
        }
    }
}

@Composable
private fun FakeLocation() {
    val context = LocalContext.current
    val on by Mock.on.collectAsStateWithLifecycle()
    var blocked by remember { mutableStateOf(false) }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) { want ->
                    if (want) blocked = !Mock.start(context.applicationContext) else Mock.stop(context.applicationContext)
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.sim_mock_title), Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Switch(on, onCheckedChange = null)
            }
            Text(stringResource(if (on) R.string.sim_mock_on else R.string.sim_mock_why), style = MaterialTheme.typography.bodySmall)
            if (blocked && !on) {
                Text(stringResource(R.string.sim_mock_setup), color = MaterialTheme.colorScheme.error)
                Link({ context.openSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) }) {
                    Text(stringResource(R.string.sim_mock_open))
                }
            }
        }
    }
}
