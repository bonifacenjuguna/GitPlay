package com.gitplay.app.ui.components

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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The real page colour. Pages make `background` clear, so glass must not read it from the scheme. */
val LocalBase = staticCompositionLocalOf { Color.Black }

/** A full screen: its own colour field, with the scheme cleared so Scaffolds and bars let it show. */
@Composable
fun GlassPage(content: @Composable () -> Unit) {
    val ambient = rememberAmbient()
    val s = MaterialTheme.colorScheme
    val dark = LocalBase.current.luminance() < 0.5f
    Box(Modifier.fillMaxSize().drawBehind { ambient(Offset.Zero) }) {
        MaterialTheme(
            colorScheme = s.copy(
                background = Color.Transparent,
                surface = (if (dark) s.surfaceContainerHigh else Color.White).copy(alpha = 0.28f),
                outline = s.onSurface.copy(alpha = 0.3f),
                outlineVariant = s.onSurface.copy(alpha = 0.12f),
                secondaryContainer = s.primary.copy(alpha = 0.22f),
                onSecondaryContainer = s.onSurface,
            ),
        ) {
            CompositionLocalProvider(LocalContentColor provides s.onSurface, content = content)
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
    float2 g = float2(sd(p + float2(1, 0)) - sd(p - float2(1, 0)), sd(p + float2(0, 1)) - sd(p - float2(0, 1)));
    float2 n = g / max(length(g), 0.001);
    float e = clamp(1.0 + sd(p) / depth, 0.0, 1.0);
    float2 bend = n * e * e * e * depth;
    float2 s = xy - bend;
    half4 c = img.eval(s);
    c.r = img.eval(s - bend * 0.15).r;
    c.b = img.eval(s + bend * 0.15).b;
    half l = dot(c.rgb, half3(0.299, 0.587, 0.114));
    c.rgb = mix(half3(l), c.rgb, 1.5);
    c.rgb += pow(e, 6.0) * abs(dot(n, float2(-0.6, -0.8))) * 0.45;
    c.rgb *= 1.0 - shade * e * e * 0.14;
    return c;
}
"""

/** The colour field behind the app. Glass needs light and colour behind it to have something to bend. */
@Composable
fun rememberAmbient(): DrawScope.(Offset) -> Unit {
    val base = LocalBase.current
    val screen = LocalWindowInfo.current.containerSize
    val strength = when {
        base == Color.Black -> 0.28f
        base.luminance() < 0.5f -> 0.40f
        else -> 0.45f
    }
    return remember(base, screen) {
        { origin ->
            val w = screen.width.toFloat()
            val h = screen.height.toFloat()
            drawRect(base)
            translate(-origin.x, -origin.y) {
                fun light(color: Long, x: Float, y: Float, r: Float) {
                    val c = Offset(w * x, h * y)
                    drawCircle(
                        Brush.radialGradient(listOf(Color(color).copy(alpha = strength), Color.Transparent), c, w * r),
                        w * r, c,
                    )
                }
                light(0xFF2F6BFF, 0.05f, 0.12f, 0.8f)
                light(0xFF8B5CF6, 1.0f, 0.42f, 0.75f)
                light(0xFF14B8C4, 0.1f, 0.78f, 0.7f)
                light(0xFFE05297, 0.95f, 1.0f, 0.6f)
            }
        }
    }
}

/**
 * Liquid Glass surface. Refraction needs Android 13; Android 12 gets frost; older gets a dense tint.
 * [backdrop] draws whatever is behind, given this surface's position. It must never include this surface.
 */
fun Modifier.liquidGlass(
    shape: Shape,
    radius: Dp,
    backdrop: DrawScope.(Offset) -> Unit,
    blur: Dp = 3.dp,
    tint: Float? = null,
): Modifier = composed {
    val layer = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    val scheme = MaterialTheme.colorScheme
    val dark = LocalBase.current.luminance() < 0.5f
    val body = if (dark) scheme.surfaceContainerHigh else Color.White
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) RuntimeShader(LENS) else null }
    val opacity = if (Build.VERSION.SDK_INT >= 31) tint ?: (if (dark) 0.24f else 0.12f) else 0.94f
    val rim = glassRim()
    val built = remember(dark, blur, radius) { arrayOf(Size.Unspecified) }

    onGloballyPositioned { origin = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            if (Build.VERSION.SDK_INT >= 31) {
                if (built[0] != size) {
                built[0] = size
                val b = blur.toPx()
                val frost = RenderEffect.createBlurEffect(b, b, Shader.TileMode.CLAMP)
                layer.renderEffect = if (Build.VERSION.SDK_INT >= 33 && shader != null) {
                    shader.setFloatUniform("size", size.width, size.height)
                    shader.setFloatUniform("radius", minOf(radius.toPx(), size.minDimension / 2))
                    shader.setFloatUniform("depth", minOf(32.dp.toPx(), size.minDimension / 2))
                    shader.setFloatUniform("shade", if (dark) 0f else 1f)
                    RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "img"), frost)
                        .asComposeRenderEffect()
                } else {
                    frost.asComposeRenderEffect()
                }
                }
                layer.record { backdrop(origin) }
                drawLayer(layer)
            }
            drawRect(body.copy(alpha = opacity))
            drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.14f), 0.45f to Color.Transparent))
        }
        .border(1.dp, rim, shape)
}
