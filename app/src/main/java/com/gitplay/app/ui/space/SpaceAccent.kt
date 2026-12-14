

package com.gitplay.app.ui.space

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.Space
import com.gitplay.app.data.accentFor
import com.gitplay.app.ui.components.Avatar

/** The pill that replaces the title in the top bar of every tab. Null where there is no Space chrome (never in the shell). */
val LocalSpacePill = compositionLocalOf<(@Composable () -> Unit)?> { null }

/**
 * The colour of a Space. Personal keeps the app's own primary colour. An organization gets a hue from its login, with
 * lightness chosen per theme so the ring and the line stay at 3:1 against the page (see [accentFor]).
 */
@Composable
fun rememberAccent(space: Space): Color = accentColorFor(space)

@Composable
fun accentColorFor(space: Space): Color {
    val dark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    val target = when (space) {
        Space.Personal -> MaterialTheme.colorScheme.primary
        is Space.Org -> Color(accentFor(space.login, dark).argb)
    }
    return animateColorAsState(target, tween(300), label = "spaceAccent").value
}

/** A faint wash of the accent at the top of the page, only inside an organization. Colour is never the only signal. */
@Composable
fun Modifier.spaceWash(space: Space, accent: Color): Modifier {
    val alpha = animateFloatAsState(if (space is Space.Org) 0.10f else 0f, tween(300), label = "spaceWash").value
    return drawBehind {
        if (alpha > 0f) {
            drawRect(Brush.verticalGradient(listOf(accent.copy(alpha = alpha), Color.Transparent), endY = size.height * 0.35f))
        }
    }
}

/** An avatar inside a 2 dp ring in the Space's colour. */
@Composable
fun RingAvatar(url: String, size: Dp, accent: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).border(2.dp, accent, CircleShape).padding(3.dp).clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) { Avatar(url, size - 10.dp, openable = false) }
}
