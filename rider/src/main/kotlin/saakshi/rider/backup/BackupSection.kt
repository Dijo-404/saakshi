package saakshi.rider.backup

import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import saakshi.rider.Graph
import saakshi.rider.R
import saakshi.rider.ui.Ghost
import saakshi.rider.ui.Link
import saakshi.rider.ui.Mark
import saakshi.shared.backup.Backup
import saakshi.shared.backup.Problem
import saakshi.shared.backup.Refused
import saakshi.shared.time.Ist

private sealed interface Done {
    data class Saved(val rows: Int) : Done
    data class Restored(val r: saakshi.rider.backup.Restored) : Done
    data class Failed(val message: Int, val reason: String = "") : Done
}

/** Settings → Back up / Restore records (D53). [busy]: a shift, replay or logger is writing rows. */
@Composable
fun BackupSection(graph: Graph, busy: Boolean) {
    val vault = remember { Vault(graph) }
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf<Boolean?>(null) } // true: new backup, false: restore
    var passphrase by remember { mutableStateOf<CharArray?>(null) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var working by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<Done?>(null) }

    fun run(block: suspend () -> Done) {
        working = true
        done = null
        scope.launch {
            done = runCatching { block() }.getOrElse { failure(it) }
            passphrase?.fill(' ')
            passphrase = null
            working = false
        }
    }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val pass = passphrase ?: return@rememberLauncherForActivityResult
        if (uri == null) {
            pass.fill(' ')
            passphrase = null
            return@rememberLauncherForActivityResult
        }
        run { Done.Saved(vault.save(uri, pass)) }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        picked = uri
        asking = false
    }

    Text(stringResource(R.string.backup_title), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.backup_note), style = MaterialTheme.typography.bodySmall)
    if (working) LinearProgressIndicator(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
    Ghost({ asking = true }, Modifier.fillMaxWidth(), enabled = !working) { Text(stringResource(R.string.backup_save)) }
    Ghost({ open.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = !working && !busy) {
        Text(stringResource(R.string.backup_restore))
    }
    if (busy) Text(stringResource(R.string.backup_busy), style = MaterialTheme.typography.bodySmall)
    when (val d = done) {
        is Done.Saved -> Text(stringResource(R.string.backup_saved, d.rows))
        is Done.Restored -> {
            if (d.r.demo) Mark(stringResource(R.string.backup_demo))
            Text(stringResource(R.string.backup_restored, d.r.added.segments, d.r.added.payouts, d.r.added.events))
            Text(stringResource(R.string.backup_resign), style = MaterialTheme.typography.bodySmall)
        }
        is Done.Failed -> Text(stringResource(d.message, d.reason), color = MaterialTheme.colorScheme.error)
        null -> {}
    }

    when (asking) {
        true -> Passphrase(confirm = true, onDismiss = { asking = null }) { pass ->
            asking = null
            passphrase = pass
            val day = Ist.date(System.currentTimeMillis()).toString()
            create.launch("saakshi-$day.${Backup.EXT}")
        }
        false -> Passphrase(confirm = false, onDismiss = { asking = null; picked = null }) { pass ->
            asking = null
            val uri = picked ?: return@Passphrase
            picked = null
            passphrase = pass
            run { Done.Restored(vault.restore(uri, pass)) }
        }
        null -> {}
    }
}

@Composable
private fun Passphrase(confirm: Boolean, onDismiss: () -> Unit, onDone: (CharArray) -> Unit) {
    val first = rememberTextFieldState()
    val second = rememberTextFieldState()
    val short = first.text.length < Backup.MIN_PASSPHRASE
    val mismatch = confirm && second.text.isNotEmpty() && second.text.toString() != first.text.toString()
    val ok = !short && (!confirm || second.text.toString() == first.text.toString())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (confirm) R.string.backup_save else R.string.backup_restore)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (confirm) Text(stringResource(R.string.backup_warning), color = MaterialTheme.colorScheme.error)
                Field(first, R.string.backup_passphrase, if (first.text.isNotEmpty() && short) R.string.backup_short else null)
                if (confirm) Field(second, R.string.backup_again, if (mismatch) R.string.backup_mismatch else null)
            }
        },
        confirmButton = {
            Link({ onDone(first.text.toString().toCharArray()) }, enabled = ok) {
                Text(stringResource(if (confirm) R.string.backup_choose else R.string.backup_restore_go))
            }
        },
        dismissButton = { Link(onDismiss) { Text(stringResource(R.string.settings_cancel)) } },
    )
}

@Composable
private fun Field(state: TextFieldState, label: Int, error: Int?) {
    OutlinedSecureTextField(
        state,
        label = { Text(stringResource(label)) },
        isError = error != null,
        supportingText = { error?.let { Text(stringResource(it)) } },
    )
}

private fun failure(e: Throwable): Done.Failed {
    Log.w("Backup", "backup failed", e)
    return Done.Failed(
        when ((e as? Refused)?.problem) {
            Problem.PASSPHRASE -> R.string.backup_err_passphrase
            Problem.TAMPERED -> R.string.backup_err_tampered
            Problem.NOT_GENUINE -> R.string.backup_err_genuine
            Problem.UNSUPPORTED -> R.string.backup_err_newer
            Problem.UNREADABLE -> R.string.backup_err_unreadable
            null -> R.string.backup_err_io
        },
        (e as? Refused)?.reason?.name.orEmpty(),
    )
}
