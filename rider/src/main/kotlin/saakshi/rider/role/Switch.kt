package saakshi.rider.role

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.unit.dp
import saakshi.rider.R
import saakshi.rider.ui.Link

// Every switch goes through the phone's screen lock, so holding an unlocked app is not enough to change role.
@Composable
fun rememberSwitch(onRole: (Role) -> Unit): (Role, () -> Unit) -> Unit {
    val activity = LocalActivity.current
    var noLock by remember { mutableStateOf(false) }
    if (noLock) NoLock { noLock = false }
    val title = stringResource(R.string.role_confirm)
    return { to, after ->
        when {
            activity == null -> Unit
            !Lock.secure(activity) -> noLock = true
            else -> Lock.ask(activity, title) {
                onRole(to)
                after()
            }
        }
    }
}

@Composable
fun RolePicker(current: Role, onRole: (Role) -> Unit, onClose: () -> Unit) {
    val switch = rememberSwitch(onRole)
    val options = Role.offered().filter { it != current }
    // With one other role there is nothing to choose: preselect it.
    var choice by remember { mutableStateOf(options.singleOrNull()) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.role_pick)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { r ->
                    Row(
                        Modifier.fillMaxWidth().selectable(r == choice, role = SemanticsRole.RadioButton) { choice = r },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(r == choice, onClick = null)
                        Column(Modifier.padding(start = 8.dp)) {
                            Text(stringResource(r.label), style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(r.about), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Link({ choice?.let { switch(it, onClose) } }, enabled = choice != null) { Text(stringResource(R.string.role_switch)) }
        },
        dismissButton = { Link(onClose) { Text(stringResource(R.string.role_cancel)) } },
    )
}

@Composable
fun ToLender(onRole: (Role) -> Unit, onDismiss: () -> Unit) {
    val switch = rememberSwitch(onRole)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.role_passport_title)) },
        text = { Text(stringResource(R.string.role_passport_body)) },
        confirmButton = { Link({ switch(Role.LENDER) {} }) { Text(stringResource(R.string.role_to_lender)) } },
        dismissButton = { Link(onDismiss) { Text(stringResource(R.string.role_cancel)) } },
    )
}

@Composable
fun NoLock(onClose: () -> Unit) {
    val activity = LocalActivity.current
    AlertDialog(
        onDismissRequest = onClose,
        text = { Text(stringResource(R.string.role_no_lock)) },
        confirmButton = {
            Link({
                activity?.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                onClose()
            }) { Text(stringResource(R.string.role_set_lock)) }
        },
        dismissButton = { Link(onClose) { Text(stringResource(R.string.role_cancel)) } },
    )
}
