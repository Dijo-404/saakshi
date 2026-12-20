package saakshi.rider.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import saakshi.rider.Graph
import saakshi.rider.R
import saakshi.rider.ui.Ghost
import saakshi.rider.ui.Link
import saakshi.rider.ui.Mark
import saakshi.shared.backup.Backup
import saakshi.shared.backup.Problem
import saakshi.shared.time.Ist

/**
 * Settings → Back up / Restore records (D53). [busy]: a shift, replay or logger is writing rows.
 * The file is picked first, then the passphrase is asked, so the passphrase never waits across another activity.
 */
@Composable
fun BackupSection(graph: Graph, busy: Boolean) {
    val vault = graph.vault
    val state by vault.state.collectAsStateWithLifecycle()
    val working = state == Outcome.Working
    var target by rememberSaveable { mutableStateOf<Uri?>(null) }
    var saving by rememberSaveable { mutableStateOf(false) }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        target = uri
        saving = true
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        target = uri
        saving = false
    }

    Text(stringResource(R.string.backup_title), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.backup_note), style = MaterialTheme.typography.bodySmall)
    if (working) LinearProgressIndicator(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
    Ghost({ create.launch("saakshi-${Ist.date(System.currentTimeMillis())}.${Backup.EXT}") }, Modifier.fillMaxWidth(), enabled = !working && !busy) {
        Text(stringResource(R.string.backup_save))
    }
    Ghost({ open.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = !working && !busy) {
        Text(stringResource(R.string.backup_restore))
    }
    if (busy) Text(stringResource(R.string.backup_busy), style = MaterialTheme.typography.bodySmall)
    when (val d = state) {
        is Outcome.Saved -> Text(stringResource(R.string.backup_saved, d.rows))
        is Outcome.Restored -> {
            if (d.demo) Mark(stringResource(R.string.backup_demo))
            Text(stringResource(R.string.backup_restored, d.added.segments, d.added.payouts, d.added.events))
            Text(stringResource(R.string.backup_resign), style = MaterialTheme.typography.bodySmall)
        }
        is Outcome.Failed -> Text(stringResource(message(d.problem)), color = MaterialTheme.colorScheme.error)
        Outcome.Working, null -> {}
    }

    val uri = target ?: return
    Passphrase(
        confirm = saving,
        onDismiss = {
            if (saving) vault.discard(uri)
            target = null
        },
    ) { pass ->
        target = null
        if (saving) vault.save(uri, pass) else vault.restore(uri, pass)
    }
}

@Composable
private fun Passphrase(confirm: Boolean, onDismiss: () -> Unit, onDone: (CharArray) -> Unit) {
    // Not rememberTextFieldState: that would put the passphrase in the saved instance state.
    val first = remember { TextFieldState() }
    val second = remember { TextFieldState() }
    val short = first.text.length < Backup.MIN_PASSPHRASE
    val mismatch = confirm && second.text.isNotEmpty() && second.text.toString() != first.text.toString()
    val ok = !short && (!confirm || second.text.toString() == first.text.toString())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (confirm) R.string.backup_save else R.string.backup_restore)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (confirm) Text(stringResource(R.string.backup_warning), color = MaterialTheme.colorScheme.error)
                // The 8-character rule sits under the field, not in the label, so the label fits on one line at large font sizes.
                Field(first, R.string.backup_passphrase, R.string.backup_short, isError = first.text.isNotEmpty() && short)
                if (confirm) Field(second, R.string.backup_again, if (mismatch) R.string.backup_mismatch else null, isError = mismatch)
            }
        },
        confirmButton = {
            Link({ onDone(first.text.toString().toCharArray()) }, enabled = ok) {
                Text(stringResource(if (confirm) R.string.backup_save_go else R.string.backup_restore_go))
            }
        },
        dismissButton = { Link(onDismiss) { Text(stringResource(R.string.settings_cancel)) } },
    )
}

@Composable
private fun Field(state: TextFieldState, label: Int, hint: Int?, isError: Boolean) {
    OutlinedSecureTextField(
        state,
        label = { Text(stringResource(label)) },
        isError = isError,
        supportingText = { hint?.let { Text(stringResource(it)) } },
    )
}

private fun message(problem: Problem?): Int = when (problem) {
    Problem.PASSPHRASE -> R.string.backup_err_passphrase
    Problem.TAMPERED -> R.string.backup_err_tampered
    Problem.NOT_GENUINE -> R.string.backup_err_genuine
    Problem.UNSUPPORTED -> R.string.backup_err_newer
    Problem.UNREADABLE -> R.string.backup_err_unreadable
    null -> R.string.backup_err_io
}
