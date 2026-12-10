package com.gitplay.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** One destination in [FloatingNavBar]. */
@Immutable
class NavBarItem(val label: String, val icon: @Composable () -> Painter)

private val BarHeight = 68.dp
private val BarShape = RoundedCornerShape(34.dp)
private val PillInset = 6.dp

/**
 * Floating, pill-shaped bottom navigation.
 *
 * A single highlight pill glides between destinations. Its leading edge moves on a snappy spring while the
 * trailing edge follows on a softer one, so the pill stretches and then settles — a liquid feel. The selected
 * icon lifts and grows while its label rises in underneath; the others stay icon-only. Everything uses the
 * active theme's colours, so it follows light / dark / pure-black / dynamic colour automatically.
 */
@Composable
fun FloatingNavBar(
    items: List<NavBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val pillColor = scheme.primaryContainer

    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(top = 8.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .height(BarHeight)
                .shadow(
                    elevation = 10.dp,
                    shape = BarShape,
                    ambientColor = Color.Black.copy(alpha = 0.25f),
                    spotColor = Color.Black.copy(alpha = 0.35f),
                )
                .background(scheme.surfaceContainerHigh, BarShape)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.7f), BarShape)
                .clip(BarShape)
                .padding(horizontal = 6.dp),
        ) {
            val gap = with(LocalDensity.current) { 2.dp.toPx() }
            val itemWidth = constraints.maxWidth.toFloat() / items.size
            fun leftOf(i: Int) = i * itemWidth + gap
            fun rightOf(i: Int) = (i + 1) * itemWidth - gap

            val left = remember { Animatable(leftOf(selectedIndex)) }
            val right = remember { Animatable(rightOf(selectedIndex)) }
            LaunchedEffect(selectedIndex, itemWidth) {
                val goingRight = rightOf(selectedIndex) >= right.value
                val lead = spring<Float>(dampingRatio = 0.72f, stiffness = 520f)
                val trail = spring<Float>(dampingRatio = 0.80f, stiffness = 230f)
                launch { left.animateTo(leftOf(selectedIndex), if (goingRight) trail else lead) }
                launch { right.animateTo(rightOf(selectedIndex), if (goingRight) lead else trail) }
            }

            // The highlight pill (drawn, so animating it never recomposes anything).
            Box(
                Modifier.matchParentSize().drawBehind {
                    val top = PillInset.toPx()
                    val h = size.height - top * 2
                    val l = left.value
                    val w = (right.value - l).coerceAtLeast(0f)
                    drawRoundRect(pillColor, Offset(l, top), Size(w, h), CornerRadius(h / 2))
                },
            )

            Row(Modifier.matchParentSize()) {
                items.forEachIndexed { index, item ->
                    NavBarButton(
                        item = item,
                        selected = index == selectedIndex,
                        onClick = {
                            if (index != selectedIndex) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(index)
                            }
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun NavBarButton(
    item: NavBarItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    // Bouncy lift for the icon, gentler fade for the label, quick squish on touch.
    val lift by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 380f),
        label = "navLift",
    )
    val labelAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(durationMillis = if (selected) 260 else 110, delayMillis = if (selected) 70 else 0),
        label = "navLabel",
    )
    val press by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "navPress",
    )
    val tint by animateColorAsState(
        targetValue = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        animationSpec = tween(220),
        label = "navTint",
    )

    Box(
        modifier
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .graphicsLayer { scaleX = press; scaleY = press },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = item.icon(),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp).graphicsLayer {
                translationY = -9.dp.toPx() * lift
                val s = 1f + 0.08f * lift
                scaleX = s
                scaleY = s
            },
        )
        Text(
            text = item.label,
            color = tint,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 11.dp)
                .graphicsLayer {
                    val a = labelAlpha.coerceIn(0f, 1f)
                    alpha = a
                    translationY = 6.dp.toPx() * (1f - a)
                },
        )
    }
}
