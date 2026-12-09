@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.gitplay.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.ThemeMode

/*
 * GitPlay palette — "paper & moss".
 * Warm paper neutrals (light) / deep green-black ink (dark), one confident accent (moss green),
 * amber reserved for "private". No default Material indigo, no pastel stat cards.
 */
private val LightColors = lightColorScheme(
    primary = Color(0xFF0B6B57), onPrimary = Color.White,
    primaryContainer = Color(0xFFCFEFE4), onPrimaryContainer = Color(0xFF00382C),
    secondary = Color(0xFF4A635A), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE1EAE5), onSecondaryContainer = Color(0xFF0F2019),
    tertiary = Color(0xFF8A5A00), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE6BA), onTertiaryContainer = Color(0xFF2D1B00),
    error = Color(0xFFB3261E), onError = Color.White,
    errorContainer = Color(0xFFF9DEDC), onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFFAF9F6), onBackground = Color(0xFF15191A),
    surface = Color(0xFFFAF9F6), onSurface = Color(0xFF15191A),
    surfaceVariant = Color(0xFFECEBE6), onSurfaceVariant = Color(0xFF55605C),
    outline = Color(0xFF8A938E), outlineVariant = Color(0xFFDAD9D2),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF4F3EE),
    surfaceContainer = Color(0xFFEFEEE8), surfaceContainerHigh = Color(0xFFE9E8E2),
    surfaceContainerHighest = Color(0xFFE3E2DC),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5CD6B3), onPrimary = Color(0xFF00382C),
    primaryContainer = Color(0xFF0F4F40), onPrimaryContainer = Color(0xFFBFF2E2),
    secondary = Color(0xFFB3CCC2), onSecondary = Color(0xFF1F352D),
    secondaryContainer = Color(0xFF2E403A), onSecondaryContainer = Color(0xFFCFE9DE),
    tertiary = Color(0xFFF2BE5E), onTertiary = Color(0xFF3F2A00),
    tertiaryContainer = Color(0xFF5B3F00), onTertiaryContainer = Color(0xFFFFE2B0),
    error = Color(0xFFF2B8B5), onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18), onErrorContainer = Color(0xFFF9DEDC),
    background = Color(0xFF0E1211), onBackground = Color(0xFFE3E8E5),
    surface = Color(0xFF0E1211), onSurface = Color(0xFFE3E8E5),
    surfaceVariant = Color(0xFF232B28), onSurfaceVariant = Color(0xFFA4AFAA),
    outline = Color(0xFF6E7A75), outlineVariant = Color(0xFF2D3733),
    surfaceContainerLowest = Color(0xFF090D0C), surfaceContainerLow = Color(0xFF131817),
    surfaceContainer = Color(0xFF171D1B), surfaceContainerHigh = Color(0xFF1E2523),
    surfaceContainerHighest = Color(0xFF28302D),
)

private val GitPlayShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun isDarkFor(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun GitPlayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialExpressiveTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        motionScheme = MotionScheme.expressive(),
        shapes = GitPlayShapes,
        typography = GitPlayTypography,
        content = content,
    )
}
