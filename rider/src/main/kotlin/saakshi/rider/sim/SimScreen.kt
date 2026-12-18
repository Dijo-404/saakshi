package saakshi.rider.sim

import android.annotation.SuppressLint
import android.content.Intent
import android.provider.Settings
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
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import saakshi.rider.R

@SuppressLint("MissingPermission")
@Composable
fun SimScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val poster = remember { Poster(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var allowed by remember { mutableStateOf(poster.allowed()) }
    var sending by remember { mutableStateOf(false) }
    val send = { s: Sample -> if (poster.allowed()) poster.send(s) }
    BackHandler(onBack = onBack)
    LifecycleResumeEffect(Unit) {
        allowed = poster.allowed()
        onPauseOrDispose {}
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onBack) { Text(stringResource(R.string.sim_back)) }
        Text(stringResource(R.string.sim_title), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.sim_intro))
        if (!allowed) {
            Button(
                {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                },
                Modifier.fillMaxWidth().height(72.dp),
            ) { Text(stringResource(R.string.sim_allow_notifications)) }
            return@Column
        }
        Button({ send(poster.samples.first { it.id == "n01" }) }, Modifier.fillMaxWidth().height(72.dp)) {
            Text(stringResource(R.string.sim_send_sample))
        }
        OutlinedButton(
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
        HorizontalDivider()
        LazyColumn {
            items(poster.samples, key = { it.id }) { s ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${s.id} · ${platform(s.pkg)}", style = MaterialTheme.typography.labelMedium)
                        Text(s.title, fontWeight = FontWeight.Bold)
                        Text(s.text, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton({ send(s) }) { Text(stringResource(R.string.sim_send)) }
                }
            }
        }
    }
}
