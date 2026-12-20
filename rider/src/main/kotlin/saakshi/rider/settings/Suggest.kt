package saakshi.rider.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import saakshi.rider.Graph
import saakshi.rider.R
import saakshi.rider.shift.Transitions

@Composable
internal fun SuggestShift(graph: Graph) {
    val context = LocalContext.current
    val available = remember { Transitions.available(context) }
    var on by remember { mutableStateOf(available && graph.prefs.suggestShift && Transitions.permitted(context)) }
    var denied by remember { mutableStateOf(false) }
    val set = { v: Boolean ->
        graph.prefs.suggestShift = v
        on = v
        Transitions.sync(context)
    }
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { result ->
        val ok = result.values.all { it }
        denied = !ok
        set(ok)
    }
    Toggle(R.string.suggest_setting, on, enabled = available) { want ->
        when {
            !want -> set(false)
            Transitions.permitted(context) -> set(true)
            else -> ask.launch(Transitions.permissions)
        }
    }
    val note = when {
        !available -> R.string.suggest_unavailable
        denied -> R.string.suggest_denied
        else -> R.string.suggest_note
    }
    Text(
        stringResource(note),
        style = MaterialTheme.typography.bodySmall,
        color = if (denied && available) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    )
}
