package com.puretone.music.ui.player

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import com.puretone.music.data.prefs.BackgroundStyle
import com.puretone.music.data.prefs.FrameRateMode
import kotlin.math.cos
import kotlin.math.sin

/**
 * Optimized single-pass domain-warped organic aurora/lava mesh shader.
 * Reads animation time strictly inside the Canvas Draw phase for zero per-frame recompositions.
 */
private const val FLUID_MESH_AGSL = """
uniform float2 iResolution;
uniform float iTime;
uniform float4 color1;
uniform float4 color2;
uniform float4 color3;
uniform float4 color4;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / iResolution;
    float t = iTime;

    float2 p = uv * 2.0 - 1.0;
    float aspect = iResolution.x / max(iResolution.y, 1.0);
    p.x *= aspect * 0.72;

    float2 q = float2(
        p.x + 0.36 * sin(p.y * 1.9 + t * 0.56),
        p.y + 0.36 * cos(p.x * 1.7 - t * 0.48)
    );

    float2 c1Pos = float2(-0.42 + 0.50 * sin(t * 0.46), -0.35 + 0.42 * cos(t * 0.38));
    float2 c2Pos = float2( 0.48 + 0.45 * cos(t * 0.34 + 1.1), -0.22 + 0.46 * sin(t * 0.51));
    float2 c3Pos = float2(-0.36 + 0.48 * cos(t * 0.42 + 2.3),  0.44 + 0.36 * sin(t * 0.39));
    float2 c4Pos = float2( 0.42 + 0.46 * sin(t * 0.36 + 3.0),  0.40 + 0.38 * cos(t * 0.47));

    float2 d1v = q - c1Pos;
    float2 d2v = q - c2Pos;
    float2 d3v = q - c3Pos;
    float2 d4v = q - c4Pos;

    float w1 = exp(-dot(d1v, d1v) * 1.65);
    float w2 = exp(-dot(d2v, d2v) * 1.35);
    float w3 = exp(-dot(d3v, d3v) * 1.55);
    float w4 = exp(-dot(d4v, d4v) * 1.80);

    float sum = max(w1 + w2 + w3 + w4, 0.001);
    float3 mesh = (color1.rgb * w1 + color2.rgb * w2 + color3.rgb * w3 + color4.rgb * w4) / sum;

    float ribbon = 0.5 + 0.5 * sin(q.x * 2.9 + q.y * 2.1 + t * 0.72);
    float3 glow = mix(mesh, color4.rgb, ribbon * ribbon * 0.24);

    float edgeDist = dot(uv - 0.5, uv - 0.5);
    float vignette = clamp(1.0 - edgeDist * 0.52, 0.55, 1.0);
    float3 finalCol = mix(color2.rgb * 0.65, glow, vignette);

    return half4(finalCol, 1.0);
}
"""

@Composable
fun DynamicFluidBackground(
    palette: PlayerPalette,
    style: BackgroundStyle,
    animationSpeed: Float,
    scrimAlpha: Float,
    isPlaying: Boolean,
    frameRateMode: FrameRateMode = FrameRateMode.AUTO_DYNAMIC,
    modifier: Modifier = Modifier,
) {
    val c1 by animateColorAsState(palette.color1, tween(650), label = "c1")
    val c2 by animateColorAsState(palette.color2, tween(650), label = "c2")
    val c3 by animateColorAsState(palette.color3, tween(650), label = "c3")
    val c4 by animateColorAsState(palette.color4, tween(650), label = "c4")

    val elapsedSecState = remember { mutableFloatStateOf(0f) }
    var currentVelocity by remember { mutableFloatStateOf(if (isPlaying) 1f else 0f) }

    val shouldAnimate = style == BackgroundStyle.FLUID_MESH && animationSpeed > 0f
    val minFrameNs = if (frameRateMode == FrameRateMode.BATTERY_60) 16_000_000L else 0L

    LaunchedEffect(isPlaying, shouldAnimate, animationSpeed, frameRateMode) {
        if (!shouldAnimate) {
            currentVelocity = 0f
            return@LaunchedEffect
        }
        val targetVelocity = if (isPlaying) 1f else 0f
        if (!isPlaying && currentVelocity <= 0.001f) {
            currentVelocity = 0f
            return@LaunchedEffect
        }

        var lastFrameNanos = 0L
        while (true) {
            val done = withFrameNanos { frameNanos ->
                if (lastFrameNanos == 0L) {
                    lastFrameNanos = frameNanos
                    return@withFrameNanos false
                }
                val rawDeltaNs = frameNanos - lastFrameNanos
                if (minFrameNs > 0L && rawDeltaNs < minFrameNs) {
                    return@withFrameNanos false
                }
                val dt = (rawDeltaNs / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastFrameNanos = frameNanos

                val rampRate = if (isPlaying) 2.2f else 1.7f
                currentVelocity = if (currentVelocity < targetVelocity) {
                    (currentVelocity + dt * rampRate).coerceAtMost(targetVelocity)
                } else {
                    (currentVelocity - dt * rampRate).coerceAtLeast(targetVelocity)
                }

                elapsedSecState.floatValue += dt * animationSpeed * currentVelocity
                !isPlaying && currentVelocity <= 0.001f
            }
            if (done) {
                currentVelocity = 0f
                break
            }
        }
    }

    val timeProvider: () -> Float = remember(style) {
        { if (style == BackgroundStyle.FLUID_MESH) elapsedSecState.floatValue else 0f }
    }

    Box(modifier = modifier.fillMaxSize()) {
        when (style) {
            BackgroundStyle.OLED_BLACK -> {
                Box(Modifier.fillMaxSize().background(Color.Black))
            }
            BackgroundStyle.DARK_SOLID -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(if (palette.isLightBackground) Color(0xFFF6F6F8) else Color(0xFF14161B))
                )
            }
            BackgroundStyle.FLUID_MESH, BackgroundStyle.STATIC_BLUR -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !palette.isLightBackground) {
                    AgslFluidCanvas(c1, c2, c3, c4, timeProvider)
                } else {
                    FallbackMeshCanvas(c1, c2, c3, c4, timeProvider)
                }
            }
        }

        val effectiveScrim = if (style == BackgroundStyle.OLED_BLACK) 0f else scrimAlpha.coerceIn(0f, 0.78f)
        if (effectiveScrim > 0f) {
            val scrimBrush = remember(palette.scrimColor, effectiveScrim) {
                Brush.verticalGradient(
                    colors = listOf(
                        palette.scrimColor.copy(alpha = effectiveScrim * 0.78f),
                        palette.scrimColor.copy(alpha = effectiveScrim * 0.36f),
                        palette.scrimColor.copy(alpha = effectiveScrim * 0.85f),
                    )
                )
            }
            Box(Modifier.fillMaxSize().background(scrimBrush))
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslFluidCanvas(
    c1: Color,
    c2: Color,
    c3: Color,
    c4: Color,
    timeProvider: () -> Float,
) {
    val shader = remember { RuntimeShader(FLUID_MESH_AGSL) }
    val brush = remember(shader) { ShaderBrush(shader) }
    Canvas(modifier = Modifier.fillMaxSize()) {
        shader.setFloatUniform("iResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
        shader.setFloatUniform("iTime", timeProvider())
        shader.setFloatUniform("color1", c1.red, c1.green, c1.blue, 1f)
        shader.setFloatUniform("color2", c2.red, c2.green, c2.blue, 1f)
        shader.setFloatUniform("color3", c3.red, c3.green, c3.blue, 1f)
        shader.setFloatUniform("color4", c4.red, c4.green, c4.blue, 1f)
        drawRect(brush = brush)
    }
}

@Composable
private fun FallbackMeshCanvas(
    c1: Color,
    c2: Color,
    c3: Color,
    c4: Color,
    timeProvider: () -> Float,
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val time = timeProvider()
        drawRect(color = c2)
        val w = size.width
        val h = size.height
        val r = maxOf(w, h) * 0.68f

        val p1 = Offset(w * (0.26f + 0.24f * sin(time * 0.55f)), h * (0.24f + 0.22f * cos(time * 0.43f)))
        val p2 = Offset(w * (0.76f + 0.22f * cos(time * 0.41f + 1.2f)), h * (0.34f + 0.24f * sin(time * 0.58f)))
        val p3 = Offset(w * (0.32f + 0.25f * cos(time * 0.49f + 2.4f)), h * (0.76f + 0.20f * sin(time * 0.44f)))
        val p4 = Offset(w * (0.72f + 0.22f * sin(time * 0.52f + 0.7f)), h * (0.72f + 0.22f * cos(time * 0.47f)))

        drawCircle(
            brush = Brush.radialGradient(colors = listOf(c1.copy(alpha = 0.92f), Color.Transparent), center = p1, radius = r),
            radius = r,
            center = p1,
        )
        drawCircle(
            brush = Brush.radialGradient(colors = listOf(c3.copy(alpha = 0.88f), Color.Transparent), center = p2, radius = r * 0.92f),
            radius = r * 0.92f,
            center = p2,
        )
        drawCircle(
            brush = Brush.radialGradient(colors = listOf(c4.copy(alpha = 0.85f), Color.Transparent), center = p3, radius = r * 0.88f),
            radius = r * 0.88f,
            center = p3,
        )
        drawCircle(
            brush = Brush.radialGradient(colors = listOf(c1.copy(alpha = 0.72f), Color.Transparent), center = p4, radius = r * 0.78f),
            radius = r * 0.78f,
            center = p4,
        )
    }
}
