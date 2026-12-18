package saakshi.check

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var incoming by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) incoming = intent
        addOnNewIntentListener { incoming = it }
        val check = Check(applicationContext)
        setContent {
            MaterialTheme(lightColorScheme(primary = Color(0xFF1F6F4A))) {
                Surface(Modifier.fillMaxSize().safeDrawingPadding()) {
                    Column {
                        if (BuildConfig.DEBUG && pins(BuildConfig.RIDER_CERT_SHA256).isEmpty()) {
                            Text(
                                stringResource(R.string.dev_unpinned),
                                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(8.dp),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                            )
                        }
                        App(check)
                    }
                }
            }
        }
    }

    @Composable
    private fun App(check: Check) {
        var input by rememberSaveable { mutableStateOf<String?>(null) }
        var scanning by rememberSaveable { mutableStateOf(false) }

        LaunchedEffect(incoming) {
            val shared = incoming ?: return@LaunchedEffect
            readShared(shared)?.let { input = it; scanning = false }
            // Cleared after the read: changing the key earlier cancels this effect mid-read.
            incoming = null
        }

        val text = input
        when {
            text != null -> {
                val outcome by produceState<Outcome?>(null, text) { value = check.run(text) }
                BackHandler { input = null }
                Result(outcome) { input = null }
            }
            scanning -> {
                BackHandler { scanning = false }
                Scan { input = it; scanning = false }
            }
            else -> Home(onScan = { scanning = true }, onInput = { input = it })
        }
    }

    @Composable
    private fun Home(onScan: () -> Unit, onInput: (String) -> Unit) {
        var paste by rememberSaveable { mutableStateOf("") }
        val scope = rememberCoroutineScope()
        val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) scope.launch { readUri(uri)?.let(onInput) }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.intro))
            Button(onScan, Modifier.fillMaxWidth().height(72.dp)) { Text(stringResource(R.string.scan_qr)) }
            OutlinedButton({ open.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.open_file))
            }
            OutlinedTextField(
                paste,
                { paste = it },
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.paste_hint)) },
                minLines = 3,
                maxLines = 6,
            )
            OutlinedButton({ onInput(paste) }, Modifier.fillMaxWidth(), enabled = paste.isNotBlank()) {
                Text(stringResource(R.string.verify))
            }
        }
    }

    @Composable
    private fun Scan(onCode: (String) -> Unit) {
        var granted by remember { mutableStateOf(hasCamera()) }
        var denied by rememberSaveable { mutableStateOf(false) }
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            granted = it
            denied = !it
        }
        if (granted) {
            Column(Modifier.fillMaxSize()) {
                Text(stringResource(R.string.point_camera), Modifier.padding(16.dp))
                Scanner(onCode, Modifier.fillMaxSize())
            }
            return
        }
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.camera_why))
            if (denied) Text(stringResource(R.string.camera_denied), color = MaterialTheme.colorScheme.error)
            Button({ ask.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.allow_camera))
            }
        }
    }

    private fun hasCamera() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private suspend fun readShared(intent: Intent): String? = when (intent.action) {
        Intent.ACTION_VIEW -> intent.data?.let { readUri(it) }
        Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            ?.let { readUri(it) } ?: intent.getStringExtra(Intent.EXTRA_TEXT)?.take(MAX_CHARS)
        else -> null
    }

    // A passport file is a few KB; the cap keeps a wrong file from exhausting memory or the saved state.
    private suspend fun readUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            contentResolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(MAX_CHARS)
                var n = 0
                while (n < MAX_CHARS) {
                    val read = stream.read(buf, n, MAX_CHARS - n)
                    if (read < 0) break
                    n += read
                }
                buf.decodeToString(0, n)
            }
        }.getOrNull()
    }

    private companion object {
        const val MAX_CHARS = 128 * 1024
    }
}
