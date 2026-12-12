package com.gitplay.app.ui.components

import android.os.Build
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import androidx.compose.ui.graphics.asComposeRenderEffect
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
 * Floating, pill-shaped bottom navigation.
 *
 * One glass lens marks the selected tab and behaves like a drop of liquid:
 *  - it travels on a single spring (a little overshoot, then it settles), so it always flows between tabs
 *    rather than appearing at the new one;
 *  - it stretches while it still has distance to cover and relaxes to its resting width on arrival;
 *  - it rises slightly while you hold it, and you can press and slide it across the bar. The tab changes when
 *    you let go, so content never switches under your finger;
 *  - the lens starts moving one frame before the screen behind it changes, so the heavy work of showing a
 *    tab can never delay the first frames of the motion.
 * Colours come from the active theme, so it follows light / dark / pure-black / dynamic colour automatically.
 */
@Composable
fun FloatingNavBar(
    items: List<NavBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: GraphicsLayer? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val dark = LocalBase.current.luminance() < 0.5f
    val pillColor = scheme.primary.copy(alpha = if (dark) 0.20f else 0.10f)
    // A frosted body: dense enough that text and icons passing underneath dissolve into soft colour instead of
    // fighting the labels, but still glass (the blur below is what carries the see-through feel).
    val barColor = (if (dark) Color(0xFF1C1C20) else Color.White).copy(alpha = if (dark) 0.58f else 0.62f)
    val shadowTint = if (dark) Color.Black else Color(0xFF1B2540)

    // A light frost behind the bar: the live page, blurred, inside a layer only as big as the bar. It is recorded once
    // (it points at the page's layer, so it stays current by itself) and only blurred, never refracted.
    val frost = rememberGraphicsLayer()
    val frostAt = remember { floatArrayOf(Float.NaN, Float.NaN) }
    var frostStamp by remember { mutableStateOf(0) }
    val frostBuilt = remember { booleanArrayOf(false) }

    val count = items.size
    val scope = rememberCoroutineScope()
    val currentSelected by rememberUpdatedState(selectedIndex)
    val currentOnSelect by rememberUpdatedState(onSelect)
    // Position of the lens in tab units: 0f is the first tab, 1f the second, and so on.
    val pos = remember { Animatable(selectedIndex.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    val glide = remember { spring<Float>(dampingRatio = 0.82f, stiffness = 420f) }
    val lift by animateFloatAsState(if (dragging) 1f else 0f, spring(0.62f, 600f), label = "navLift")
    // The tab the lens is nearest to; icons and labels follow it, so colour changes as the lens passes.
    val nearest by remember(count) { derivedStateOf { pos.value.roundToInt().coerceIn(0, count - 1) } }

    // Selection can also change from outside (for example "open Work" from Home): glide there too.
    LaunchedEffect(selectedIndex) {
        if (!dragging && pos.targetValue != selectedIndex.toFloat()) pos.animateTo(selectedIndex.toFloat(), glide)
    }
    LaunchedEffect(nearest) {
        if (dragging) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    /** Start the lens moving now, and switch the screen one frame later. */
    fun commit(index: Int) {
        scope.launch {
            launch { pos.animateTo(index.toFloat(), glide) }
            withFrameNanos { }
            if (index != currentSelected) currentOnSelect(index)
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
        // The bar is plain paint (one rounded fill and a hairline rim): nothing behind it is captured or blurred,
        // so scrolling content costs the bar nothing and it can never stutter the page.
        BoxWithConstraints(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .height(BarHeight)
                .onGloballyPositioned {
                    val p = it.positionInRoot()
                    if (frostAt[0].isNaN() || abs(p.x - frostAt[0]) > 0.5f || abs(p.y - frostAt[1]) > 0.5f) {
                        frostAt[0] = p.x
                        frostAt[1] = p.y
                        frostStamp++
                    }
                }
                .shadow(
                    elevation = 16.dp,
                    shape = BarShape,
                    clip = false,
                    ambientColor = shadowTint.copy(alpha = if (dark) 0.55f else 0.16f),
                    spotColor = shadowTint.copy(alpha = if (dark) 0.70f else 0.30f),
                )
                .clip(BarShape)
                .drawBehind {
                    @Suppress("UNUSED_VARIABLE") val subscribe = frostStamp
                    if (backdrop != null && Build.VERSION.SDK_INT >= 31 && !frostAt[0].isNaN()) {
                        if (!frostBuilt[0]) {
                            frostBuilt[0] = true
                            val b = 22.dp.toPx()
                            // Blur first, then lift saturation: the colour behind glows through like real glass
                            // while the shapes of text and avatars are gone. One small layer, so it stays cheap.
                            val blur = RenderEffect.createBlurEffect(b, b, Shader.TileMode.CLAMP)
                            val vivid = RenderEffect.createColorFilterEffect(
                                ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(if (dark) 1.35f else 1.6f) }),
                            )
                            frost.renderEffect = RenderEffect.createChainEffect(vivid, blur).asComposeRenderEffect()
                        }
                        val ox = frostAt[0]
                        val oy = frostAt[1]
                        frost.record { translate(-ox, -oy) { drawLayer(backdrop) } }
                        drawLayer(frost)
                    }
                    drawRect(barColor)
                }
                .background(Brush.verticalGradient(0f to Color.White.copy(alpha = if (dark) 0.12f else 0.50f), 0.55f to Color.Transparent))
                .drawBehind {
                    // Glass thickness: the lower edge turns slightly darker (light is absorbed on the way through)
                    // and a second, fainter ring sits just inside the rim, so the bar reads as a slab with depth.
                    val r = CornerRadius(size.height / 2)
                    drawRoundRect(
                        Brush.verticalGradient(
                            0.55f to Color.Transparent,
                            1f to (if (dark) Color.Black.copy(alpha = 0.28f) else Color(0xFF1B2540).copy(alpha = 0.10f)),
                        ),
                        cornerRadius = r,
                    )
                    val ring = 2.5.dp.toPx()
                    drawRoundRect(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (dark) 0.16f else 0.55f),
                            0.5f to Color.Transparent,
                            1f to Color.White.copy(alpha = if (dark) 0.07f else 0.28f),
                        ),
                        topLeft = Offset(ring, ring),
                        size = Size(size.width - ring * 2, size.height - ring * 2),
                        cornerRadius = CornerRadius(size.height / 2 - ring),
                        style = Stroke(1.dp.toPx()),
                    )
                }
                .drawBehind {
                    val r = CornerRadius(size.height / 2)
                    val w = 1.dp.toPx()
                    val inset = w / 2
                    drawRoundRect(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (dark) 0.30f else 0.95f),
                            0.35f to (if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)),
                            1f to (if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.09f)),
                        ),
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - w, size.height - w),
                        cornerRadius = r,
                        style = Stroke(w),
                    )
                }
                .padding(horizontal = 6.dp)
                .pointerInput(count) {
                    // Press and slide the lens. It is "grabbed" where it sits and eases onto the finger.
                    val slot = size.width.toFloat() / count
                    var grab = 0f
                    fun target(x: Float) = (x / slot - 0.5f - grab).coerceIn(0f, (count - 1).toFloat())
                    detectHorizontalDragGestures(
                        onDragStart = { at ->
                            dragging = true
                            grab = at.x / slot - 0.5f - pos.value
                        },
                        onDragEnd = {
                            dragging = false
                            commit(pos.value.roundToInt().coerceIn(0, count - 1))
                        },
                        onDragCancel = {
                            dragging = false
                            commit(currentSelected)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            grab *= 0.82f
                            val v = target(change.position.x)
                            scope.launch { pos.snapTo(v) }
                        },
                    )
                },
        ) {
            val total = constraints.maxWidth.toFloat()
            val slot = total / count
            val density = LocalDensity.current
            val gap = with(density) { 2.dp.toPx() }
            val insetPx = with(density) { PillInset.toPx() }
            val liftPx = with(density) { 3.dp.toPx() }
            val barH = constraints.maxHeight.toFloat()
            val pillW = (slot - gap * 2).coerceAtLeast(0f)
            val pillH = (barH - insetPx * 2).coerceAtLeast(0f)
            val pillShape = RoundedCornerShape(50)

            // The highlight has a fixed size and is only moved and stretched inside a graphics layer, so a tab change
            // never re-measures or re-lays-out anything: it is a transform on the GPU, one value per frame.
            Box(
                Modifier
                    .size(with(density) { pillW.toDp() }, with(density) { pillH.toDp() })
                    .offset { IntOffset(0, insetPx.roundToInt()) }
                    .graphicsLayer {
                        val remaining = abs((if (dragging) currentSelected.toFloat() else pos.targetValue) - pos.value).coerceAtMost(1.4f)
                        val stretch = 1f + remaining * 0.22f
                        translationX = (pos.value * slot + gap).coerceIn(0f, (total - pillW).coerceAtLeast(0f))
                        translationY = -lift * liftPx
                        scaleX = stretch + lift * 0.06f
                        scaleY = 1f + lift * 0.05f
                        // The lens floats above the bar: a small shadow that grows while it is held.
                        shadowElevation = (3f + lift * 7f) * this.density
                        shape = pillShape
                        clip = false
                        ambientShadowColor = shadowTint.copy(alpha = if (dark) 0.6f else 0.20f)
                        spotShadowColor = shadowTint.copy(alpha = if (dark) 0.75f else 0.32f)
                    }
                    .clip(pillShape)
                    .background(Color.White.copy(alpha = if (dark) 0.10f else 0.42f))
                    .background(pillColor)
                    .drawBehind {
                        val r = CornerRadius(size.height / 2)
                        // A soft sheen over the upper half and a thin rim: raised, but still plain paint.
                        drawRoundRect(
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = if (dark) 0.14f else 0.45f),
                                0.55f to Color.Transparent,
                            ),
                            cornerRadius = r,
                        )
                        val w = 1.dp.toPx()
                        drawRoundRect(
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = if (dark) 0.40f else 0.90f),
                                1f to Color.White.copy(alpha = if (dark) 0.10f else 0.40f),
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
                        selected = index == nearest,
                        onClick = {
                            if (index != nearest) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            commit(index)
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
        animationSpec = tween(160),
        label = "navTint",
    )

    val pop by animateFloatAsState(if (selected) 1.14f else 1f, spring(0.6f, 700f), label = "navPop")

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
