package saakshi.rider.ui

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as A11y
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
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
fun Root(graph: Graph, role: Role, onRole: (Role) -> Unit, shared: String?, onShared: () -> Unit, picked: Tab?, onPick: (Tab) -> Unit) {
    val context = LocalContext.current
    val check = remember { Check(context.applicationContext) { graph.store } }
    val shown = tabs(role)
    val tab = picked?.takeIf { it in shown } ?: shown.first()
    // Tapping the open tab again returns it to its top screen.
    var again by remember { mutableIntStateOf(0) }
    val hud by Telemetry.hud.collectAsStateWithLifecycle()

    LaunchedEffect(shared, role) { if (shared != null && role.can(Perm.VERIFY)) onPick(Tab.VERIFY) }

    Scaffold(
        topBar = { Header(tab, role) },
        bottomBar = { Tabs(shown, tab) { if (it == tab) again++ else onPick(it) } },
    ) { pad ->
        // On wide screens (landscape, tablets) content keeps a readable width, centred like the header and tab bar.
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = MAX).fillMaxSize()) {
                if (BuildConfig.TOOLS && hud && role.can(Perm.RIDE)) Hud()
                val still = reducedMotion()
                AnimatedContent(
                    tab to again,
                    Modifier.weight(1f),
                    transitionSpec = {
                        if (still) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            val dir = if (shown.indexOf(targetState.first) >= shown.indexOf(initialState.first)) 1 else -1
                            (fadeIn(tween(220, delayMillis = 60)) + slideInHorizontally(tween(280)) { it / 10 * dir }) togetherWith
                                fadeOut(tween(120))
                        }
                    },
                    label = "tab",
                ) { (shownTab, _) ->
                    when (shownTab) {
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

@Composable
private fun Header(tab: Tab, role: Role) {
    val t = tokens
    Column(Modifier.background(t.canvas)) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.safeDrawing))
        if (BuildConfig.TOOLS) {
            Text(
                stringResource(R.string.ui_demo_build),
                Modifier.fillMaxWidth().background(t.yellow).padding(horizontal = 16.dp, vertical = 4.dp),
                color = Color.Black,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(10.sp, 14.sp),
            )
        }
        Row(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .align(Alignment.CenterHorizontally)
                .widthIn(max = MAX)
                .fillMaxWidth()
                .padding(start = 24.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.app_name), fontWeight = FontWeight.SemiBold)
            Text("|", color = t.hairline)
            Title(stringResource(tab.label), Modifier.weight(1f).padding(start = 12.dp))
            Text(stringResource(role.label), color = t.muted, maxLines = 1)
        }
    }
}

private val MAX = 720.dp
private val Pill = RoundedCornerShape(24.dp)
private val Slot = RoundedCornerShape(19.dp)

@Composable
private fun Tabs(shown: List<Tab>, tab: Tab, onPick: (Tab) -> Unit) {
    val t = tokens
    val still = reducedMotion()
    // Landscape has little height: a slimmer bar with the label beside the icon.
    val wide = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val labels = shown.map { stringResource(it.label) }
    val measurer = rememberTextMeasurer()
    val base = LocalTextStyle.current.copy(fontWeight = FontWeight.Bold)
    val density = LocalDensity.current
    Box(Modifier.fillMaxWidth().navigationBarsPadding(), contentAlignment = Alignment.Center) {
        BoxWithConstraints(
            Modifier
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .widthIn(max = MAX)
                .fillMaxWidth()
                .height(if (wide) 52.dp else 68.dp)
                .clip(Pill)
                .background(t.field)
                .border(1.dp, t.hairline, Pill)
                .padding(5.dp),
        ) {
            val cell = maxWidth / shown.size
            // One size for every label: the largest at which the longest label still fits its cell.
            val room = with(density) { (cell - if (wide) 40.dp else 8.dp).toPx() }
            val labelSize = remember(labels, room, base) {
                var sp = 11f
                while (sp > 7f && labels.any { measurer.measure(it, base.copy(fontSize = sp.sp), softWrap = false, maxLines = 1).size.width > room }) sp -= 0.5f
                sp.sp
            }
            // The dark pill slides to the open tab.
            val x = animateDpAsState(
                cell * shown.indexOf(tab),
                if (still) snap() else spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                label = "pill",
            )
            Box(Modifier.offset { IntOffset(x.value.roundToPx(), 0) }.width(cell).fillMaxHeight().clip(Slot).background(t.reverse))
            Row(Modifier.fillMaxSize().selectableGroup()) {
                shown.forEach {
                    val on = it == tab
                    val color by animateColorAsState(if (on) t.onReverse else t.muted, tween(if (still) 0 else 220), label = "ink")
                    val grow by animateFloatAsState(if (on) 1.1f else 1f, tween(if (still) 0 else 220), label = "grow")
                    val cellModifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(Slot)
                        .selectable(on, role = A11y.Tab) { onPick(it) }
                    val content: @Composable () -> Unit = {
                        Icon(
                            icon(it),
                            null,
                            Modifier.size(22.dp).graphicsLayer {
                                scaleX = grow
                                scaleY = grow
                            },
                            tint = color,
                        )
                        Text(
                            stringResource(it.label),
                            Modifier.padding(horizontal = 2.dp),
                            color = color,
                            fontSize = labelSize,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (wide) {
                        Row(cellModifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { content() }
                    } else {
                        Column(cellModifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { content() }
                    }
                }
            }
        }
    }
}
