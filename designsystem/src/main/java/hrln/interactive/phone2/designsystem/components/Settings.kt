package hrln.interactive.phone2.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import kotlin.math.abs
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import hrln.interactive.phone2.designsystem.Phone2
import hrln.interactive.phone2.designsystem.Size
import hrln.interactive.phone2.designsystem.Spacing
import kotlinx.coroutines.launch

/**
 * Segmented switch (Components › Segmented): a `vita/track` capsule with a glossy `vita/routeOn`
 * thumb that slides to the chosen option on the firm spring; labels change colour on
 * `motion/duration/short`. Tap an option, or drag the thumb across: it follows the finger and
 * picks the option under it. [item] draws each option in the colour it's given.
 */
@Composable
fun <T> Segmented(
    options: List<T>,
    selected: T,
    onChange: (T) -> Unit,
    modifier: Modifier = Modifier,
    item: @Composable RowScope.(option: T, color: Color) -> Unit,
) {
    val motion = Phone2.motion
    val bounds = remember { mutableStateMapOf<T, Pair<Float, Float>>() }
    val x = remember { Animatable(0f) }
    val w = remember { Animatable(0f) }
    val target = bounds[selected]
    // Dragging: the thumb follows the finger and picks whatever option it's over; letting go
    // settles it onto that option on the firm spring
    var dragging by remember { mutableStateOf(false) }
    val current by rememberUpdatedState(selected)
    val change by rememberUpdatedState(onChange)
    val scope = rememberCoroutineScope()
    LaunchedEffect(selected, target, dragging) {
        target ?: return@LaunchedEffect
        if (dragging) return@LaunchedEffect
        if (w.value == 0f) { x.snapTo(target.first); w.snapTo(target.second); return@LaunchedEffect }
        launch { x.animateTo(target.first, motion.spring.firm.spec()) }
        w.animateTo(target.second, motion.spring.firm.spec())
    }
    val thumb = vita.routeOn.brush
    val shadow = vita.shadow.badge
    Row(
        modifier
            .background(vita.track, CircleShape)
            .padding(Spacing.s2 + Size.rimThin)
            .drawBehind {
                if (w.value <= 0f) return@drawBehind
                val r = CornerRadius(size.height / 2)
                drawRoundRect(shadow.copy(alpha = shadow.alpha * 0.5f), Offset(x.value, Size.rimThin.toPx() * 2), androidx.compose.ui.geometry.Size(w.value, size.height), r)
                drawRoundRect(thumb, Offset(x.value, 0f), androidx.compose.ui.geometry.Size(w.value, size.height), r)
            }
            .pointerInput(options) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                ) { pointer, dx ->
                    if (bounds.isEmpty() || w.value <= 0f) return@detectHorizontalDragGestures
                    pointer.consume()
                    val lo = bounds.values.minOf { it.first }
                    val hi = bounds.values.maxOf { it.first + it.second }
                    val nx = (x.value + dx).coerceIn(lo, hi - w.value)
                    val centre = nx + w.value / 2
                    val over = options.minBy { o -> bounds[o]?.let { abs(it.first + it.second / 2 - centre) } ?: Float.MAX_VALUE }
                    scope.launch { x.snapTo(nx) }
                    if (over != current) {
                        bounds[over]?.let { b -> scope.launch { w.animateTo(b.second, motion.spring.firm.spec()) } }
                        change(over)
                    }
                }
            },
        horizontalArrangement = Arrangement.spacedBy(Spacing.s2),
    ) {
        options.forEach { o ->
            val text by animateColorAsState(if (o == selected) vita.rim else vita.mute, motion.tween(motion.duration.short), label = "segment text")
            Row(
                Modifier
                    .onPlaced { bounds[o] = it.positionInParent().x to it.size.width.toFloat() }
                    .clip(CircleShape)
                    .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onChange(o) }
                    .padding(horizontal = Spacing.s10, vertical = Spacing.s4 + Size.rimThin),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s4),
            ) { item(o, text) }
        }
    }
}

/** A [Segmented] of plain labels. */
@Composable
fun <T> Segmented(options: List<T>, selected: T, onChange: (T) -> Unit, label: (T) -> String, modifier: Modifier = Modifier) {
    val type = Phone2.type.vita
    Segmented(options, selected, onChange, modifier) { o, color ->
        BasicText(label(o), style = type.body.copy(color = color, fontWeight = type.label.fontWeight))
    }
}

/**
 * Toggle (Components › Toggle): a 44 × 26 capsule, `vita/track` off and the glossy `vita/routeOn`
 * on, with a white 20 knob that slides across on the bouncy spring.
 */
@Composable
fun Toggle(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val motion = Phone2.motion
    val on by animateFloatAsState(if (checked) 1f else 0f, motion.spring.bouncy.spec(), label = "toggle")
    val track = vita.track
    val fill = vita.routeOn.brush
    val inset = (Size.toggleHeight - Size.toggleKnob) / 2
    val travel = Size.toggleWidth - Size.toggleKnob - inset * 2
    Box(
        modifier
            .size(Size.toggleWidth, Size.toggleHeight)
            .clip(CircleShape)
            .drawBehind {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(track, cornerRadius = r)
                drawRoundRect(fill, cornerRadius = r, alpha = on.coerceIn(0f, 1f))
            }
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Switch) { onChange(!checked) },
    ) {
        Box(
            Modifier
                .offset { IntOffset((inset + travel * on).roundToPx(), inset.roundToPx()) }
                .size(Size.toggleKnob)
                .glass(CircleShape, vita.pillOn.brush, vita, dropY = Size.rimThin, dropBlur = Spacing.s4, drop = vita.shadow.bubble),
        )
    }
}

/** A settings page title (`type/title`), under the status bar. */
@Composable
fun SettingsTitle(text: String, modifier: Modifier = Modifier) {
    BasicText(text, style = Phone2.type.vita.title.copy(color = vita.ink), modifier = modifier.padding(horizontal = Spacing.s24))
}

/**
 * A settings group (Components › Settings group): a mono caption, then a `vita/glass` card
 * (radius 24) holding [content] rows with hairlines between them.
 */
@Composable
fun SettingsGroup(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = Spacing.s14)) {
        if (title != null) SectionCaption(title, Modifier.padding(start = Spacing.s12, top = Spacing.s14, bottom = Spacing.s6))
        Column(
            Modifier
                .fillMaxWidth()
                .glass(RoundedCornerShape(Size.settingsRadius), vita.glass.brush, vita, dropY = Spacing.s2 + Size.rimThin, dropBlur = Spacing.s10),
            content = content,
        )
    }
}

/**
 * A settings row: an optional [leading] sphere and the title, then a [trailing]
 * control. With [onClick] the whole row presses like a pill. [divider] draws the hairline above it.
 */
@Composable
fun SettingsRow(
    title: String?,
    modifier: Modifier = Modifier,
    divider: Boolean = false,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val type = Phone2.type.vita
    val motion = Phone2.motion
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) motion.pressedScale.pill else 1f, motion.spring.bouncy.spec(), label = "row press")
    val line = vita.ink.copy(alpha = 0.06f)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = Size.settingsRow)
            .drawBehind { if (divider) drawLine(line, Offset(Spacing.s12.toPx(), 0f), Offset(size.width - Spacing.s12.toPx(), 0f), Size.rimThin.toPx()) }
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (onClick != null) Modifier.clickable(interaction, null, onClick = onClick) else Modifier)
            .padding(horizontal = Spacing.s12, vertical = Spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s10),
    ) {
        leading?.invoke()
        // No title: [trailing] gets the width (a text field row)
        if (title != null) {
            BasicText(title, style = type.label.copy(color = vita.ink), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        trailing()
    }
}

/** A row's "value ›" trailing: a muted value and a chevron, for rows that open a page or the system. */
@Composable
fun RowScope.Disclosure(value: String? = null) {
    if (value != null) BasicText(value, style = Phone2.type.vita.body.copy(color = vita.mute), maxLines = 1)
    Glyph(Mdi.chevronRight, vita.mute, Size.icon + Spacing.s2)
}

/** A small glyph sphere on `vita/badge`, for the spaces and app rows in settings. */
@Composable
fun GlyphSphere(icon: androidx.compose.ui.graphics.vector.ImageVector, size: Dp = Size.sphereSmall, on: Boolean = true) {
    if (on) {
        Sphere(SphereFace.Glyph(icon, vita.badge.brush), size)
    } else {
        // Off: a flat `vita/track` disc with a muted glyph, so it reads as unchosen, not faded
        Box(
            Modifier.size(size).background(vita.track, CircleShape).border(Size.rimThin * 1.5f, vita.rim, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Glyph(icon, vita.mute, size / 2) }
    }
}

/** "‹ Back" for a settings sub-page, in `vita/accent`. */
@Composable
fun SettingsBack(onClick: () -> Unit, modifier: Modifier = Modifier, label: String = "Settings") {
    val type = Phone2.type.vita
    Row(
        modifier
            .padding(start = Spacing.s12)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(end = Spacing.s12, top = Spacing.s6, bottom = Spacing.s6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(Mdi.chevronLeft, vita.accent, Size.icon + Spacing.s6)
        BasicText(label, style = type.label.copy(color = vita.accent))
    }
}

/**
 * The five space picks on a Sort row: small circles with each space's glyph; the chosen one is on
 * `vita/routeOn`. Tapping the chosen one again clears it (All only).
 */
@Composable
fun <T> SpacePicks(options: List<T>, selected: T?, icon: (T) -> androidx.compose.ui.graphics.vector.ImageVector, onPick: (T?) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s4)) {
        options.forEach { o ->
            val on = o == selected
            Box(
                Modifier
                    .size(Size.sphereSmall - Spacing.s4)
                    .clip(CircleShape)
                    .background(if (on) vita.routeOn.brush else androidx.compose.ui.graphics.SolidColor(vita.track))
                    .clickable { onPick(if (on) null else o) },
                contentAlignment = Alignment.Center,
            ) { Glyph(icon(o), if (on) vita.rim else vita.mute, Size.iconSmall - Spacing.s2) }
        }
    }
}

/**
 * A settings text field: `type/label` text in a `vita/track` capsule, an accent cursor and a muted
 * [placeholder]. The keyboard's Done runs [onDone] and puts the keyboard away. [maxLength] caps
 * what can be typed.
 */
@Composable
fun SettingsTextField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    maxLength: Int = Int.MAX_VALUE,
    words: Boolean = true,
    imeAction: androidx.compose.ui.text.input.ImeAction = androidx.compose.ui.text.input.ImeAction.Done,
    onDone: () -> Unit = {},
) {
    val type = Phone2.type.vita
    val focus = LocalFocusManager.current
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = { onChange(it.take(maxLength)) },
        singleLine = true,
        textStyle = type.label.copy(color = vita.ink),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(vita.accent),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            capitalization = if (words) androidx.compose.ui.text.input.KeyboardCapitalization.Words else androidx.compose.ui.text.input.KeyboardCapitalization.None,
            imeAction = imeAction,
        ),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onAny = { onDone(); focus.clearFocus() }),
        modifier = modifier.then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
        decorationBox = { inner ->
            Box(
                Modifier.background(vita.track, CircleShape).padding(horizontal = Spacing.s12, vertical = Spacing.s8),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) BasicText(placeholder, style = type.label.copy(color = vita.mute), maxLines = 1)
                inner()
            }
        },
    )
}

/**
 * An icon choice: a [Size.sphere] glyph sphere, on `vita/badge` when [selected] and on `vita/track`
 * otherwise, with the focus ring's accent outline when chosen.
 */
@Composable
fun IconChoice(icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, onClick: () -> Unit) {
    val motion = Phone2.motion
    val ring by animateFloatAsState(if (selected) 1f else 0f, motion.spring.bouncy.spec(), label = "icon ring")
    val accent = vita.accent
    Box(
        Modifier
            .size(Size.sphere + Spacing.s8)
            .drawBehind { if (ring > 0f) drawCircle(accent, radius = size.minDimension / 2 - Size.rimThin.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(Spacing.s2.toPx()), alpha = ring) }
            .clip(CircleShape)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { GlyphSphere(icon, Size.sphere - Spacing.s4, on = selected) }
}

/**
 * A settings slider (Components › Settings): a `vita/track` capsule with a `vita/routeOn` fill up
 * to [value] and a white glass knob that follows it. Drag along the track, or tap to jump there;
 * [value] is 0…1.
 */
@Composable
fun SettingSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val knob = Size.toggleKnob
    var trackWidth by remember { mutableFloatStateOf(0f) }
    Box(
        modifier
            .fillMaxWidth()
            .height(knob)
            .onGloballyPositioned { trackWidth = it.size.width.toFloat() }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var done = false
                    while (!done) {
                        val e = awaitPointerEvent()
                        val c = e.changes.first()
                        val w = trackWidth - knob.toPx()
                        if (w > 0f) onChange(((c.position.x - knob.toPx() / 2) / w).coerceIn(0f, 1f))
                        done = e.changes.none { it.pressed }
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(Spacing.s8).background(vita.track, CircleShape))
        Box(Modifier.fillMaxWidth(value).height(Spacing.s8).background(vita.routeOn.brush, CircleShape))
        Box(
            Modifier
                .size(knob)
                .glass(CircleShape, vita.pillOn.brush, vita, dropY = Size.rimThin, dropBlur = Spacing.s4, drop = vita.shadow.bubble)
                .offset { IntOffset((value * (trackWidth - knob.toPx())).toInt(), 0) },
        )
    }
}
