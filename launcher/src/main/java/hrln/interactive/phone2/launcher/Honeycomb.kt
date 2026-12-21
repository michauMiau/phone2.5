package hrln.interactive.phone2.launcher

import android.graphics.Rect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import hrln.interactive.phone2.designsystem.Haptic
import hrln.interactive.phone2.designsystem.Phone2
import hrln.interactive.phone2.designsystem.rememberHaptics
import hrln.interactive.phone2.designsystem.Size
import hrln.interactive.phone2.designsystem.Spacing
import hrln.interactive.phone2.designsystem.components.Bubble
import hrln.interactive.phone2.designsystem.components.SphereFace
import hrln.interactive.phone2.designsystem.components.IconCircle
import hrln.interactive.phone2.designsystem.components.edgeBlur
import kotlin.math.floor
import kotlin.math.roundToInt

/** What the grid needs from the home screen for each bubble. */
class BubbleHost(
    val badge: (LaunchableApp) -> Int,
    val onOpen: (LaunchableApp, Rect?) -> Unit,
    /** Long-press: the app's system actions (App info, Notifications…) in the orbit. */
    val onLongPress: (LaunchableApp, Rect?) -> Unit,
    /** The app whose orbit is open: its bubble is drawn by the orbit, so the grid hides it. */
    val orbitKey: () -> String? = { null },
    /** A vertical page changed under the finger (the tutorial's swipe up). */
    val onVerticalPage: () -> Unit = {},
    /** Every bubble's scale: a pinch into the pool table shrinks them in place to ball size (pool.md). */
    val shrink: () -> Float = { 1f },
    /** How far a bubble at this home centre (root px) is pulled towards the pool rack. */
    val pull: (home: Offset) -> Offset = { Offset.Zero },
    /** The page dots' alpha: they fade as the table comes in. */
    val chrome: () -> Float = { 1f },
    /** The face each bubble draws for the chosen icon style (design/specs/icons.md). */
    val face: (LaunchableApp) -> SphereFace = { SphereFace.Icon(it.icon) },
    /** The disc behind each bubble's icon, or null when the style covers the sphere (icons.md › The circle). */
    val circle: (LaunchableApp) -> IconCircle? = { null },
    /** Each bubble slot reports where it is (null once it's gone), so the pool table can find what's on screen. */
    val onPlaced: (slot: Any, app: LaunchableApp, at: LayoutCoordinates?) -> Unit = { _, _, _ -> },
    /** The app a reorder drag picked up: its bubble rides the finger instead of its slot (home.md › drag to reorder). */
    val dragKey: () -> String? = { null },
    /** The finger's position (root px) during a reorder drag. */
    val dragFinger: () -> Offset = { Offset.Zero },
    /** The app a reorder drag is hovering as its drop target: its bubble swells to show the drop. */
    val dropKey: () -> String? = { null },
)

/**
 * The grid's page dots, reported by [HoneycombPager]: [count] vertical pages, [position] is the
 * pager's fractional page and [entrance] is the first arrival's fade for the dots (1 when there's
 * no arrival). Both are read while drawing.
 */
class GridDots(val count: Int = 0, val position: () -> Float = { 0f }, val entrance: () -> Float = { 1f })

/**
 * How many grid rows fit below [top] and above [bottom] in a window [width] × [height]: rows
 * alternate 3 and 2 bubbles, 100 apart, with a bubble plus its tag overhang to clear. The longer
 * edge is measured as the height — in landscape that's the portrait height — so a phone that
 * turns sideways keeps the same rows, and the same slots for every bubble, as it had upright.
 */
fun gridRows(top: Dp, bottom: Dp, width: Dp, height: Dp): Int {
    val tagOverhang = Spacing.s8
    val fit = (maxOf(height, width) - top - bottom - Size.bubble - tagOverhang) / Size.bubbleRowPitch
    return (floor(fit).toInt() + 1).coerceAtLeast(1)
}

/** Rows alternate 3 and 2 bubbles. */
private fun appsFor(rows: Int) = (0 until rows).sumOf { if (it % 2 == 0) 3 else 2 }

/**
 * Vertically paged honeycomb (home.md › Bubbles): 84 bubbles, rows of 3 (centre ± 114) and 2
 * (centre ± 57), 100 apart, starting [top] below the top of the page (which runs under the
 * category bar). As many rows as fit above
 * [bottom] make a page; pages snap on the firm spring and the dots on the right follow.
 */
@Composable
fun HoneycombPager(
    apps: List<LaunchableApp>,
    host: BubbleHost,
    top: Dp,
    bottom: Dp,
    header: Dp,
    modifier: Modifier = Modifier,
    /**
     * Reports the dots of the page showing, so Home can draw them outside the category pager and
     * they stay in place when its pages slide sideways. [GridDots.position] and [GridDots.entrance]
     * are read while drawing, so the dots stay live without recomposing.
     */
    onDots: (GridDots) -> Unit,
) {
    val arrival = LocalArrival.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        // The grid doesn't reflow when the phone turns: the rows come from the longer edge, so
        // every bubble keeps its slot whatever way it's held
        val rows = gridRows(top, bottom, maxWidth, maxHeight)
        val pages = remember(apps, rows) { apps.chunked(appsFor(rows)) }
        // Scrolling down past the last page loops to the first: a copy of page 0 follows the last
        // page, and landing on it jumps back to the real one, even with a single page. Up from the
        // first page is search.
        val loops = pages.isNotEmpty()
        val pager = rememberPagerState { if (loops) pages.size + 1 else pages.size }
        val motion = Phone2.motion
        // A tick per page; the jump from the copy back to the first page is silent
        val haptics = rememberHaptics()
        LaunchedEffect(pager, pages.size) {
            var last = pager.currentPage
            snapshotFlow { pager.currentPage }.collect { now ->
                if (now != last && !(loops && last == pages.size && now == 0)) {
                    haptics.perform(Haptic.Tick)
                    host.onVerticalPage()
                }
                last = now
            }
        }
        LaunchedEffect(pager, pages.size) {
            snapshotFlow { pager.settledPage }.collect { if (loops && it == pages.size) pager.scrollToPage(0) }
        }
        VerticalPager(
            state = pager,
            beyondViewportPageCount = 1,
            flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = motion.spring.firm.spec()),
            // Bubbles moving up past the first row soften into a blur under whatever is above
            // the grid (the category bar, Unread's summary, Listen's strip) instead of being cut off
            modifier = Modifier.fillMaxSize().edgeBlur(top - Spacing.s8),
            key = { it },
        ) { page ->
            // Only the first page drops in on the first arrival; the others are off screen
            val arriving = if (page == 0) arrival else null
            if (arriving != null) arriving.rows = rows
            Box(Modifier.fillMaxSize()) {
                var i = 0
                var row = 0
                val slice = pages.getOrElse(if (pages.isEmpty()) 0 else page % pages.size) { emptyList() }
                while (i < slice.size) {
                    val perRow = if (row % 2 == 0) 3 else 2
                    slice.subList(i, minOf(i + perRow, slice.size)).forEachIndexed { k, app ->
                        val dx = if (perRow == 3) Size.bubbleColumnPitch * (k - 1) else Size.bubbleColumnPitch * (k - 0.5f)
                        val drop = ArrivalTiming.drop(row, rows, k)
                        BubbleSlot(app, host, arriving, drop, Modifier.align(Alignment.TopCenter).offset(x = dx, y = top + Size.bubbleRowPitch * row))
                    }
                    i += perRow
                    row++
                }
            }
        }
        // The dots are drawn by Home outside the category pager, so they stay in place when its
        // pages slide sideways; report what they need as the page count changes
        LaunchedEffect(pager, pages.size, arrival) {
            snapshotFlow { pages.size }.collect { size ->
                onDots(
                    GridDots(
                        count = size,
                        position = { pager.currentPage + pager.currentPageOffsetFraction },
                        entrance = if (arrival == null) ({ 1f }) else ({ ((arrival.clock.value - ArrivalTiming.DOTS) / ArrivalTiming.FALL).coerceIn(0f, 1f) }),
                    ),
                )
            }
        }
    }
}

@Composable
private fun BubbleSlot(app: LaunchableApp, host: BubbleHost, arrival: Arrival?, drop: Float, modifier: Modifier) {
    val bounds = remember { Rect() }
    val slot = remember { Any() }
    // The bubble's home centre in root px, before the pool pinch moves it
    val home = remember { floatArrayOf(Float.NaN, Float.NaN) }
    DisposableEffect(slot, app) { onDispose { host.onPlaced(slot, app, null) } }
    val inOrbit = host.orbitKey() == app.key
    // A reorder drag picked this bubble up: it rides the finger, lifted above its neighbours
    val dragging = host.dragKey() == app.key
    val vita = Phone2.vita
    val density = LocalDensity.current
    val dropPx = with(density) { Size.arrivalDrop.toPx() }
    val fall = Phone2.motion.easing.emphasized
    // Badges and NEW tags pop on once the bubble has landed
    val landed by remember(arrival, drop) {
        derivedStateOf { arrival == null || arrival.clock.value >= drop + ArrivalTiming.FALL }
    }
    val shade = vita.ink
    Box(
        modifier
            .zIndex(if (dragging) 1f else 0f)
            // First arrival: a shadow grows in the slot as the bubble comes down, then fades
            .drawBehind {
                val ms = (arrival ?: return@drawBehind).clock.value - drop
                if (ms <= 0f) return@drawBehind
                val p = (ms / ArrivalTiming.FALL).coerceAtMost(1f)
                val fade = (1f - (ms - ArrivalTiming.FALL) / ArrivalTiming.FALL).coerceIn(0f, 1f)
                val ow = size.width * (0.4f + 0.45f * p)
                val oh = Spacing.s10.toPx()
                drawOval(shade, Offset((size.width - ow) / 2, size.height - oh * 0.6f), androidx.compose.ui.geometry.Size(ow, oh), alpha = 0.14f * p * fade)
            }
            .onGloballyPositioned {
                val c = it.localToRoot(Offset(it.size.width / 2f, it.size.height / 2f))
                home[0] = c.x; home[1] = c.y
                host.onPlaced(slot, app, it)
            }
            .graphicsLayer {
                alpha = if (inOrbit) 0f else 1f
                scaleX = host.shrink()
                scaleY = scaleX
                if (!home[0].isNaN()) {
                    val o = host.pull(Offset(home[0], home[1]))
                    translationX = o.x
                    translationY = o.y
                    // Reorder drag: the picked-up bubble rides the finger, lifted off the grid
                    if (dragging) {
                        val f = host.dragFinger()
                        translationX += f.x - home[0]
                        translationY += f.y - home[1]
                        scaleX *= DragLift
                        scaleY *= DragLift
                    }
                }
                // The drop target swells while the dragged bubble is over it
                if (host.dropKey() == app.key) {
                    scaleX *= DropSwell
                    scaleY *= DropSwell
                }
                val a = arrival ?: return@graphicsLayer
                val ms = a.clock.value - drop
                if (ms < 0f) { alpha = 0f; return@graphicsLayer }
                val p = (ms / ArrivalTiming.FALL).coerceAtMost(1f)
                translationY = -dropPx * (1f - fall.transform(p))
                alpha *= (p / 0.4f).coerceAtMost(1f)
                // Lands squashed and wobbles round on a bouncy settle
                val s = squash(ms - ArrivalTiming.FALL)
                scaleX = 1f + s
                scaleY = 1f - s
                transformOrigin = TransformOrigin(0.5f, 1f)
            },
    ) {
        Bubble(
            face = host.face(app),
            circle = host.circle(app),
            badge = if (landed) host.badge(app) else 0,
            isNew = app.isNew && landed,
            contentDescription = app.label,
            onLongClick = { host.onLongPress(app, Rect(bounds)) },
            onClick = { host.onOpen(app, Rect(bounds)) },
            modifier = Modifier.onGloballyPositioned {
                val r = it.boundsInRoot()
                bounds.set(r.left.roundToInt(), r.top.roundToInt(), r.right.roundToInt(), r.bottom.roundToInt())
            },
        )
    }
}

/** How much the picked-up bubble grows while it rides the finger (home.md › drag to reorder). */
private const val DragLift = 1.12f

/** How much the drop target swells while the dragged bubble is over it. */
private const val DropSwell = 1.1f
