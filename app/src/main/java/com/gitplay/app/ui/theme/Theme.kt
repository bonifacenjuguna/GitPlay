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
 * GitPlay palette: neutral surfaces (soft grey-white, graphite, true black) with one Material blue reserved for things you can tap.
 * The only colour left is functional: errors, and issue / PR / workflow status in [StatusColors].
 */
private val LightColors = lightColorScheme(
    primary = Color(0xFF1558D6), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FF), onPrimaryContainer = Color(0xFF001A4D),
    inversePrimary = Color(0xFF9DBBFF),
    secondary = Color(0xFF5C5C61), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE5F8), onSecondaryContainer = Color(0xFF0D1A33),
    tertiary = Color(0xFF6E6E73), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFECECF0), onTertiaryContainer = Color(0xFF111113),
    error = Color(0xFFBA1A1A), onError = Color.White,
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF5F5F7), onBackground = Color(0xFF111113),
    surface = Color(0xFFF5F5F7), onSurface = Color(0xFF111113),
    surfaceVariant = Color(0xFFE5E5EA), onSurfaceVariant = Color(0xFF55555A),
    outline = Color(0xFF8E8E93), outlineVariant = Color(0xFFD1D1D6),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF2F2F5),
    surfaceContainer = Color(0xFFECECF0), surfaceContainerHigh = Color(0xFFE6E6EA),
    surfaceContainerHighest = Color(0xFFE0E0E5),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9DBBFF), onPrimary = Color(0xFF00296E),
    primaryContainer = Color(0xFF133F9C), onPrimaryContainer = Color(0xFFDCE6FF),
    inversePrimary = Color(0xFF1558D6),
    secondary = Color(0xFFC7C7CC), onSecondary = Color.Black,
    secondaryContainer = Color(0xFF2A3550), onSecondaryContainer = Color(0xFFDDE5F8),
    tertiary = Color(0xFFAEAEB2), onTertiary = Color.Black,
    tertiaryContainer = Color(0xFF34343A), onTertiaryContainer = Color(0xFFEDEDED),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF141416), onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF141416), onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF26262A), onSurfaceVariant = Color(0xFFA6A6AD),
    outline = Color(0xFF75757C), outlineVariant = Color(0xFF34343A),
    surfaceContainerLowest = Color(0xFF0E0E10), surfaceContainerLow = Color(0xF21B1B1E),
    surfaceContainer = Color(0xF2202024), surfaceContainerHigh = Color(0xF2282A2E),
    surfaceContainerHighest = Color(0xF2323237),
)

/** AMOLED: the same palette on a true-black page, with smoked glass that stays dark. */
private fun ColorScheme.asPureBlack(): ColorScheme = copy(
    background = Color.Black, surface = Color.Black, outlineVariant = Color(0xFF26262A),
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xF70A0A0B),
    surfaceContainer = Color(0xF70F0F11), surfaceContainerHigh = Color(0xF715151A),
    surfaceContainerHighest = Color(0xF71E1E23),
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

/** Neutral gradient for hero surfaces: graphite in dark, soft white in light. */
fun brandBrush(dark: Boolean): Brush = if (dark) {
    Brush.linearGradient(listOf(Color(0xFF2C2C2E), Color(0xFF111113)))
} else {
    Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE5E5EA)))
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
