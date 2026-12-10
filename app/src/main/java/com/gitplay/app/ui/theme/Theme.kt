@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.gitplay.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.ThemeMode

/*
 * GitPlay palette — "Azure".
 * Cool paper-white (light) / deep navy ink (dark), one confident blue, a quiet slate secondary.
 * Amber is reserved for "private", and status colours (open / merged / closed) live in [StatusColors].
 */
private val LightColors = lightColorScheme(
    primary = Color(0xFF1558D6), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FF), onPrimaryContainer = Color(0xFF001A4D),
    inversePrimary = Color(0xFF9DBBFF),
    secondary = Color(0xFF515F7C), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE5F8), onSecondaryContainer = Color(0xFF0D1A33),
    tertiary = Color(0xFF8A5A00), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE6BA), onTertiaryContainer = Color(0xFF2D1B00),
    error = Color(0xFFBA1A1A), onError = Color.White,
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF7F9FF), onBackground = Color(0xFF14181F),
    surface = Color(0xFFF7F9FF), onSurface = Color(0xFF14181F),
    surfaceVariant = Color(0xFFE0E6F2), onSurfaceVariant = Color(0xFF444C5B),
    outline = Color(0xFF747D8E), outlineVariant = Color(0xFFC6CDDB),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF0F4FC),
    surfaceContainer = Color(0xFFEAEFF9), surfaceContainerHigh = Color(0xFFE4EAF5),
    surfaceContainerHighest = Color(0xFFDDE4F1),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9DBBFF), onPrimary = Color(0xFF00296E),
    primaryContainer = Color(0xFF133F9C), onPrimaryContainer = Color(0xFFDCE6FF),
    inversePrimary = Color(0xFF1558D6),
    secondary = Color(0xFFB9C6E4), onSecondary = Color(0xFF233049),
    secondaryContainer = Color(0xFF2F3B54), onSecondaryContainer = Color(0xFFDDE5F8),
    tertiary = Color(0xFFF2BE5E), onTertiary = Color(0xFF3F2A00),
    tertiaryContainer = Color(0xFF5B3F00), onTertiaryContainer = Color(0xFFFFE2B0),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF111216), onBackground = Color(0xFFECEEF4),
    surface = Color(0xFF111216), onSurface = Color(0xFFECEEF4),
    surfaceVariant = Color(0xFF2A2D36), onSurfaceVariant = Color(0xFFB4BAC8),
    outline = Color(0xFF7D8494), outlineVariant = Color(0xFF30333D),
    surfaceContainerLowest = Color(0xFF0C0D10), surfaceContainerLow = Color(0xF21A1C23),
    surfaceContainer = Color(0xF21F222A), surfaceContainerHigh = Color(0xF2272A34),
    surfaceContainerHighest = Color(0xF230343F),
)

/** AMOLED: pure black with smoked glass. */
private fun ColorScheme.asPureBlack(): ColorScheme = copy(
    background = Color.Black, surface = Color.Black, outlineVariant = Color(0xFF20242E),
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xF70A0C11),
    surfaceContainer = Color(0xF70E1117), surfaceContainerHigh = Color(0xF7141820),
    surfaceContainerHighest = Color(0xF71C212C),
)

private val GitPlayShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Semantic colours for issue / pull request / workflow state. They stay the same in both themes. */
object StatusColors {
    val Open = Color(0xFF1F883D)
    val Merged = Color(0xFF8250DF)
    val Closed = Color(0xFFCF222E)
    val Draft = Color(0xFF6E7781)
    val Pending = Color(0xFFBF8700)
}

/** Brand gradient used on the home hero, the login screen and the logo tile. */
fun brandBrush(dark: Boolean): Brush = if (dark) {
    Brush.linearGradient(listOf(Color(0xFF0E3A91), Color(0xFF1B6BFF)))
} else {
    Brush.linearGradient(listOf(Color(0xFF0F46B8), Color(0xFF3B8BFF)))
}

@Composable
fun isDarkFor(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun GitPlayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    pureBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val base = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }
    val scheme = if (darkTheme && pureBlack) base.asPureBlack() else base
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        shapes = GitPlayShapes,
        typography = GitPlayTypography,
    ) {
        // Screens that don't sit inside a Scaffold (e.g. sign-in) would otherwise draw black text on dark backgrounds.
        Surface(Modifier.fillMaxSize(), color = scheme.background, contentColor = scheme.onBackground) {
            androidx.compose.runtime.CompositionLocalProvider(com.gitplay.app.ui.components.LocalBase provides scheme.background) { content() }
        }
    }
}
