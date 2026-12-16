package saakshi.rider.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Ink = Color(0xFF1B2A24)
private val Leaf = Color(0xFF1F6F4A)
private val Turmeric = Color(0xFFE0A526)

@Composable
fun SaakshiTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Color(0xFF7ED3A6), secondary = Turmeric)
    } else {
        lightColorScheme(primary = Leaf, secondary = Turmeric, onSurface = Ink)
    }
    MaterialTheme(colorScheme = colors, content = content)
}
