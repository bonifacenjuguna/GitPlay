package com.gitplay.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Single place to swap typefaces. Drop Inter / JetBrains Mono (or any pair) into res/font
 * and change these two lines, e.g. FontFamily(Font(R.font.inter_regular), Font(R.font.inter_semibold, FontWeight.SemiBold)).
 */
val UiFont: FontFamily = FontFamily.Default
val MonoFont: FontFamily = FontFamily.Monospace

private fun style(weight: FontWeight, size: Int, line: Int, tracking: Double = 0.0) = TextStyle(
    fontFamily = UiFont,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
)

val GitPlayTypography = Typography(
    displaySmall = style(FontWeight.Bold, 36, 40, -0.9),
    headlineLarge = style(FontWeight.Bold, 30, 36, -0.7),
    headlineMedium = style(FontWeight.Bold, 26, 32, -0.5),
    headlineSmall = style(FontWeight.Bold, 22, 28, -0.3),
    titleLarge = style(FontWeight.SemiBold, 20, 26, -0.2),
    titleMedium = style(FontWeight.SemiBold, 16, 22),
    titleSmall = style(FontWeight.SemiBold, 14, 20),
    bodyLarge = style(FontWeight.Normal, 16, 24),
    bodyMedium = style(FontWeight.Normal, 14, 21),
    bodySmall = style(FontWeight.Normal, 12, 18),
    labelLarge = style(FontWeight.Medium, 14, 20),
    labelMedium = style(FontWeight.Medium, 12, 16, 0.2),
    labelSmall = style(FontWeight.SemiBold, 11, 14, 0.6),
)
