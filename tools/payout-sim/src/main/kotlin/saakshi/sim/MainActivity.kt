package saakshi.sim

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var poster: Poster
    private var allowed by mutableStateOf(false)
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = poster.allowed() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        poster = Poster(applicationContext)
        allowed = poster.allowed()
        if (!allowed && savedInstanceState == null && Build.VERSION.SDK_INT >= 33) {
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            MaterialTheme(lightColorScheme(primary = Color(0xFF1F6F4A))) {
                Surface(Modifier.fillMaxSize().safeDrawingPadding()) { Sim() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        allowed = poster.allowed()
    }

    @SuppressLint("MissingPermission")
    @Composable
    private fun Sim() {
        val scope = rememberCoroutineScope()
        var sending by remember { mutableStateOf(false) }
        val send = { s: Sample -> if (poster.allowed()) poster.send(s) }

        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.intro))
            if (!allowed) {
                Button(::allowNotifications, Modifier.fillMaxWidth().height(72.dp)) { Text(stringResource(R.string.allow_notifications)) }
                return@Column
            }
            Button({ send(poster.samples.first { it.id == "n01" }) }, Modifier.fillMaxWidth().height(72.dp)) {
                Text(stringResource(R.string.send_sample))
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
            ) { Text(stringResource(if (sending) R.string.sending else R.string.send_all)) }
            HorizontalDivider()
            LazyColumn {
                items(poster.samples, key = { it.id }) { s ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${s.id} · ${platform(s.pkg)}", style = MaterialTheme.typography.labelMedium)
                            Text(s.title, fontWeight = FontWeight.Bold)
                            Text(s.text, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton({ send(s) }) { Text(stringResource(R.string.send)) }
                    }
                }
            }
        }
    }

    private fun allowNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
    }
}
