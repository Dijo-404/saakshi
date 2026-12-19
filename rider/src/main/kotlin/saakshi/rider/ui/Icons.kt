package saakshi.rider.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// Line icons on a 24 grid, drawn like the rest of the app: one stroke, no fill.
private fun line(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addPath(
        addPathNodes(path),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    )
    .build()

fun icon(tab: Tab): ImageVector = when (tab) {
    Tab.SHIFT -> line("shift", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18Z M12 7v5l3.5 2")
    Tab.EARNINGS -> line("earnings", "M3 20h18 M6 20v-7 M11 20V6 M16 20v-10 M20 20v-4")
    Tab.PASSPORT -> line("passport", "M7 2.5h10a1.5 1.5 0 0 1 1.5 1.5v16a1.5 1.5 0 0 1-1.5 1.5H7a1.5 1.5 0 0 1-1.5-1.5V4A1.5 1.5 0 0 1 7 2.5Z M9.5 6.5h5v5h-5Z M9 15h6 M9 18h4")
    Tab.ASK -> line("ask", "M5 4.5h14a1.5 1.5 0 0 1 1.5 1.5v9a1.5 1.5 0 0 1-1.5 1.5H10l-4.5 3.5v-3.5H5A1.5 1.5 0 0 1 3.5 15V6A1.5 1.5 0 0 1 5 4.5Z M8 9h8 M8 12h5")
    Tab.VERIFY -> line("check", "M12 2.5l7.5 3v6c0 4.6-3.2 8.3-7.5 9.5c-4.3-1.2-7.5-4.9-7.5-9.5v-6Z M8.5 12l2.5 2.5l4.5-5")
    Tab.SETTINGS -> line("settings", "M4 7h9 M17 7h3 M4 17h3 M11 17h9 M15 4.5v5 M9 14.5v5")
}
