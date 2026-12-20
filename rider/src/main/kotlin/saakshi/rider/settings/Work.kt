package saakshi.rider.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import saakshi.rider.R
import saakshi.shared.model.WorkProfile

private val LABELS = mapOf(
    WorkProfile.DELIVERY to (R.string.work_delivery to R.string.work_delivery_about),
    WorkProfile.RIDE_HAILING to (R.string.work_ride to R.string.work_ride_about),
    WorkProfile.LOGISTICS to (R.string.work_logistics to R.string.work_logistics_about),
    WorkProfile.HOME_SERVICES to (R.string.work_home to R.string.work_home_about),
    WorkProfile.CARE_DOMESTIC to (R.string.work_care to R.string.work_care_about),
    WorkProfile.FREELANCE_ONLINE to (R.string.work_online to R.string.work_online_about),
)

@Composable
fun WorkProfiles(current: WorkProfile, pick: (WorkProfile) -> Unit) {
    WorkProfile.entries.forEach { w ->
        val (label, about) = LABELS.getValue(w)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(w == current, role = Role.RadioButton) { pick(w) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(w == current, onClick = null)
            Column(Modifier.padding(start = 12.dp)) {
                Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(about), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
