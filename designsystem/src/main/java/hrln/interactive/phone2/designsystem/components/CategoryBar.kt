package hrln.interactive.phone2.designsystem.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.math.roundToInt
import hrln.interactive.phone2.designsystem.Phone2
import hrln.interactive.phone2.designsystem.Size
import hrln.interactive.phone2.designsystem.Spacing

/** One category in the bar. [count] shows on Unread (hidden at 0). */
data class CategoryItem(val label: String, val icon: ImageVector, val count: Int? = null, val visible: Boolean = true)

/** How selected category [i] is (1 at the page, 0 a page or more away), on a loop of [n]. */
fun loopNearness(position: Float, i: Int, n: Int): Float {
    val d = kotlin.math.abs(position - i).let { if (n > 0) minOf(it, n - it) else it }
    return (1f - d).coerceIn(0f, 1f)
}

/**
 * Category bar (Components › Category bar): the current category is a white glossy pill (40) with
 * its icon, label and count; the others are glass circles (36), and Unread is a small pill that
 * always shows its count. Each chip opens and closes continuously with [position] (the pager's
 * fractional page, looping over the items), so the pill follows the finger and settles with the
 * pager's spring instead of animating on its own.
 * [entrance] scales each shown chip (by index) while it pops in, read while drawing: the first
 * arrival after onboarding (onboarding.md › First arrival). Null: no entrance.
 */
@Composable
fun CategoryBar(
    items: List<CategoryItem>,
    position: () -> Float,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    entrance: ((Int) -> Float)? = null,
) {
    val motion = Phone2.motion
    val shown = items.filter { it.visible }
    // With collections the chips can outgrow the screen: the bar then scrolls, and follows the
    // open category so its pill stays in view. When they fit, they sit centred as before.
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth().height(Size.categoryBar)) {
    val scroll = androidx.compose.foundation.rememberScrollState()
    val centers = remember { androidx.compose.runtime.mutableStateMapOf<Int, Float>() }
    val viewport = constraints.maxWidth
    LaunchedEffect(shown.size) {
        androidx.compose.runtime.snapshotFlow { kotlin.math.round(position()).toInt().mod(shown.size.coerceAtLeast(1)) }.collect { i ->
            val c = centers[i] ?: return@collect
            scroll.animateScrollTo((c - viewport / 2f).toInt().coerceIn(0, scroll.maxValue), motion.spring.firm.spec())
        }
    }
    Row(
        Modifier.horizontalScroll(scroll).widthIn(min = maxWidth).height(Size.categoryBar).padding(horizontal = Spacing.s6),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // [position] and [onSelect] count only visible items; hidden ones fold away on the gentle spring
        items.forEach { item ->
            val i = shown.indexOf(item)
            AnimatedVisibility(
                modifier = Modifier.onPlaced { if (i >= 0) centers[i] = it.positionInParent().x + it.size.width / 2f },
                visible = item.visible,
                enter = expandHorizontally(motion.spring.gentle.spec()) + fadeIn(motion.tween(motion.duration.medium)),
                exit = shrinkHorizontally(motion.spring.gentle.spec()) + fadeOut(motion.tween(motion.duration.short)),
            ) {
                Box(
                    Modifier
                        .padding(horizontal = Spacing.s6 / 2)
                        .then(
                            if (entrance == null) Modifier
                            else Modifier.graphicsLayer {
                                val k = entrance(i).coerceAtLeast(0f)
                                scaleX = k; scaleY = k; alpha = k.coerceAtMost(1f)
                            },
                        ),
                ) {
                    CategoryChip(item, on = { if (i < 0) 0f else loopNearness(position(), i, shown.size) }) { if (i >= 0) onSelect(i) }
                }
            }
        }
    }
    }
}

@Composable
private fun CategoryChip(item: CategoryItem, on: () -> Float, onClick: () -> Unit) {
    val motion = Phone2.motion
    val type = Phone2.type.vita
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) motion.pressedScale.pill else 1f, motion.spring.bouncy.spec(), label = "chip press")
    val count = item.count ?: 0
    val labelStyle = type.label.copy(color = vita.accent)
    val measurer = rememberTextMeasurer()
    val labelSize = remember(item.label, labelStyle) { measurer.measure(item.label, labelStyle, softWrap = false).size }
    val offRim = vita.rim.copy(alpha = 0.8f)
    val small = Size.iconSmall / Size.icon

    Layout(
        content = {
            Box(Modifier.glass(CircleShape, vita.pillOff.brush, vita, dropY = Dp.Hairline, dropBlur = Dp.Hairline, rim = offRim))
            // ModulateAlpha fades each draw call; the default offscreen layer would clip the shadow to a square
            Box(Modifier.graphicsLayer { alpha = on(); compositingStrategy = CompositingStrategy.ModulateAlpha }.glass(CircleShape, vita.pillOn.brush, vita, dropY = Spacing.s4, dropBlur = Spacing.s12))
            Glyph(item.icon, vita.ink, Size.icon, Modifier.graphicsLayer { val o = on(); alpha = 1f - o; val k = lerp(small, 1f, o); scaleX = k; scaleY = k })
            Glyph(item.icon, vita.accent, Size.icon, Modifier.graphicsLayer { val o = on(); alpha = o; val k = lerp(small, 1f, o); scaleX = k; scaleY = k })
            Box(Modifier.clipToBounds().graphicsLayer { alpha = on() * on() }) {
                BasicText(item.label, style = labelStyle, softWrap = false, maxLines = 1, modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true))
            }
            if (count > 0) {
                Box(Modifier.graphicsLayer { alpha = (1f - on() * 3f).coerceIn(0f, 1f) }) { RollingCount(count, type.badge.copy(color = vita.accent)) }
                CountPill(count, Modifier.graphicsLayer { alpha = ((on() - 0.3f) / 0.7f).coerceIn(0f, 1f) })
            }
        },
        modifier = Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interaction, indication = null, role = Role.Tab, onClickLabel = item.label, onClick = onClick),
    ) { ms, _ ->
        val o = on()
        val loose = Constraints()
        val h = lerp(Size.pillSmall, Size.pill, o).roundToPx()
        val icon = ms[2].measure(loose)
        val iconOn = ms[3].measure(loose)
        val gapOn = Spacing.s6.roundToPx()
        val gapOff = Spacing.s4.roundToPx()
        val gap = lerp(gapOff.toFloat(), gapOn.toFloat(), o).roundToInt()
        val labelW = (labelSize.width * o).roundToInt()
        val label = ms[4].measure(Constraints.fixed(labelW, labelSize.height))
        val countOff = if (count > 0) ms[5].measure(loose) else null
        val countOn = if (count > 0) ms[6].measure(loose) else null
        val countW = if (countOff != null && countOn != null) lerp(countOff.width.toFloat(), countOn.width.toFloat(), o).roundToInt() else 0
        // The glyph draws at 18 but reads as 16 when off, so the off padding centres the smaller glyph
        val iconW = lerp(Size.iconSmall.toPx(), icon.width.toFloat(), o).roundToInt()
        val labelPart = (gapOn * o).roundToInt() + labelW
        val countPart = if (countW > 0) gap + countW else 0
        val content = iconW + labelPart + countPart
        // Width moves in a straight line between closed and open, so the bar (centred) doesn't wobble
        val countOnW = countOn?.width ?: 0
        val countOffW = countOff?.width ?: 0
        val wOn = icon.width + gapOn + labelSize.width + (if (count > 0) gapOn + countOnW else 0) + Spacing.s14.roundToPx() * 2
        val wOff = if (count > 0) Size.iconSmall.roundToPx() + gapOff + countOffW + Spacing.s10.roundToPx() * 2 else Size.pillSmall.roundToPx()
        val w = maxOf(h, lerp(wOff.toFloat(), wOn.toFloat(), o).roundToInt())
        val bgOff = ms[0].measure(Constraints.fixed(w, h))
        val bgOn = ms[1].measure(Constraints.fixed(w, h))
        layout(w, h) {
            bgOff.place(0, 0)
            bgOn.place(0, 0)
            val x0 = (w - content) / 2
            val ix = x0 + (iconW - icon.width) / 2
            icon.place(ix, (h - icon.height) / 2)
            iconOn.place(ix, (h - iconOn.height) / 2)
            val lx = x0 + iconW + (gapOn * o).roundToInt()
            label.place(lx, (h - label.height) / 2)
            val cx = x0 + iconW + labelPart + gap
            countOff?.place(cx, (h - countOff.height) / 2)
            countOn?.place(cx, (h - countOn.height) / 2)
        }
    }
}

/** The count inside the selected Unread pill (18 tall, `vita/badge`). */
@Composable
fun CountPill(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(Size.countHeight)
            .widthIn(min = Size.countHeight)
            .background(vita.badge.brush, CircleShape)
            .padding(horizontal = Spacing.s6),
        contentAlignment = Alignment.Center,
    ) { RollingCount(count, Phone2.type.vita.count.copy(color = vita.rim)) }
}

/**
 * Page dots (Components › Page dots): a column on the right edge; the current page is a 22-tall
 * accent pill, shown even when there is only one page. [position] is fractional (page + offset) so the pill stretches between dots as you
 * drag, then settles with the page's firm spring; past the last page it wraps to the first.
 * [searchHint] puts a small search glyph on top: pulling down from the first page opens search, so
 * it turns accent while you're on that page.
 */
@Composable
fun PageDots(count: Int, position: Float, modifier: Modifier = Modifier, searchHint: Boolean = false) {
    if (count < 1 && !searchHint) return
    Column(modifier.width(Size.iconSmall), verticalArrangement = Arrangement.spacedBy(Spacing.s8), horizontalAlignment = Alignment.CenterHorizontally) {
        if (searchHint) {
            val first = loopNearness(position, 0, count.coerceAtLeast(1))
            Glyph(Mdi.magnify, androidx.compose.ui.graphics.lerp(vita.ink.copy(alpha = 0.35f), vita.accent, first), Size.iconSmall - Spacing.s2)
        }
        if (count < 1) return@Column
        repeat(count) { i ->
            val near = loopNearness(position, i, count)
            Box(
                Modifier
                    .width(Size.pageDot)
                    .height(Size.pageDot + (Size.pageDotOn - Size.pageDot) * near)
                    .graphicsLayer { val s = 1f + 0.25f * near; scaleX = s; scaleY = s }
                    .background(
                        androidx.compose.ui.graphics.lerp(vita.ink.copy(alpha = 0.22f), vita.accent, near),
                        CircleShape,
                    ),
            )
        }
    }
}

/**
 * Glass pill (Components › Glass pill): `vita/glass`, white rim and shine. Holds a sphere and a
 * label in search, or an icon and label for "Mark all read".
 */
@Composable
fun GlassPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val motion = Phone2.motion
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) motion.pressedScale.pill else 1f, motion.spring.bouncy.spec(), label = "pill press")
    val shape = CircleShape
    Row(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .glass(shape, vita.glass.brush, vita, dropY = Spacing.s2 + Size.rimThin, dropBlur = Spacing.s10)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(start = Spacing.s4, end = Spacing.s12, top = Spacing.s4, bottom = Spacing.s4),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s6 + Size.rimThin),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** A round glass icon chip (the web rows' "G", 32). */
@Composable
fun GlassIcon(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = Size.pillSmall - Spacing.s4) {
    Box(
        modifier.size(size).glass(CircleShape, vita.pillOn.brush, vita, dropY = Spacing.s2, dropBlur = Spacing.s6),
        contentAlignment = Alignment.Center,
    ) { Glyph(icon, vita.accent, Size.iconSmall) }
}
