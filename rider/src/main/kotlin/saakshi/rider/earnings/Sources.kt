package saakshi.rider.earnings

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import saakshi.rider.Prefs
import saakshi.rider.R
import saakshi.shared.model.SIM_PACKAGE

fun label(pm: PackageManager, pkg: String): String = if (pkg == SIM_PACKAGE) "Payout Sim" else try {
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
} catch (e: PackageManager.NameNotFoundException) {
    pkg
}

@Composable
fun Sources(prefs: Prefs) {
    val pm = LocalContext.current.packageManager
    var sources by remember { mutableStateOf(prefs.sources) }
    var picking by remember { mutableStateOf(false) }
    val save = { next: Set<String> ->
        prefs.sources = next
        sources = next
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.earnings_sources), style = MaterialTheme.typography.titleMedium)
            if (sources.isEmpty()) Text(stringResource(R.string.earnings_no_sources))
            sources.sorted().forEach { pkg ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(remember(pkg) { label(pm, pkg) }, Modifier.weight(1f))
                    TextButton({ save(sources - pkg) }) { Text(stringResource(R.string.earnings_remove)) }
                }
            }
            OutlinedButton({ picking = true }) { Text(stringResource(R.string.earnings_add_source)) }
        }
    }
    if (picking) {
        Picker(pm, sources, onPick = { save(sources + it); picking = false }, onDismiss = { picking = false })
    }
}

@Composable
private fun Picker(pm: PackageManager, exclude: Set<String>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val own = LocalContext.current.packageName
    val apps by produceState<List<Pair<String, String>>?>(null) {
        value = withContext(Dispatchers.IO) {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                .distinctBy { it.first }
                .filter { it.first != own && it.first !in exclude }
                .sortedBy { it.second.lowercase() }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.earnings_cancel)) } },
        title = { Text(stringResource(R.string.earnings_pick_app)) },
        text = {
            val list = apps
            if (list == null) {
                CircularProgressIndicator()
            } else {
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    items(list, key = { it.first }) { (pkg, name) ->
                        Text(name, Modifier.fillMaxWidth().clickable { onPick(pkg) }.padding(vertical = 12.dp))
                    }
                }
            }
        },
    )
}
