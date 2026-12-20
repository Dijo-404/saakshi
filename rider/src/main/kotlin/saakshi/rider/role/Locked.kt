package saakshi.rider.role

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import saakshi.rider.R
import saakshi.rider.ui.Cta
import saakshi.rider.ui.Wire

@Composable
fun Locked(onUnlock: () -> Unit) {
    val activity = LocalActivity.current
    val title = stringResource(R.string.lock_prompt)
    val ask: () -> Unit = { activity?.let { Lock.ask(it, title, onUnlock) } }
    LaunchedEffect(Unit) { ask() }
    Scaffold { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Wire(Modifier.size(180.dp))
            Text(stringResource(R.string.lock_title), style = MaterialTheme.typography.headlineSmall)
            Cta({ ask() }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.lock_unlock)) }
        }
    }
}
