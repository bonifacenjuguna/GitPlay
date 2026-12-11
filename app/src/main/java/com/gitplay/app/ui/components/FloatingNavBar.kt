package com.gitplay.app.ui.components

import android.os.Build
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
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

private val BarHeight = 64.dp
private val BarShape = RoundedCornerShape(32.dp)
private val PillInset = 5.dp
private val NavBarLift = 22.dp

/** Bottom space a scrolling list needs so its last item can rise clear of the floating bar. */
@Composable
fun navBarClearance(): androidx.compose.ui.unit.Dp =
    BarHeight + 6.dp + NavBarLift + 8.dp +
        androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/**
 * Floating, pill-shaped bottom navigation with the label below each icon.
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
    backdrop: GraphicsLayer? = null,
) {
    val ambient = rememberAmbient()
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val pillColor = scheme.primary.copy(alpha = if (LocalBase.current.luminance() < 0.5f) 0.20f else 0.10f)
    val rim = glassRim()

    val dark = LocalBase.current.luminance() < 0.5f
    // Both the bar and the moving lens look through to the live content behind them.
    val glassBackdrop: DrawScope.(Offset) -> Unit = remember(ambient, backdrop) {
        { origin ->
            ambient(origin)
            if (backdrop != null) translate(-origin.x, -origin.y) { drawLayer(backdrop) }
        }
    }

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
                    elevation = 14.dp,
                    shape = BarShape,
                    ambientColor = Color.Black.copy(alpha = 0.18f),
                    spotColor = Color.Black.copy(alpha = 0.32f),
                )
                .liquidGlass(BarShape, 32.dp, glassBackdrop, blur = 6.dp, tint = if (dark) 0.24f else 0.30f, exact = true)
                .drawBehind {
                    // Thickness of the glass: light catching the top edge, a soft shade pooling along the bottom edge.
                    val r = CornerRadius(size.height / 2)
                    val w = 1.5.dp.toPx()
                    val inset = w / 2 + 0.5.dp.toPx()
                    drawRoundRect(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (dark) 0.55f else 0.95f),
                            0.35f to Color.Transparent,
                            0.7f to Color.Transparent,
                            1f to (if (dark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.14f)),
                        ),
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - inset * 2, size.height - inset * 2),
                        cornerRadius = r,
                        style = Stroke(w),
                    )
                    drawRoundRect(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to (if (dark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.05f)),
                        ),
                        cornerRadius = r,
                    )
                }
                .padding(horizontal = 6.dp),
        ) {
            val total = constraints.maxWidth.toFloat()
            val gap = with(LocalDensity.current) { 2.dp.toPx() }

            val targetEdges = FloatArray(items.size + 1) { total * it / items.size }
            val left = remember { Animatable(targetEdges[selectedIndex] + gap) }
            val right = remember { Animatable(targetEdges[selectedIndex + 1] - gap) }
            LaunchedEffect(selectedIndex, total) {
                val newLeft = targetEdges[selectedIndex] + gap
                val newRight = targetEdges[selectedIndex + 1] - gap
                val goingRight = newRight >= right.value
                val lead = spring<Float>(dampingRatio = 0.78f, stiffness = 520f)
                val trail = spring<Float>(dampingRatio = 0.85f, stiffness = 280f)
                launch { left.animateTo(newLeft, if (goingRight) trail else lead) }
                launch { right.animateTo(newRight, if (goingRight) lead else trail) }
            }

            // The highlight is a lens of its own: it bends what is behind it, and the left and right edges
            // still stretch and settle on different springs.
            val insetPx = with(LocalDensity.current) { PillInset.toPx() }
            val pillHeight = (constraints.maxHeight - insetPx * 2).coerceAtLeast(0f)
            val pillShape = RoundedCornerShape(50)
            Box(
                Modifier
                    .offset { IntOffset(left.value.roundToInt(), insetPx.roundToInt()) }
                    .layout { measurable, _ ->
                        val w = (right.value - left.value).coerceAtLeast(0f).roundToInt()
                        val h = pillHeight.roundToInt()
                        val placeable = measurable.measure(Constraints.fixed(w, h))
                        layout(w, h) { placeable.place(0, 0) }
                    }
                    .liquidGlass(pillShape, 28.dp, glassBackdrop, blur = 2.dp, tint = if (dark) 0.16f else 0.22f, exact = true)
                    .background(pillColor, pillShape)
                    .drawBehind {
                        // A bright bead along the top and a soft pool of light at the bottom, so it reads as raised glass.
                        val r = CornerRadius(size.height / 2)
                        val w = 1.5.dp.toPx()
                        drawRoundRect(
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = if (dark) 0.6f else 0.95f),
                                0.4f to Color.Transparent,
                                1f to Color.White.copy(alpha = if (dark) 0.25f else 0.7f),
                            ),
                            topLeft = Offset(w / 2, w / 2),
                            size = Size(size.width - w, size.height - w),
                            cornerRadius = r,
                            style = Stroke(w),
                        )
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
                            .weight(1f),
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

    val press by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "navPress",
    )
    val tint by animateColorAsState(
        targetValue = if (selected) scheme.primary else scheme.onSurfaceVariant,
        animationSpec = tween(280),
        label = "navTint",
    )

    val pop by animateFloatAsState(if (selected) 1.14f else 1f, spring(0.55f, 380f), label = "navPop")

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
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(item.icon(), contentDescription = null, tint = tint, modifier = Modifier.size(22.dp).graphicsLayer { scaleX = pop; scaleY = pop })
            Text(
                item.label,
                color = tint,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}
