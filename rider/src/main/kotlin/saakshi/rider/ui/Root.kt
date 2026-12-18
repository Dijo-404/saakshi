package saakshi.rider.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import saakshi.rider.BuildConfig
import saakshi.rider.Graph
import saakshi.rider.R
import saakshi.rider.earnings.EarningsScreen
import saakshi.rider.lender.Check
import saakshi.rider.lender.LenderScreen
import saakshi.rider.passport.PassportScreen
import saakshi.rider.role.Perm
import saakshi.rider.role.Role
import saakshi.rider.role.ToLender
import saakshi.rider.settings.SettingsScreen
import saakshi.rider.shift.ShiftScreen
import saakshi.rider.telemetry.Hud
import saakshi.rider.telemetry.Telemetry
import saakshi.rider.voice.VoiceScreen

enum class Tab(@param:StringRes val label: Int, val perm: Perm?) {
    SHIFT(R.string.tab_shift, Perm.RIDE),
    EARNINGS(R.string.tab_earnings, Perm.RIDE),
    PASSPORT(R.string.tab_passport, Perm.RIDE),
    ASK(R.string.tab_ask, Perm.RIDE),
    VERIFY(R.string.tab_verify, Perm.VERIFY),
    SETTINGS(R.string.tab_settings, null),
}

fun tabs(role: Role) = Tab.entries.filter { it.perm == null || role.can(it.perm) }

@Composable
fun Root(graph: Graph, role: Role, onRole: (Role) -> Unit, shared: String?, onShared: () -> Unit) {
    val context = LocalContext.current
    val check = remember { Check(context.applicationContext) { graph.store } }
    val shown = tabs(role)
    var picked by rememberSaveable { mutableStateOf(shown.first()) }
    val tab = picked.takeIf { it in shown } ?: shown.first()
    // Tapping the open tab again returns it to its top screen.
    var again by remember { mutableIntStateOf(0) }
    val hud by Telemetry.hud.collectAsStateWithLifecycle()

    LaunchedEffect(shared, role) { if (shared != null && role.can(Perm.VERIFY)) picked = Tab.VERIFY }

    Scaffold(
        bottomBar = {
            NavigationBar {
                shown.forEach {
                    NavigationBarItem(
                        selected = it == tab,
                        onClick = { if (it == tab) again++ else picked = it },
                        icon = {},
                        label = { Text(stringResource(it.label), maxLines = 1, autoSize = TextAutoSize.StepBased(9.sp, 12.sp)) },
                    )
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad)) {
            if (BuildConfig.TOOLS && hud && role.can(Perm.RIDE)) Hud()
            Box(Modifier.weight(1f)) {
                key(tab, again) {
                    when (tab) {
                        Tab.SHIFT -> ShiftScreen(graph)
                        Tab.EARNINGS -> EarningsScreen(graph)
                        Tab.PASSPORT -> PassportScreen(graph)
                        Tab.ASK -> VoiceScreen(graph)
                        Tab.VERIFY -> LenderScreen(check, shared, onShared)
                        Tab.SETTINGS -> SettingsScreen(graph, role, onRole, check)
                    }
                }
            }
        }
    }
    if (shared != null && !role.can(Perm.VERIFY)) ToLender(onRole, onShared)
}
