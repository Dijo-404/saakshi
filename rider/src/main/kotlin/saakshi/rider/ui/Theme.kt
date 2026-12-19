package saakshi.rider.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// One job per accent: orange for the main action, blue for links and chosen options,
// yellow for announcements, the highlight for DEMO, green for money and VALID.
@Immutable
data class Tokens(
    val canvas: Color,
    val field: Color,
    val soft: Color,
    val reverse: Color,
    val onReverse: Color,
    val linkSoft: Color,
    val rule: Color,
    val hairline: Color,
    val ink: Color,
    val contrast: Color,
    val muted: Color,
    val link: Color,
    val success: Color,
    val orange: Color,
    val yellow: Color,
    val highlight: Color,
    val error: Color,
)

val Light = Tokens(
    canvas = Color(0xFFFAFAFA),
    field = Color(0xFFFFFFFF),
    soft = Color(0xFFEBEBEB),
    reverse = Color(0xFF111111),
    onReverse = Color(0xFFFAFAFA),
    linkSoft = Color(0xFFDDF2FF),
    rule = Color(0xFF414141),
    hairline = Color(0xFFC1C1C1),
    ink = Color(0xFF414141),
    contrast = Color(0xFF000000),
    muted = Color(0xFF737373),
    link = Color(0xFF0B6EC5),
    success = Color(0xFF13862E),
    orange = Color(0xFFF35815),
    yellow = Color(0xFFFBCA00),
    highlight = Color(0xFFFED54A),
    error = Color(0xFFC4271B),
)

val Dark = Tokens(
    canvas = Color(0xFF111111),
    field = Color(0xFF1A1A1A),
    soft = Color(0xFF262626),
    reverse = Color(0xFFFAFAFA),
    onReverse = Color(0xFF111111),
    linkSoft = Color(0xFF0D2A40),
    rule = Color(0xFFB0B0B0),
    hairline = Color(0xFF4A4A4A),
    ink = Color(0xFFD0D0D0),
    contrast = Color(0xFFFFFFFF),
    muted = Color(0xFF959595),
    link = Color(0xFF5AB0F5),
    success = Color(0xFF3FBF5F),
    orange = Color(0xFFF36A2E),
    yellow = Color(0xFFFBCA00),
    highlight = Color(0xFFFED54A),
    error = Color(0xFFFF6B5E),
)

val LocalTokens = staticCompositionLocalOf { Light }

val tokens: Tokens
    @Composable @ReadOnlyComposable get() = LocalTokens.current

private fun scheme(t: Tokens, dark: Boolean): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = t.link,
        onPrimary = t.field,
        primaryContainer = t.linkSoft,
        onPrimaryContainer = t.contrast,
        secondary = t.highlight,
        onSecondary = Color.Black,
        secondaryContainer = t.link,
        onSecondaryContainer = t.field,
        tertiary = t.success,
        onTertiary = t.field,
        background = t.canvas,
        onBackground = t.ink,
        surface = t.canvas,
        onSurface = t.ink,
        surfaceVariant = t.soft,
        onSurfaceVariant = t.muted,
        surfaceTint = Color.Transparent,
        surfaceBright = t.canvas,
        surfaceDim = t.canvas,
        surfaceContainerLowest = t.field,
        surfaceContainerLow = t.canvas,
        surfaceContainer = t.canvas,
        surfaceContainerHigh = t.canvas,
        surfaceContainerHighest = t.soft,
        inverseSurface = t.reverse,
        inverseOnSurface = t.onReverse,
        inversePrimary = t.link,
        outline = t.rule,
        outlineVariant = t.rule,
        error = t.error,
        onError = t.field,
        errorContainer = t.canvas,
        onErrorContainer = t.contrast,
        scrim = Color.Black,
    )
}

// One family, one size, one line height: hierarchy comes from weight and colour only.
private fun type(t: Tokens): Typography {
    val body = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.sp)
    val bold = body.copy(fontWeight = FontWeight.Bold)
    return Typography(
        displayLarge = bold,
        displayMedium = bold,
        displaySmall = bold,
        headlineLarge = bold,
        headlineMedium = bold,
        headlineSmall = bold,
        titleLarge = bold,
        titleMedium = bold.copy(textDecoration = TextDecoration.Underline),
        titleSmall = body.copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = body,
        bodyMedium = body,
        bodySmall = body.copy(fontSize = 14.sp, lineHeight = 20.sp, color = t.muted),
        labelLarge = body.copy(fontWeight = FontWeight.SemiBold),
        labelMedium = body.copy(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
        labelSmall = body.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    )
}

private val Soft = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Corner of buttons and fields. */
val Round = RoundedCornerShape(14.dp)

/** Corner of cards and frames. */
val Card = RoundedCornerShape(18.dp)

val Badge = RoundedCornerShape(6.dp)

@Composable
fun SaakshiTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val t = if (dark) Dark else Light
    CompositionLocalProvider(LocalTokens provides t) {
        MaterialTheme(colorScheme = scheme(t, dark), typography = type(t), shapes = Soft, content = content)
    }
}
