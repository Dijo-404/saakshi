package saakshi.rider.logger

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import saakshi.rider.Graph
import saakshi.rider.R

@Composable
fun LoggerScreen(graph: Graph, onBack: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    val running by LogService.running.collectAsState()
    val rows by LogService.rows.collectAsState()
    val label by LogService.label.collectAsState()
    val position by LogService.position.collectAsState()
    val vehicle by LogService.vehicle.collectAsState()
    var phoneId by rememberSaveable { mutableStateOf(Build.MODEL.lowercase()) }
    var person by rememberSaveable { mutableStateOf("P1") }
    var notes by rememberSaveable { mutableStateOf("") }
    val session = Session(phoneId.trim(), person.trim(), notes.trim())
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true || result[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
            LogService.start(context, session)
        }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onBack) { Text(stringResource(R.string.logger_back)) }
        Text(stringResource(R.string.logger_title), style = MaterialTheme.typography.headlineSmall)

        Label.entries.forEach {
            val pick = { LogService.label(it) }
            val big = Modifier.fillMaxWidth().height(72.dp).semantics { selected = it == label }
            if (it == label) Button(pick, big) { Text(stringResource(labelText(it)), style = MaterialTheme.typography.titleLarge) }
            else OutlinedButton(pick, big) { Text(stringResource(labelText(it)), style = MaterialTheme.typography.titleLarge) }
        }

        Text(stringResource(R.string.logger_position))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Position.entries.forEach {
                FilterChip(it == position, { LogService.position(it) }, { Text(stringResource(positionText(it))) })
            }
        }
        Text(stringResource(R.string.logger_vehicle))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Vehicle.entries.forEach {
                FilterChip(it == vehicle, { LogService.vehicle(it) }, { Text(stringResource(vehicleText(it))) })
            }
        }

        OutlinedTextField(phoneId, { phoneId = it }, Modifier.fillMaxWidth(), enabled = !running, label = { Text(stringResource(R.string.logger_phone)) })
        OutlinedTextField(person, { person = it }, Modifier.fillMaxWidth(), enabled = !running, label = { Text(stringResource(R.string.logger_person)) })
        OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth(), enabled = !running, label = { Text(stringResource(R.string.logger_notes)) })

        if (running) {
            Text(stringResource(R.string.logger_rows, rows))
            Button({ LogService.stop(context) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.logger_stop)) }
        } else {
            Button({ ask.launch(permissions()) }, Modifier.fillMaxWidth(), enabled = session.phoneId.isNotEmpty()) {
                Text(stringResource(R.string.logger_start))
            }
            OutlinedButton({ export(context) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.logger_export)) }
        }
    }
}

private fun permissions() = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

private fun export(context: Context) {
    val csv = LogService.dir(context).listFiles { f -> f.extension == "csv" }?.maxByOrNull { it.lastModified() } ?: return
    val uris = listOf(csv, csv.resolveSibling(csv.nameWithoutExtension + ".json")).filter { it.exists() }
        .map { FileProvider.getUriForFile(context, "${context.packageName}.files", it) }
    val send = Intent(Intent.ACTION_SEND_MULTIPLE)
        .setType("text/*")
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(csv.name, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    context.startActivity(Intent.createChooser(send, context.getString(R.string.logger_export)))
}

private fun labelText(l: Label) = when (l) {
    Label.VEHICLE -> R.string.logger_vehicle_label
    Label.WALKING -> R.string.logger_walking
    Label.STATIONARY -> R.string.logger_stationary
}

private fun positionText(p: Position) = when (p) {
    Position.POCKET -> R.string.logger_pocket
    Position.HOLDER -> R.string.logger_holder
    Position.BAG -> R.string.logger_bag
    Position.HAND -> R.string.logger_hand
}

private fun vehicleText(v: Vehicle) = when (v) {
    Vehicle.BIKE -> R.string.logger_bike
    Vehicle.SCOOTER -> R.string.logger_scooter
    Vehicle.AUTO_CAR -> R.string.logger_auto_car
    Vehicle.BUS -> R.string.logger_bus
}
