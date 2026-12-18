package saakshi.rider.lender

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import saakshi.rider.R

@Composable
fun LenderScreen(check: Check, shared: String?, onShared: () -> Unit) {
    var input by rememberSaveable { mutableStateOf<String?>(null) }
    var scanning by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(shared) {
        if (shared == null) return@LaunchedEffect
        input = shared
        scanning = false
        onShared()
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
        else -> Home(check, onScan = { scanning = true }, onInput = { input = it })
    }
}

@Composable
private fun Home(check: Check, onScan: () -> Unit, onInput: (String) -> Unit) {
    val context = LocalContext.current
    var paste by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { readUri(context, uri)?.let(onInput) }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.lender_title), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.lender_intro))
        Button(onScan, Modifier.fillMaxWidth().height(72.dp)) { Text(stringResource(R.string.lender_scan_qr)) }
        OutlinedButton({ open.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.lender_open_file))
        }
        OutlinedTextField(
            paste,
            { paste = it },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.lender_paste_hint)) },
            minLines = 3,
            maxLines = 6,
        )
        OutlinedButton({ onInput(paste) }, Modifier.fillMaxWidth(), enabled = paste.isNotBlank()) {
            Text(stringResource(R.string.lender_verify))
        }
        History(check)
    }
}

@Composable
private fun Scan(onCode: (String) -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var denied by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        denied = !it
    }
    if (granted) {
        Column(Modifier.fillMaxSize()) {
            Text(stringResource(R.string.lender_point_camera), Modifier.padding(16.dp))
            Scanner(onCode, Modifier.fillMaxSize())
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.lender_camera_why))
        if (denied) Text(stringResource(R.string.lender_camera_denied), color = MaterialTheme.colorScheme.error)
        Button({ ask.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.lender_allow_camera))
        }
    }
}
