package com.gitplay.app.ui.components

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

/** The real page colour. Pages make `background` clear, so glass must not read it from the scheme. */
val LocalBase = staticCompositionLocalOf { Color.Black }

/** A full screen: its own colour field, with the scheme cleared so Scaffolds and bars let it show. */
@Composable
fun GlassPage(maxWidth: androidx.compose.ui.unit.Dp = ReadableWidth, content: @Composable () -> Unit) {
    val ambient = rememberAmbient()
    val s = MaterialTheme.colorScheme
    val dark = LocalBase.current.luminance() < 0.5f
    // A fresh ColorScheme makes every reader below recompose, so build it once per theme, not once per pass.
    val pageScheme = remember(s, dark) {
        s.copy(
            background = Color.Transparent,
            surface = (if (dark) s.surfaceContainerHigh else Color.White).copy(alpha = 0.28f),
            outline = s.onSurface.copy(alpha = 0.3f),
            outlineVariant = s.onSurface.copy(alpha = 0.12f),
            secondaryContainer = s.primary.copy(alpha = if (dark) 0.18f else 0.10f),
            onSecondaryContainer = s.onSurface,
        )
    }
    Box(Modifier.fillMaxSize().drawBehind { ambient(Offset.Zero) }) {
        MaterialTheme(colorScheme = pageScheme) {
            CompositionLocalProvider(LocalContentColor provides s.onSurface) {
                Box(Modifier.fillMaxSize().wrapContentWidth().widthIn(max = maxWidth).fillMaxSize()) { content() }
            }
        }
    }
}

/** Rounded-rect lens: bends and splits light near the rim, lifts saturation, adds a specular edge. */
private const val LENS = """
uniform shader img;
uniform float2 size;
uniform float radius;
uniform float depth;
uniform float shade;
float sd(float2 p) {
    float2 q = abs(p) - size * 0.5 + radius;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}
half4 main(float2 xy) {
    float2 p = xy - size * 0.5;
    // Deep inside the surface nothing bends, so skip the edge maths for most pixels.
    if (sd(p) < -depth) return img.eval(xy);
    float2 g = float2(sd(p + float2(1, 0)) - sd(p - float2(1, 0)), sd(p + float2(0, 1)) - sd(p - float2(0, 1)));
    float2 n = g / max(length(g), 0.001);
    float e = clamp(1.0 + sd(p) / depth, 0.0, 1.0);
    float2 bend = n * e * e * e * depth;
    float2 s = xy - bend;
    half4 c = img.eval(s);
    c.rgb += pow(e, 6.0) * abs(dot(n, float2(-0.6, -0.8))) * 0.45;
    c.rgb *= 1.0 - shade * e * e * 0.14;
    return c;
}
"""

/** How much smaller the cached ambient field is than the screen. It is only soft light, so a quarter is plenty. */
private const val AMBIENT_DOWNSCALE = 4

/** The surface must move this far (px) before its glass background is re-recorded. The field is smooth, so it is invisible. */
private const val RECORD_STEP = 48f

private object AmbientCache {
    var bitmap: ImageBitmap? = null
    var key: Triple<Int, Int, Int>? = null
}

private fun DrawScope.paintAmbient(base: Color, w: Float, h: Float) {
    val dark = base.luminance() < 0.5f
    drawRect(base)
    fun light(color: Color, alpha: Float, x: Float, y: Float, r: Float) {
        val c = Offset(w * x, h * y)
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), c, w * r), w * r, c)
    }
    if (dark) {
        // AMOLED keeps its floor black; graphite gets a little more light to bend.
        val k = if (base == Color.Black) 0.55f else 1f
        light(Color.White, 0.10f * k, 0.05f, 0.12f, 0.80f)
        light(Color.White, 0.06f * k, 1.00f, 0.45f, 0.75f)
        light(Color.White, 0.05f * k, 0.10f, 0.80f, 0.70f)
    } else {
        light(Color.White, 0.95f, 0.05f, 0.12f, 0.85f)
        light(Color.Black, 0.06f, 1.00f, 0.45f, 0.75f)
        light(Color.Black, 0.05f, 0.10f, 0.85f, 0.70f)
    }
}

/** The ambient field painted once (small) and shared, so drawing it later is a single textured quad. */
private fun ambientBitmap(base: Color, screenW: Int, screenH: Int): ImageBitmap {
    val key = Triple(base.toArgb(), screenW, screenH)
    synchronized(AmbientCache) {
        val hit = AmbientCache.bitmap
        if (hit != null && AmbientCache.key == key) return hit
        val bw = (screenW / AMBIENT_DOWNSCALE).coerceAtLeast(1)
        val bh = (screenH / AMBIENT_DOWNSCALE).coerceAtLeast(1)
        val bitmap = ImageBitmap(bw, bh)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(bw.toFloat(), bh.toFloat())) {
            paintAmbient(base, bw.toFloat(), bh.toFloat())
        }
        AmbientCache.bitmap = bitmap
        AmbientCache.key = key
        return bitmap
    }
}

/**
 * The field behind the app: no hue, only light. True black (dark) or soft grey-white (light) with a few
 * faint pools of light, so glass still has something to bend without any colour showing through.
 *
 * The light is rendered once into a small bitmap and then only drawn, instead of building three gradient
 * shaders on every frame for every page and every glass surface.
 */
@Composable
fun rememberAmbient(): DrawScope.(Offset) -> Unit {
    val base = LocalBase.current
    val screen = LocalWindowInfo.current.containerSize
    return remember(base, screen) {
        val image = ambientBitmap(base, screen.width, screen.height)
        val dst = IntSize(screen.width, screen.height)
        val paint: DrawScope.(Offset) -> Unit = { origin ->
            drawRect(base)
            drawImage(
                image,
                dstOffset = IntOffset((-origin.x).roundToInt(), (-origin.y).roundToInt()),
                dstSize = dst,
                filterQuality = FilterQuality.Low,
            )
        }
        paint
    }
}

/**
 * Liquid Glass surface. Refraction needs Android 13; Android 12 gets frost; older gets a dense tint.
 * [backdrop] draws whatever is behind, given this surface's position. It must never include this surface.
 *
 * [exact] is for glass that sits over live, moving content (the nav bar, the drawer): its backdrop follows every
 * pixel of movement. Everything else sits over the smooth ambient field and only refreshes after a short move,
 * which keeps scrolling lists of cards cheap.
 *
 * [depth] is how far in from the rim the glass bends light. Small surfaces want a shallow lens so their middle stays readable.
 */
fun Modifier.liquidGlass(
    shape: Shape,
    radius: Dp,
    backdrop: DrawScope.(Offset) -> Unit,
    blur: Dp = 3.dp,
    tint: Float? = null,
    exact: Boolean = false,
    depth: Dp = 32.dp,
): Modifier = composed {
    val layer = rememberGraphicsLayer()
    val scheme = MaterialTheme.colorScheme
    val dark = LocalBase.current.luminance() < 0.5f
    val body = if (dark) scheme.surfaceContainerHigh else Color.White
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) RuntimeShader(LENS) else null }
    val opacity = if (Build.VERSION.SDK_INT >= 31) tint ?: (if (dark) 0.30f else 0.42f) else 0.94f
    val rim = glassRim()
    val sheen = remember { Brush.verticalGradient(0f to Color.White.copy(alpha = 0.14f), 0.45f to Color.Transparent) }
    val step = if (exact) 0.5f else RECORD_STEP
    val built = remember(dark, blur, radius, depth) { arrayOf(Size.Unspecified) }
    // Where this surface is, kept outside the snapshot system so scrolling does not invalidate every card each frame.
    val pos = remember { floatArrayOf(0f, 0f) }
    // What the backdrop layer last recorded: x, y, width, height. NaN means nothing yet.
    val rec = remember(dark, backdrop) { floatArrayOf(Float.NaN, Float.NaN, -1f, -1f) }
    var stamp by remember { mutableIntStateOf(0) }

    onGloballyPositioned {
        val p = it.positionInRoot()
        pos[0] = p.x
        pos[1] = p.y
        if (rec[0].isNaN() || abs(p.x - rec[0]) > step || abs(p.y - rec[1]) > step) stamp++
    }
        .clip(shape)
        .drawBehind {
            @Suppress("UNUSED_VARIABLE") val subscribe = stamp
            if (Build.VERSION.SDK_INT >= 31) {
                if (built[0] != size) {
                    built[0] = size
                    val b = blur.toPx()
                    val frost = RenderEffect.createBlurEffect(b, b, Shader.TileMode.CLAMP)
                    layer.renderEffect = if (Build.VERSION.SDK_INT >= 33 && shader != null) {
                        shader.setFloatUniform("size", size.width, size.height)
                        shader.setFloatUniform("radius", minOf(radius.toPx(), size.minDimension / 2))
                        shader.setFloatUniform("depth", minOf(depth.toPx(), size.minDimension / 2))
                        shader.setFloatUniform("shade", if (dark) 0f else 1f)
                        RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "img"), frost)
                            .asComposeRenderEffect()
                    } else {
                        frost.asComposeRenderEffect()
                    }
                }
                val ox = pos[0]
                val oy = pos[1]
                if (rec[0].isNaN() || rec[2] != size.width || rec[3] != size.height ||
                    abs(ox - rec[0]) > step || abs(oy - rec[1]) > step
                ) {
                    rec[0] = ox
                    rec[1] = oy
                    rec[2] = size.width
                    rec[3] = size.height
                    val origin = Offset(ox, oy)
                    layer.record { backdrop(origin) }
                }
                drawLayer(layer)
            }
            drawRect(body.copy(alpha = opacity))
            drawRect(sheen)
        }
        .border(1.dp, rim, shape)
}
