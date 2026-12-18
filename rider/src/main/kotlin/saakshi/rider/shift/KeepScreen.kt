package saakshi.rider.shift

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import saakshi.rider.R
import saakshi.rider.ui.openSettings

private val OEMS = listOf(
    R.string.keep_vivo_title to R.string.keep_vivo,
    R.string.keep_xiaomi_title to R.string.keep_xiaomi,
    R.string.keep_oppo_title to R.string.keep_oppo,
    R.string.keep_samsung_title to R.string.keep_samsung,
)

@Composable
fun KeepScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onBack) { Text(stringResource(R.string.keep_back)) }
        Text(stringResource(R.string.keep_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.keep_intro))
        Button(
            {
                val ask = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", context.packageName, null))
                try {
                    context.startActivity(ask)
                } catch (e: ActivityNotFoundException) {
                    context.openSettings(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                }
            },
            Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.keep_battery)) }
        OEMS.forEach { (title, steps) ->
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(steps))
        }
    }
}
