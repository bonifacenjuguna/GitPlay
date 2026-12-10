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
        Brush.linearGradient(listOf(Color(0x66FFFFFF), Color(0x12FFFFFF), Color(0x0AFFFFFF), Color(0x388FB4FF)))
    } else {
        Brush.linearGradient(listOf(Color.White, Color(0x59203A70), Color(0x24203A70), Color.White))
    }
}

/** Glass body: tint, top sheen and specular rim. [tint] is the material's opacity over what is behind. */
@Composable
fun Modifier.glass(shape: Shape, tint: Float = 0.7f): Modifier =
    background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = tint), shape)
        .background(Brush.verticalGradient(0f to Color(0x1AFFFFFF), 0.5f to Color.Transparent, 1f to Color(0x0A8FB4FF)), shape)
        .border(1.dp, glassRim(), shape)
