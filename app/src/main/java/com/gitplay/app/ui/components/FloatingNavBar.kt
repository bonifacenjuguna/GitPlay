package com.gitplay.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** One destination in [FloatingNavBar]. */
@Immutable
class NavBarItem(val label: String, val icon: @Composable () -> Painter)

private val BarHeight = 54.dp
private val BarShape = RoundedCornerShape(32.dp)
private val PillInset = 5.dp
private val NavBarLift = 22.dp

/** Bottom space a scrolling list needs so its last item can rise clear of the floating bar. */
@Composable
fun navBarClearance(): androidx.compose.ui.unit.Dp =
    BarHeight + 6.dp + NavBarLift + 8.dp +
        androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** How much wider the selected item is than an unselected one (1 = same width, 2.2 = icon + label room). */
private const val SelectedWeight = 2.2f

/**
 * Floating, pill-shaped bottom navigation with the label beside the icon.
 *
 * The selected item grows to make room for its label (icon + name side by side) while the others shrink to
 * icon-only, and one highlight pill glides to it. The pill's leading edge moves on a snappy spring while the
 * trailing edge follows on a softer one, so it stretches and then settles. Colours come from the active theme,
 * so it follows light / dark / pure-black / dynamic colour automatically.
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
            .padding(top = 6.dp, bottom = NavBarLift),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .height(BarHeight)
                .shadow(
                    elevation = 6.dp,
                    shape = BarShape,
                    ambientColor = Color.Black.copy(alpha = 0.25f),
                    spotColor = Color.Black.copy(alpha = 0.35f),
                )
                .background(scheme.surfaceContainerHigh, BarShape)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.7f), BarShape)
                .clip(BarShape)
                .padding(horizontal = 6.dp),
        ) {
            val total = constraints.maxWidth.toFloat()
            val gap = with(LocalDensity.current) { 2.dp.toPx() }

            // 0 → 1 per item: how "selected" it is right now. Drives the item's width.
            val progress = items.indices.map { i ->
                animateFloatAsState(
                    targetValue = if (i == selectedIndex) 1f else 0f,
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = 900f),
                    label = "navItem$i",
                )
            }

            // Final (settled) boundaries for the selected item: where the pill has to end up.
            val targetEdges = edgesOf(total, items.indices.map { if (it == selectedIndex) SelectedWeight else 1f })
            val left = remember { Animatable(targetEdges[selectedIndex] + gap) }
            val right = remember { Animatable(targetEdges[selectedIndex + 1] - gap) }
            LaunchedEffect(selectedIndex, total) {
                val newLeft = targetEdges[selectedIndex] + gap
                val newRight = targetEdges[selectedIndex + 1] - gap
                val goingRight = newRight >= right.value
                val lead = spring<Float>(dampingRatio = 0.85f, stiffness = 1100f)
                val trail = spring<Float>(dampingRatio = 0.9f, stiffness = 650f)
                launch { left.animateTo(newLeft, if (goingRight) trail else lead) }
                launch { right.animateTo(newRight, if (goingRight) lead else trail) }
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
                        modifier = Modifier
                            .fillMaxHeight()
                            .animatedWidth(index, total, progress),
                    )
                }
            }
        }
    }
}

/** Boundaries between items when item i has weight [weights]\[i]; size = weights.size + 1, last = total. */
private fun edgesOf(total: Float, weights: List<Float>): FloatArray {
    val sum = weights.sum()
    val out = FloatArray(weights.size + 1)
    var acc = 0f
    for (i in weights.indices) {
        out[i] = acc / sum * total
        acc += weights[i]
    }
    out[weights.size] = total
    return out
}

/** Sizes an item from the animated selection progress of every item, reading state only during layout. */
private fun Modifier.animatedWidth(index: Int, total: Float, progress: List<State<Float>>): Modifier =
    layout { measurable, constraints ->
        val weights = progress.map { 1f + (SelectedWeight - 1f) * it.value.coerceIn(0f, 1.1f) }
        val edges = edgesOf(total, weights)
        val w = (edges[index + 1].roundToInt() - edges[index].roundToInt()).coerceAtLeast(0)
        val h = constraints.maxHeight
        val placeable = measurable.measure(Constraints.fixed(w, h))
        layout(w, h) { placeable.place(0, 0) }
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

    val press by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "navPress",
    )
    val tint by animateColorAsState(
        targetValue = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        animationSpec = tween(140),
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
        Row(
            // The label can be wider than a shrinking item for a few frames; let it overflow instead of wrapping.
            Modifier.wrapContentWidth(Alignment.CenterHorizontally, unbounded = true),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = item.icon(),
                contentDescription = if (selected) null else item.label,
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
            AnimatedVisibility(
                visible = selected,
                enter = expandHorizontally(spring(dampingRatio = 0.9f, stiffness = 900f)) +
                    fadeIn(tween(140, delayMillis = 30)),
                exit = shrinkHorizontally(tween(120)) + fadeOut(tween(70)),
            ) {
                Text(
                    text = item.label,
                    color = tint,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}
