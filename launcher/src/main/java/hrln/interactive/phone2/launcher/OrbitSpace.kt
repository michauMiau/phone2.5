package hrln.interactive.phone2.launcher

import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp
import hrln.interactive.phone2.designsystem.Phone2
import hrln.interactive.phone2.designsystem.Size
import hrln.interactive.phone2.designsystem.Spacing
import hrln.interactive.phone2.designsystem.components.Bubble
import hrln.interactive.phone2.designsystem.components.GlassPill
import hrln.interactive.phone2.designsystem.components.Sphere
import hrln.interactive.phone2.designsystem.components.SphereFace
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** An open app space: the app, where its bubble was (root px), and its shortcuts. */
data class OpenSpace(val app: LaunchableApp, val anchor: Rect?, val shortcuts: List<AppShortcut>)

/**
 * Where the shortcuts sit, as px offsets from the bubble's centre (app-space.md › Orbit layout).
 * They fan out on an arc around the bubble, or sit in a two-column cluster beside it when the
 * bubble is in a corner; every direction, spacing and radius is tried and the one that keeps each
 * sphere and its name pill inside [area], clear of the bubble and of each other, and pointing most
 * towards open space, wins.
 */
private fun Density.spots(n: Int, anchor: Offset, area: androidx.compose.ui.geometry.Rect): List<Offset> {
    if (n == 0) return emptyList()
    val half = maxOf(Size.orbitSphere.toPx(), Size.orbitSpread.toPx()) / 2
    val up = Size.orbitSphere.toPx() / 2
    val down = (Size.orbitSphere / 2 + Spacing.s6 + Size.pill).toPx()
    val gap = Spacing.s8.toPx()
    val bubble = (Size.orbitBubble / 2).toPx() + gap
    fun box(o: Offset) = androidx.compose.ui.geometry.Rect(anchor.x + o.x - half, anchor.y + o.y - up, anchor.x + o.x + half, anchor.y + o.y + down)
    fun overlap(a: androidx.compose.ui.geometry.Rect, b: androidx.compose.ui.geometry.Rect): Float {
        val i = a.intersect(b)
        return if (i.width > 0f && i.height > 0f) i.width * i.height else 0f
    }
    val bubbleBox = androidx.compose.ui.geometry.Rect(anchor.x - bubble, anchor.y - bubble, anchor.x + bubble, anchor.y + bubble)
    // Lean towards the middle of the screen, with a slight preference for above the bubble
    val lean = Offset((area.center.x - anchor.x) / area.width, (area.center.y - anchor.y) / area.height - 0.25f)
    val preferred = atan2(lean.y, lean.x)
    val base = hypot(Size.orbitSpread.toPx(), Size.orbitRise.toPx())

    // Arcs around the bubble, and a compact two-column cluster beside it for corners where an arc
    // can't fit; each candidate is (direction, radius, spacing in degrees, offsets)
    data class Candidate(val dir: Float, val radius: Float, val stepDeg: Int, val offsets: List<Offset>)
    val candidates = buildList {
        val radii = listOf(base, base + Spacing.s24.toPx(), base + Spacing.s24.toPx() * 2)
        for (radius in radii) for (stepDeg in 45..100 step 5) for (dirDeg in 0 until 360 step 6) {
            val dir = Math.toRadians(dirDeg.toDouble()).toFloat()
            val step = Math.toRadians(stepDeg.toDouble()).toFloat()
            add(Candidate(dir, radius, stepDeg, (0 until n).map { i ->
                val t = dir + (i - (n - 1) / 2f) * step
                Offset(cos(t) * radius, sin(t) * radius)
            }))
        }
        val cols = minOf(n, 2)
        val rows = (n + 1) / 2
        val colPitch = half * 2 + gap
        val rowPitch = up + down + gap
        for (radius in radii) for (dirDeg in 0 until 360 step 6) {
            val dir = Math.toRadians(dirDeg.toDouble()).toFloat()
            val g = Offset(cos(dir) * radius, sin(dir) * radius)
            add(Candidate(dir, radius, 100, (0 until n).map { i ->
                g + Offset(((i % cols) - (cols - 1) / 2f) * colPitch, ((i / cols) - (rows - 1) / 2f) * rowPitch)
            }))
        }
    }

    var best: List<Offset> = emptyList()
    var bestScore = Float.MAX_VALUE
    for ((dir, radius, stepDeg, offsets) in candidates) {
        val boxes = offsets.map(::box)
        var bad = 0f
        for (bx in boxes) {
            bad += maxOf(0f, area.left - bx.left) + maxOf(0f, bx.right - area.right) +
                maxOf(0f, area.top - bx.top) + maxOf(0f, bx.bottom - area.bottom)
            bad += overlap(bx, bubbleBox) / gap
        }
        for (i in boxes.indices) for (j in i + 1 until boxes.size) {
            bad += overlap(boxes[i].inflate(gap / 2), boxes[j].inflate(gap / 2)) / gap
        }
        var turn = abs(dir - preferred) % (2 * PI.toFloat())
        if (turn > PI) turn = 2 * PI.toFloat() - turn
        val score = bad * 1000f + turn * 100f + (radius - base) / gap + stepDeg / 10f
        if (score < bestScore) { bestScore = score; best = offsets }
    }
    // Whatever wins, keep it on screen, and read it like text: the app's first item top-left
    val band = Spacing.s24.toPx()
    return best.sortedWith(compareBy({ (it.y / band).roundToInt() }, { it.x })).map { o ->
        Offset(
            (anchor.x + o.x).coerceIn(area.left + half, maxOf(area.left + half, area.right - half)) - anchor.x,
            (anchor.y + o.y).coerceIn(area.top + up, maxOf(area.top + up, area.bottom - down)) - anchor.y,
        )
    }
}

/**
 * App space · Orbit (design/specs/app-space.md): over a veil, the tapped bubble grows where it is
 * to `size/orbitBubble` (the grid hides its own copy meanwhile); its shortcuts fly out one after
 * another on the bouncy spring into whichever side of it has room, each with a name pill. Tapping
 * the bubble again opens the app; tapping a shortcut opens that; tapping outside closes. [top] /
 * [bottom] keep the shortcuts clear of the category bar and the navigation bar. [onClosed] runs once the close animation has finished.
 */
@Composable
fun OrbitSpace(
    space: OpenSpace,
    open: Boolean,
    badge: Int,
    top: Dp,
    bottom: Dp,
    onOpenApp: (Rect?) -> Unit,
    onShortcut: (AppShortcut, Rect?) -> Unit,
    onClose: () -> Unit,
    onClosed: () -> Unit,
) = OrbitSpace(
    SphereFace.Icon(space.app.icon), "Open ${space.app.label}", space.anchor, space.shortcuts,
    open, badge, top, bottom, onOpenApp, onShortcut, onClose, onClosed,
)

/**
 * The orbit around any sphere: [face] grows at [anchor] (root px, or the screen's centre) and
 * [shortcuts] sweep out around it on arcs, orbiting the bubble as they settle into their spots.
 * The pool table's long-press uses it with the cue ball.
 */
@Composable
fun OrbitSpace(
    face: SphereFace,
    label: String,
    anchor: Rect?,
    shortcuts: List<AppShortcut>,
    open: Boolean,
    badge: Int,
    top: Dp,
    bottom: Dp,
    onOpenApp: (Rect?) -> Unit,
    onShortcut: (AppShortcut, Rect?) -> Unit,
    onClose: () -> Unit,
    onClosed: () -> Unit,
) {
    val vita = Phone2.vita
    val type = Phone2.type.vita
    val motion = Phone2.motion
    val density = LocalDensity.current
    val p = remember(anchor, shortcuts) { Animatable(0f) }
    val outs = remember(anchor, shortcuts) { shortcuts.map { Animatable(0f) } }
    LaunchedEffect(anchor, shortcuts, open) {
        coroutineScope {
            if (open) {
                launch { p.animateTo(1f, motion.spring.firm.spec()) }
                outs.forEachIndexed { i, a -> launch { delay(i * STAGGER_MS); a.animateTo(1f, motion.spring.bouncy.spec()) } }
            } else {
                launch { p.animateTo(0f, motion.spring.firm.spec()) }
                outs.forEach { a -> launch { a.animateTo(0f, motion.spring.firm.spec()) } }
            }
        }
        if (!open) onClosed()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        // The bubble stays where it is; the shortcuts go wherever there's room around it
        val center = anchor?.let { Offset(it.exactCenterX(), it.exactCenterY()) } ?: Offset(w / 2, h / 2)
        val spots = remember(anchor, shortcuts, w, h, top, bottom) {
            with(density) {
                val edge = Spacing.s8.toPx()
                spots(
                    shortcuts.size, center,
                    androidx.compose.ui.geometry.Rect(edge, top.toPx() + edge, w - edge, h - bottom.toPx() - edge),
                )
            }
        }
        fun bubbleRect(d: Density): Rect = with(d) {
            val r = (Size.orbitBubble / 2).toPx()
            Rect((center.x - r).roundToInt(), (center.y - r).roundToInt(), (center.x + r).roundToInt(), (center.y + r).roundToInt())
        }

        // Veil over the home; tapping it closes the space
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = p.value.coerceIn(0f, 1f) * 0.85f }
                .background(vita.veil)
                .clickable(remember { MutableInteractionSource() }, null, enabled = open, onClick = onClose),
        )

        // Shortcuts orbit out from the bubble: each rides an arc around the centre, its radius
        // growing while its angle sweeps in from behind, like a satellite settling into orbit
        shortcuts.forEachIndexed { i, sc ->
            val (dx, dy) = spots[i]
            val a = outs[i]
            val radius = hypot(dx, dy)
            val angle = atan2(dy, dx)
            Column(
                Modifier
                    .placeAt {
                        val v = a.value
                        val r = radius * v
                        val t = angle - ORBIT_SWEEP * (1f - v)
                        Offset(center.x + cos(t) * r, center.y + sin(t) * r)
                    }
                    .graphicsLayer {
                        val v = a.value
                        alpha = v.coerceIn(0f, 1f)
                        scaleX = lerp(0.3f, 1f, v.coerceAtLeast(0f)); scaleY = scaleX
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.s6),
            ) {
                val rect = with(density) {
                    val r = (Size.orbitSphere / 2).toPx()
                    val x = center.x + dx
                    val y = center.y + dy
                    Rect((x - r).roundToInt(), (y - r).roundToInt(), (x + r).roundToInt(), (y + r).roundToInt())
                }
                Sphere(
                    sc.face ?: face,
                    Size.orbitSphere,
                    Modifier.clip(CircleShape).clickable(enabled = open) { onShortcut(sc, rect) },
                )
                GlassPill(
                    onClick = { onShortcut(sc, rect) },
                    modifier = Modifier.widthIn(max = Size.orbitSpread),
                ) {
                    BasicText(
                        sc.label, style = type.body.copy(color = vita.ink, fontWeight = type.label.fontWeight),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = Spacing.s8),
                    )
                }
            }
        }

        // The bubble grows in place; tap it again to open
        Box(
            Modifier
                .placeAt(sphereCentred = false) { center }
                .graphicsLayer { val s = lerp(1f, Size.orbitBubble / Size.bubble, p.value); scaleX = s; scaleY = s },
        ) {
            Bubble(
                face = face,
                badge = badge,
                selected = open,
                contentDescription = label,
                onClick = { onOpenApp(bubbleRect(density)) },
            )
        }
    }
}

/**
 * Places the content so its centre (or, for a column, its first child's centre: the sphere sits on
 * the point and the label hangs below) lands on [point], read at placement so animating it only
 * re-places. Takes the parent's full size so it can sit anywhere.
 */
private fun Modifier.placeAt(sphereCentred: Boolean = true, point: Density.() -> Offset): Modifier = layout { m, c ->
    val pl = m.measure(Constraints())
    layout(c.maxWidth, c.maxHeight) {
        val o = point()
        val y = if (sphereCentred) o.y - Size.orbitSphere.toPx() / 2 else o.y - pl.height / 2f
        pl.place((o.x - pl.width / 2f).roundToInt(), y.roundToInt())
    }
}

private const val STAGGER_MS = 40L

/** How far each shortcut sweeps around the bubble's centre on its way out: the orbit's arc. */
private const val ORBIT_SWEEP = 1.9f // ≈109°
