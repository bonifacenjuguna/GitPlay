package com.aveonix.app.ui.theme

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.aveonix.app.data.ThemeMode
import com.aveonix.core.FileKind

private val Black = darkColorScheme(
    primary = Color(0xFFFFB547),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFF4A1512),
    onErrorContainer = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF1C1200),
    primaryContainer = Color(0xFF4A3714),
    onPrimaryContainer = Color(0xFFFFDDA8),
    secondaryContainer = Color(0xFF33260F),
    onSecondaryContainer = Color(0xFFFFDDA8),
    background = Color(0xFF1E1F28),
    onBackground = Color(0xFFF2EFE8),
    surface = Color(0xFF1E1F28),
    onSurface = Color(0xFFF2EFE8),
    onSurfaceVariant = Color(0xFFA5A099),
    surfaceContainerLow = Color(0xFF13141B),
    surfaceContainer = Color(0xFF191A22),
    surfaceContainerHigh = Color(0xFF2B2D39),
    outlineVariant = Color(0xFF2B2D38),
)

private val Light = lightColorScheme(
    primary = Color(0xFF8A5300),
    error = Color(0xFFF2A49E),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF3B0907),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE2B5),
    onPrimaryContainer = Color(0xFF2C1A00),
    secondaryContainer = Color(0xFFFFE2B5),
    onSecondaryContainer = Color(0xFF2C1A00),
    background = Color(0xFFF2F3F7),
    onBackground = Color(0xFF17161A),
    surface = Color(0xFFF2F3F7),
    onSurface = Color(0xFF17161A),
    onSurfaceVariant = Color(0xFF5F5B55),
    surfaceContainerLow = Color(0xFFFCFCFE),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFE8EAF0),
    outlineVariant = Color(0xFFE1E4EC),
)

@Composable
fun isDark(mode: ThemeMode): Boolean = mode != ThemeMode.LIGHT

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AveonixTheme(dark: Boolean, amoled: Boolean = false, content: @Composable () -> Unit) {
    val base = if (dark) Black else Light
    val blue = if (dark) Color(0xFF6EA8FF) else Color(0xFF1667D9)
    val soft = blue.copy(alpha = 0.18f).compositeOver(base.background)
    var scheme = base.copy(
        primary = blue, onPrimary = if (dark) Color.Black else Color.White,
        primaryContainer = soft, onPrimaryContainer = base.onBackground,
        secondaryContainer = soft, onSecondaryContainer = base.onBackground,
    )
    if (amoled) scheme = scheme.copy(background = Color.Black, surface = Color.Black, surfaceContainerLow = Color(0xFF111217), outlineVariant = Color(0xFF1E1F26), surfaceContainer = Color(0xFF141418))
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = if (LocalReducedMotion.current) MotionScheme.standard() else MotionScheme.expressive(),
    ) {
        val d = LocalDensity.current
        val t = MaterialTheme.typography
        // Everything sits a step smaller, with firmer headings.
        CompositionLocalProvider(LocalDensity provides Density(d.density * 0.96f, d.fontScale * 1.04f)) {
        MaterialTheme(typography = t.copy(
            headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Bold),
            headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
            titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        )) {
        // Without this, Text and Icon default to black, which vanishes on the black theme.
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            content = content,
        )
        }
        }
    }
}

/** Accent choices: the colour on black, then its darker form for light. */
val Accents = listOf(
    Color(0xFFFFB547) to Color(0xFF8A5300),
    Color(0xFF5BD6FF) to Color(0xFF00658A),
    Color(0xFFB69CFF) to Color(0xFF5B3FB5),
    Color(0xFF5FE0A0) to Color(0xFF006C43),
    Color(0xFFFF7FA8) to Color(0xFFA8235A),
)

/** Each file family has its own colour, so a folder can be read at a glance. */
fun kindTint(kind: FileKind): Color = when (kind) {
    FileKind.FOLDER -> Color(0xFFE59A24)
    FileKind.IMAGE -> Color(0xFF159F96)
    FileKind.VIDEO -> Color(0xFFE4604E)
    FileKind.AUDIO -> Color(0xFF8E6BE8)
    FileKind.DOCUMENT -> Color(0xFF3F82D8)
    FileKind.ARCHIVE -> Color(0xFF8C8A2E)
    FileKind.APP -> Color(0xFF3F9B55)
    FileKind.OTHER -> Color(0xFF7D7A75)
}
