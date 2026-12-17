package hrln.interactive.phone2.designsystem.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.text.style.TextOverflow
import hrln.interactive.phone2.designsystem.GradientPair
import hrln.interactive.phone2.designsystem.Phone2
import hrln.interactive.phone2.designsystem.Size
import hrln.interactive.phone2.designsystem.Spacing
import kotlinx.coroutines.isActive
import kotlin.math.floor
import kotlin.math.sin

// The PS3-style wallpaper. The wave is a full-screen shader; the drifting specks are drawn as
// ordinary canvas circles instead of a per-pixel loop, and the drift updates at a capped rate so a
// high-refresh screen doesn't pay for a full-screen shader redraw on every UI frame.

/**
 * The Vita wallpaper, after the PS3 home screen: a [colors] gradient with the XMB wave across it,
 * drifting on its own and moving with [scroll] (pages swiped, fractional). Both lambdas are read while
 * drawing, so swiping and the drift redraw without recomposing. [moving] off (Settings › Look) holds
 * the wave still; it still follows swipes.
 */
@Composable
fun VitaWallpaper(colors: () -> GradientPair, scroll: () -> Float, modifier: Modifier = Modifier, moving: Boolean = true) {
    // A still wallpaper is a plain gradient: no full-screen shader, no sparkles, nothing to redraw.
    if (!moving) {
        Canvas(modifier) {
            val g = colors()
            drawRect(Brush.verticalGradient(listOf(g.start, g.end)))
        }
        return
    }
    val drift = remember { mutableFloatStateOf(0f) }
    if (moving) {
        val loop = Phone2.motion.duration.ambient
        LaunchedEffect(loop) {
            var last = 0L
            val minDelta = 1_000_000_000L / WALLPAPER_FPS
            val loopNs = loop * 1_000_000L
            while (isActive) {
                withFrameNanos { now ->
                    if (last == 0L) {
                        last = now
                        return@withFrameNanos
                    }
                    val dt = now - last
                    if (dt < minDelta) return@withFrameNanos
                    last = now
                    drift.value = (drift.value + dt / loopNs.toFloat()) % 1f
                }
            }
        }
    } else SideEffect { drift.value = 0f }
    val t: () -> Float = { drift.value }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) XmbWave(colors, scroll, t, modifier)
    else LineWave(colors, scroll, t, modifier)
}

/** The wallpaper covers the whole screen, so drawing it faster than this only burns GPU time. */
private const val WALLPAPER_FPS = 20

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun XmbWave(colors: () -> GradientPair, scroll: () -> Float, t: () -> Float, modifier: Modifier) {
    val rim = vita.rim
    val ink = vita.ink
    val shader = remember { RuntimeShader(XMB_WAVE) }
    Canvas(modifier) {
        val g = colors()
        val theta = TAU * t()
        val shift = scroll() * size.width * Size.wallpaperParallax
        shader.setFloatUniform("res", size.width, size.height)
        shader.setFloatUniform("theta", theta)
        shader.setFloatUniform("shift", shift)
        shader.setFloatUniform("px", density)
        shader.setColorUniform("top", g.start.toArgb())
        shader.setColorUniform("bottom", g.end.toArgb())
        shader.setColorUniform("glow", rim.toArgb())
        shader.setColorUniform("shade", lerp(g.end, ink, 0.22f).toArgb())
        drawRect(ShaderBrush(shader))
        for (s in sparkles(size.width, size.height, theta, shift, density)) {
            val center = Offset(s.x, s.y)
            val core = s.radius * 2f
            drawCircle(
                Brush.radialGradient(0f to rim.copy(alpha = 0.85f * s.alpha), 1f to Color.Transparent, center = center, radius = core),
                radius = core, center = center, blendMode = BlendMode.Plus,
            )
            val halo = 20f * density
            drawCircle(
                Brush.radialGradient(0f to rim.copy(alpha = 0.12f * s.alpha), 1f to Color.Transparent, center = center, radius = halo),
                radius = halo, center = center, blendMode = BlendMode.Plus,
            )
        }
    }
}

private data class Sparkle(val x: Float, val y: Float, val radius: Float, val alpha: Float)

private fun fract(v: Float): Float = v - floor(v)
private fun hash(n: Float): Float = fract(sin(n) * 43758.5453f)

private fun sheetCenter(x: Float, i: Float, resX: Float, resY: Float, theta: Float): Float {
    val u = x / resX
    return resY * (0.6f + 0.012f * i) +
        resY * 0.032f * (sin(u * TAU * 0.4f + theta + i * 2.3f) + 0.5f * sin(u * TAU * 0.85f - 2f * theta + i * 1.1f))
}

/** Same positions and twinkle as the old AGSL loop, computed for 26 points instead of every pixel. */
private fun sparkles(resX: Float, resY: Float, theta: Float, shift: Float, px: Float): List<Sparkle> {
    val out = ArrayList<Sparkle>(SPARKLE_COUNT)
    for (k in 0 until SPARKLE_COUNT) {
        val fk = k.toFloat()
        val laps = 1f + floor(hash(fk * 3.1f + 7f) * 2f)
        val x = fract(hash(fk * 1.7f + 1f) - laps * theta / TAU - shift * 0.8f / resX) * (resX + 40f * px) - 20f * px
        val y = sheetCenter(x + shift, 0f, resX, resY, theta) +
            (hash(fk * 5.3f + 3f) - 0.5f) * resY * 0.17f +
            6f * px * sin(laps * theta + fk)
        val tw = 0.35f + 0.65f * (0.5f + 0.5f * sin(theta * (2f + floor(hash(fk * 9.1f) * 3f)) + fk * 1.7f))
        val radius = (0.9f + 0.8f * hash(fk * 2.9f + 5f)) * px
        if (x < -40f * px || x > resX + 40f * px || y < -40f * px || y > resY + 40f * px) continue
        out += Sparkle(x, y, radius, tw)
    }
    return out
}

private const val SPARKLE_COUNT = 26

/**
 * The XMB wave (AGSL). Every motion term turns a whole number of times per loop (θ, 2θ, −θ), so the
 * drift repeats seamlessly. Units: `px` is one dp in pixels. The specks are drawn by [XmbWave].
 */
private const val XMB_WAVE = """
uniform float2 res;
uniform float theta;
uniform float shift;
uniform float px;
layout(color) uniform half4 top;
layout(color) uniform half4 bottom;
layout(color) uniform half4 glow;
layout(color) uniform half4 shade;

const float TAU = 6.2831853;

float center(float x, float i) {
    float u = x / res.x;
    return res.y * (0.6 + 0.012 * i)
        + res.y * 0.032 * (sin(u * TAU * 0.4 + theta + i * 2.3) + 0.5 * sin(u * TAU * 0.85 - 2.0 * theta + i * 1.1));
}
float halfWidth(float x, float i) {
    float u = x / res.x;
    float dir = i > 0.5 ? -1.0 : 1.0;
    return res.y * 0.05 * sin(u * TAU * (0.5 + 0.15 * i) + dir * theta + i * 1.9 + 0.6);
}

float2 sheet(float2 p, float i) {
    float x = p.x + shift * (1.0 + 0.25 * i);
    float c = center(x, i);
    float hw = halfWidth(x, i);
    float a = abs(hw);
    float v = p.y - c;
    float turn = 1.0 - a / (res.y * 0.05);
    float e1 = abs(v - hw);
    float e2 = abs(v + hw);
    float core = exp(-(e1 * e1) / (0.8 * px * px)) + exp(-(e2 * e2) / (0.8 * px * px));
    float halo = exp(-e1 / (6.0 * px)) + exp(-e2 / (6.0 * px));
    float inside = 1.0 - smoothstep(a - 1.5 * px, a + 1.5 * px, abs(v));
    float r = clamp(v / max(a, px), -1.0, 1.0);
    float fill = inside * (0.1 + 0.3 * turn * turn) * (0.8 - 0.2 * r);
    float fibre = 0.0;
    for (int f = 1; f < 3; f++) {
        float fd = abs(abs(v) - a * float(f) * 0.2);
        fibre += exp(-(fd * fd) / (0.5 * px * px));
    }
    fibre *= inside * 0.1;
    float light = core * (0.55 + 0.3 * turn) + halo * 0.09 + fill + fibre;
    float under = inside * 0.08 * smoothstep(-0.2, 1.0, r) * (1.0 - turn);
    return float2(light, under);
}

half4 main(float2 p) {
    float2 uv = p / res;
    half3 col = mix(top.rgb, bottom.rgb, half(smoothstep(0.0, 1.0, uv.y)));
    float hz = (uv.y - 0.6) / 0.2;
    float haze = exp(-hz * hz);
    col = mix(col, glow.rgb, half(0.22 * haze));
    float vig = smoothstep(0.45, 1.15, length((uv - float2(0.5, 0.58)) * float2(1.1, 0.85)));
    col = mix(col, shade.rgb, half(0.18 * vig));
    float2 a = sheet(p, 0.0);
    float2 b = sheet(p, 1.0);
    col = mix(col, shade.rgb, half(clamp(a.y + b.y, 0.0, 0.5)));
    float light = a.x + b.x;
    col = mix(col, glow.rgb, half(clamp(light, 0.0, 1.0)));
    return half4(col, 1.0);
}
"""

private class Bokeh(val x: Float, val y: Float, val r: Float, val alpha: Float)

private val BOKEH = listOf(
    Bokeh(0.13f, 0.27f, 0.28f, 0.35f), Bokeh(0.87f, 0.14f, 0.2f, 0.45f),
    Bokeh(0.86f, 0.81f, 0.33f, 0.3f), Bokeh(0.17f, 0.79f, 0.09f, 0.5f),
)
private const val LINES = 9
private const val TAU = 6.2831855f

@Composable
private fun LineWave(colors: () -> GradientPair, scroll: () -> Float, drift: () -> Float, modifier: Modifier) {
    val rim = vita.rim
    val ink = vita.ink
    Canvas(modifier) {
        val t = drift()
        val g = colors()
        drawRect(Brush.verticalGradient(listOf(g.start, g.end)))
        val w = size.width
        val h = size.height
        val shift = scroll() * w * Size.wallpaperParallax
        BOKEH.forEach { b ->
            val r = b.r * w
            val span = w + 2 * r
            val x = ((b.x * w - shift * 0.6f + r) % span + span) % span - r
            drawCircle(rim, radius = r, center = Offset(x, b.y * h), alpha = b.alpha)
        }
        val theta = TAU * t
        val k1 = TAU / (w * 1.7f)
        val k2 = TAU / (w * 0.9f)
        val k3 = TAU / (w * 2.6f)
        val cy = h * 0.6f
        val amp = h * 0.045f
        val spread = h * 0.07f
        fun y(x: Float, u: Float): Float {
            val sx = x + shift
            return cy +
                amp * sin(k1 * sx + theta) * (1f + 0.5f * u) +
                amp * 0.6f * sin(k2 * sx - 2 * theta + u * 1.3f) +
                u * spread * (0.6f + 0.4f * sin(k3 * sx + theta))
        }
        val step = w / 48f
        fun line(u: Float) = Path().apply {
            moveTo(0f, y(0f, u))
            var x = step
            while (x <= w + step) { lineTo(x, y(x, u)); x += step }
        }
        val top = line(-0.5f)
        val band = Path().apply {
            addPath(top)
            var x = w + step
            while (x >= 0f) { lineTo(x, y(x, 0.5f)); x -= step }
            close()
        }
        drawPath(band, rim, alpha = 0.16f)
        val tint = lerp(g.end, ink, 0.18f)
        repeat(LINES) { i ->
            val u = i / (LINES - 1f) - 0.5f
            val edge = 1f - kotlin.math.abs(u) * 1.2f
            drawPath(line(u), if (i % 3 == 1) tint else rim, alpha = 0.35f + 0.5f * edge, style = Stroke(1f + 1.4f * edge))
        }
    }
}

/**
 * Now Playing strip (Components › Now playing strip).
 */
@Composable
fun LiveStrip(
    face: SphereFace,
    caption: String,
    title: String,
    detail: String,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = Phone2.type.vita
    val shape = RoundedCornerShape(Size.liveStrip / 2)
    Row(
        modifier
            .fillMaxWidth()
            .height(Size.liveStrip)
            .glass(shape, vita.nowPlaying.brush, vita, dropY = Spacing.s8, dropBlur = Spacing.s24, drop = vita.listenAccent.copy(alpha = 0.15f))
            .clickable(onClick = onClick)
            .padding(start = Spacing.s10, end = Spacing.s14),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Sphere(face, Size.sphereLarge)
        Column(Modifier.weight(1f)) {
            BasicText(caption.uppercase(), style = type.caption.copy(color = vita.listenAccent))
            BasicText(title, style = type.item.copy(color = vita.ink, fontWeight = type.label.fontWeight), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(detail, style = type.body.copy(color = vita.mute), maxLines = 1)
        }
        Box(
            Modifier
                .size(Size.sphere)
                .dropShadow(CircleShape, Shadow(radius = Spacing.s10, color = vita.play.end.copy(alpha = 0.35f), offset = down(Spacing.s2 + Size.rimThin)))
                .glass(CircleShape, vita.play.brush, vita, dropY = Spacing.s2, dropBlur = Spacing.s2)
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) { Glyph(Mdi.play, vita.rim, Size.icon + Spacing.s2) }
    }
}
