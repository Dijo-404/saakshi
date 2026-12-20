package saakshi.rider.onboarding

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import saakshi.rider.Graph
import saakshi.rider.R
import saakshi.rider.role.Role
import saakshi.rider.settings.Language
import saakshi.rider.settings.WorkProfiles
import saakshi.rider.shift.KeepScreen
import saakshi.rider.ui.Cta
import saakshi.rider.ui.Ghost
import saakshi.rider.ui.Link
import saakshi.rider.ui.Wire
import saakshi.rider.ui.openSettings
import saakshi.rider.ui.tokens
import androidx.compose.ui.semantics.Role as SemanticsRole

private val LANGUAGES = listOf(
    "en" to R.string.settings_lang_en,
    "ta" to R.string.settings_lang_ta,
    "hi" to R.string.settings_lang_hi,
)

private val BIG = Modifier.fillMaxWidth().heightIn(min = 56.dp)

@Composable
fun Onboarding(graph: Graph, fixed: Role? = null, onDone: (Role) -> Unit) {
    var role by rememberSaveable { mutableStateOf(fixed) }
    val all = steps(Build.VERSION.SDK_INT, role, riderOnly = fixed != null)
    var step by rememberSaveable { mutableStateOf(all.first()) }
    var keep by rememberSaveable { mutableStateOf(false) }
    val next = { all.after(step)?.let { step = it } ?: onDone(role ?: Role.RIDER) }
    all.before(step)?.let { BackHandler { step = it } }
    Scaffold { pad ->
        Box(Modifier.padding(pad)) {
            if (keep) {
                KeepScreen { keep = false }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (step == all.first()) Wire(Modifier.fillMaxWidth().height(180.dp))
                    Text(
                        stringResource(R.string.onboarding_progress, all.indexOf(step) + 1, all.size),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    when (step) {
                        Step.LANGUAGE -> Languages(graph, next)
                        Step.ROLE -> Roles(role, { role = it }, next)
                        Step.WORK -> Work(graph, next)
                        Step.LOCATION -> Location(next)
                        Step.NOTIFY -> Notify(next)
                        Step.ACCESS -> Access(next)
                        Step.MIC -> Mic(next)
                        Step.KEEP -> Keep({ keep = true }, next)
                    }
                }
            }
        }
    }
}

@Composable
private fun Languages(graph: Graph, next: () -> Unit) {
    val activity = LocalActivity.current
    val current = graph.prefs.language.ifEmpty { LocalConfiguration.current.locales[0].language }
    Title(R.string.onboarding_language_title)
    LANGUAGES.forEach { (tag, name) ->
        Row(
            BIG.selectable(tag == current, role = SemanticsRole.RadioButton) {
                activity?.let { Language.set(it, graph.prefs, tag) }
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(tag == current, onClick = null)
            Text(stringResource(name), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleLarge)
        }
    }
    Cta(next, BIG) { Text(stringResource(R.string.onboarding_next)) }
}

@Composable
private fun Roles(role: Role?, pick: (Role) -> Unit, next: () -> Unit) {
    Title(R.string.onboarding_role_title)
    Text(stringResource(R.string.onboarding_role_why))
    Role.offered().forEach { r ->
        Row(
            BIG.selectable(r == role, role = SemanticsRole.RadioButton) { pick(r) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(r == role, onClick = null)
            Column(Modifier.padding(start = 12.dp)) {
                Text(stringResource(r.label), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(r.about), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    Cta(next, BIG, enabled = role != null) { Text(stringResource(R.string.onboarding_next)) }
}

@Composable
private fun Work(graph: Graph, next: () -> Unit) {
    var current by remember { mutableStateOf(graph.prefs.work) }
    Title(R.string.work_title)
    Text(stringResource(R.string.work_why))
    WorkProfiles(current) {
        graph.prefs.work = it
        current = it
    }
    Cta(next, BIG) { Text(stringResource(R.string.onboarding_next)) }
}

@Composable
private fun Location(next: () -> Unit) {
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { next() }
    val on = granted { allowed(it, Manifest.permission.ACCESS_FINE_LOCATION) || allowed(it, Manifest.permission.ACCESS_COARSE_LOCATION) }
    Ask(R.string.onboarding_location_title, R.string.onboarding_location_why, R.string.onboarding_location_allow, on, next) {
        ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
}

@SuppressLint("InlinedApi")
@Composable
private fun Notify(next: () -> Unit) {
    val ask = rememberLauncherForActivityResult(RequestPermission()) { next() }
    val on = granted { allowed(it, Manifest.permission.POST_NOTIFICATIONS) }
    Ask(R.string.onboarding_notify_title, R.string.onboarding_notify_why, R.string.onboarding_notify_allow, on, next) {
        ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@Composable
private fun Access(next: () -> Unit) {
    val context = LocalContext.current
    val on = granted { it.packageName in NotificationManagerCompat.getEnabledListenerPackages(it) }
    Ask(
        R.string.onboarding_access_title,
        R.string.onboarding_access_why,
        R.string.onboarding_access_allow,
        on,
        next,
        hint = {
            Text(stringResource(R.string.onboarding_access_steps))
            if (Build.VERSION.SDK_INT >= 33) {
                Text(stringResource(R.string.onboarding_access_restricted))
                Ghost(
                    {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                        )
                    },
                    BIG,
                ) { Text(stringResource(R.string.onboarding_app_info)) }
            }
        },
    ) { context.openSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
}

@Composable
private fun Mic(next: () -> Unit) {
    val ask = rememberLauncherForActivityResult(RequestPermission()) { next() }
    val on = granted { allowed(it, Manifest.permission.RECORD_AUDIO) }
    Ask(R.string.onboarding_mic_title, R.string.onboarding_mic_why, R.string.onboarding_mic_allow, on, next) {
        ask.launch(Manifest.permission.RECORD_AUDIO)
    }
}

@Composable
private fun Keep(open: () -> Unit, next: () -> Unit) {
    Title(R.string.onboarding_keep_title)
    Text(stringResource(R.string.onboarding_keep_why), style = MaterialTheme.typography.bodyLarge)
    Ghost(open, BIG) { Text(stringResource(R.string.onboarding_keep_open)) }
    Cta(next, BIG) { Text(stringResource(R.string.onboarding_finish)) }
}

@Composable
private fun Ask(
    @StringRes title: Int,
    @StringRes why: Int,
    @StringRes allow: Int,
    on: Boolean,
    next: () -> Unit,
    hint: @Composable () -> Unit = {},
    onAllow: () -> Unit,
) {
    Title(title)
    Text(stringResource(why), style = MaterialTheme.typography.bodyLarge)
    if (on) {
        Text(
            stringResource(R.string.onboarding_allowed),
            color = tokens.success,
            fontWeight = FontWeight.Bold,
        )
        Cta(next, BIG) { Text(stringResource(R.string.onboarding_next)) }
    } else {
        Cta(onAllow, BIG) { Text(stringResource(allow)) }
        hint()
        Link(next, BIG) { Text(stringResource(R.string.onboarding_skip)) }
    }
}

@Composable
private fun Title(@StringRes text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.headlineMedium)
}

@Composable
private fun granted(check: (Context) -> Boolean): Boolean {
    val context = LocalContext.current
    var on by remember { mutableStateOf(check(context)) }
    LifecycleResumeEffect(Unit) {
        on = check(context)
        onPauseOrDispose {}
    }
    return on
}

private fun allowed(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
