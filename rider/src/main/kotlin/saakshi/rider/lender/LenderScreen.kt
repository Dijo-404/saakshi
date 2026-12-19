package saakshi.rider.lender

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch
import saakshi.rider.R
import saakshi.rider.ui.Card
import saakshi.rider.ui.Cta
import saakshi.rider.ui.Ghost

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
            Scan(onCancel = { scanning = false }) { input = it; scanning = false }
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
        Cta(onScan, Modifier.fillMaxWidth().height(72.dp)) { Text(stringResource(R.string.lender_scan_qr)) }
        Ghost({ open.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) {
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
        Ghost({ onInput(paste) }, Modifier.fillMaxWidth(), enabled = paste.isNotBlank()) {
            Text(stringResource(R.string.lender_verify))
        }
        History(check)
    }
}

@Composable
private fun Scan(onCancel: () -> Unit, onCode: (String) -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var denied by rememberSaveable { mutableStateOf(false) }
    // After a second refusal Android stops asking; only Settings can turn the camera back on.
    var blocked by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        denied = !it
        blocked = !it && activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == false
    }
    LifecycleResumeEffect(Unit) {
        granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        onPauseOrDispose {}
    }
    if (granted) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.lender_point_camera))
            Box(Modifier.weight(1f).fillMaxWidth().clip(Card), contentAlignment = Alignment.Center) {
                Scanner(onCode, Modifier.fillMaxSize())
                Box(Modifier.fillMaxWidth(0.7f).aspectRatio(1f).border(3.dp, Color.White, Card))
            }
            Ghost(onCancel, Modifier.fillMaxWidth()) { Text(stringResource(R.string.lender_cancel)) }
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.lender_camera_why))
        if (denied) Text(stringResource(if (blocked) R.string.lender_camera_blocked else R.string.lender_camera_denied), color = MaterialTheme.colorScheme.error)
        if (blocked) {
            Cta({ context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.lender_camera_settings))
            }
        } else {
            Cta({ ask.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.lender_allow_camera))
            }
        }
        Ghost(onCancel, Modifier.fillMaxWidth()) { Text(stringResource(R.string.lender_cancel)) }
    }
}
