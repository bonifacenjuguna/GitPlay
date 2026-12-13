package com.gitplay.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/** Specular edge: bright where light enters (top-left), faint cool bounce at the far side. */
@Composable
fun glassRim(): Brush {
    val s = MaterialTheme.colorScheme
    return if (LocalBase.current.luminance() < 0.5f) {
        Brush.linearGradient(listOf(Color(0x4DFFFFFF), Color(0x1AFFFFFF), Color(0x14FFFFFF), Color(0x29FFFFFF)))
    } else {
        Brush.linearGradient(listOf(Color(0x14000000), Color(0x1F000000)))
    }
}

/** Glass body: tint, top sheen and specular rim. [tint] is the material's opacity over what is behind. */
@Composable
fun Modifier.glass(shape: Shape, tint: Float = 0.7f): Modifier =
    background(Color.White.copy(alpha = if (LocalBase.current.luminance() < 0.5f) tint * 0.11f else 0.4f + tint * 0.4f), shape)
        .background(Brush.verticalGradient(0f to Color(0x1AFFFFFF), 0.5f to Color.Transparent, 1f to Color(0x08FFFFFF)), shape)
        .border(1.dp, glassRim(), shape)
