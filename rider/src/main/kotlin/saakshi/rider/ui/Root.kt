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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import saakshi.rider.BuildConfig
import saakshi.rider.Graph
import saakshi.rider.R
import saakshi.rider.earnings.EarningsScreen
import saakshi.rider.passport.PassportScreen
import saakshi.rider.settings.SettingsScreen
import saakshi.rider.shift.ShiftScreen
import saakshi.rider.telemetry.Hud
import saakshi.rider.telemetry.Telemetry
import saakshi.rider.voice.VoiceScreen

enum class Tab(@param:StringRes val label: Int) {
    SHIFT(R.string.tab_shift),
    EARNINGS(R.string.tab_earnings),
    PASSPORT(R.string.tab_passport),
    ASK(R.string.tab_ask),
    SETTINGS(R.string.tab_settings),
}

@Composable
fun Root(graph: Graph) {
    var tab by rememberSaveable { mutableStateOf(Tab.SHIFT) }
    val hud by Telemetry.hud.collectAsStateWithLifecycle()
    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach {
                    NavigationBarItem(
                        selected = it == tab,
                        onClick = { tab = it },
                        icon = {},
                        label = { Text(stringResource(it.label), maxLines = 1, autoSize = TextAutoSize.StepBased(9.sp, 12.sp)) },
                    )
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad)) {
            if (BuildConfig.TOOLS && hud) Hud()
            Box(Modifier.weight(1f)) {
                when (tab) {
                    Tab.SHIFT -> ShiftScreen(graph)
                    Tab.EARNINGS -> EarningsScreen(graph)
                    Tab.PASSPORT -> PassportScreen(graph)
                    Tab.ASK -> VoiceScreen(graph)
                    Tab.SETTINGS -> SettingsScreen(graph)
                }
            }
        }
    }
}
