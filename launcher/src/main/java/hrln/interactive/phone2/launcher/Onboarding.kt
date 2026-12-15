package hrln.interactive.phone2.launcher

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import hrln.interactive.phone2.designsystem.GradientPair
import hrln.interactive.phone2.designsystem.Haptic
import hrln.interactive.phone2.designsystem.HapticLevel
import hrln.interactive.phone2.designsystem.Phone2
import hrln.interactive.phone2.designsystem.hasTiltSensor
import hrln.interactive.phone2.designsystem.Size
import hrln.interactive.phone2.designsystem.Spacing
import hrln.interactive.phone2.designsystem.components.Badge
import hrln.interactive.phone2.designsystem.components.CategoryBar
import hrln.interactive.phone2.designsystem.components.CategoryItem
import hrln.interactive.phone2.designsystem.components.Glyph
import hrln.interactive.phone2.designsystem.components.GlyphSphere
import hrln.interactive.phone2.designsystem.components.Mdi
import hrln.interactive.phone2.designsystem.components.Segmented
import hrln.interactive.phone2.designsystem.components.SettingsGroup
import hrln.interactive.phone2.designsystem.components.SettingsRow
import hrln.interactive.phone2.designsystem.components.Sphere
import hrln.interactive.phone2.designsystem.components.SphereFace
import hrln.interactive.phone2.designsystem.components.Toggle
import hrln.interactive.phone2.designsystem.components.VitaWallpaper
import hrln.interactive.phone2.designsystem.components.glass
import hrln.interactive.phone2.designsystem.rememberHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// Onboarding (design/specs/onboarding.md): the welcome, four setup pages, permissions. Every
// choice is a LauncherSettings value with Settings' defaults, so skipping through changes nothing.

private enum class Step { Welcome, Spaces, Tap, Feel, Wallpaper, Permissions }

/** The setup steps the progress dots count (everything after the welcome). */
private val SETUP = Step.entries.drop(1)

@Composable
fun OnboardingScreen(settings: LauncherSettings, onLastStep: (Boolean) -> Unit = {}, onDone: () -> Unit) {
    val vita = Phone2.vita
    val motion = Phone2.motion
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Saveable: setting the wallpaper can recreate the activity (the system's colours change)
    var step by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Step.Welcome) }
    BackHandler(enabled = step != Step.Welcome) { step = Step.entries[step.ordinal - 1] }
    val wallpaper = rememberWallpaperMatch(settings)
    LaunchedEffect(step) { onLastStep(step == Step.Permissions) }

    // The wallpaper moves forward with you: each step blends round the categories' colours and
    // slides the waves on. On the welcome they sweep in fast and slow to the ambient drift.
    val hue = when (step) {
        Step.Welcome -> vita.wallpaper
        Step.Spaces -> vita.wallpaperTalk
        Step.Tap -> vita.wallpaperGo
        Step.Feel -> vita.wallpaperPlay
        // Home's own colours: what the wallpaper step offers
        Step.Wallpaper -> vita.wallpaper
        Step.Permissions -> vita.wallpaperUnread
    }
    val start by animateColorAsState(hue.start, motion.tween(motion.duration.long), label = "wall start")
    val end by animateColorAsState(hue.end, motion.tween(motion.duration.long), label = "wall end")
    val scroll = remember { Animatable(-INTRO_SWEEP) }
    LaunchedEffect(step) {
        if (step == Step.Welcome && scroll.value < 0f) scroll.animateTo(0f, tween(INTRO_MS, easing = motion.easing.decelerate))
        else scroll.animateTo(step.ordinal * STEP_SWEEP, motion.spring.gentle.spec())
    }

    Box(
        Modifier
            .fillMaxSize()
            // Home is underneath: as the topmost thing hit, this keeps touches off it. It mustn't
            // consume them: a consumed move cancels the taps on the buttons and chips above it
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
    ) {
        VitaWallpaper(colors = { GradientPair(start, end) }, scroll = { scroll.value }, moving = settings.wallpaperMotion == WallpaperMotion.Drift, modifier = Modifier.fillMaxSize())

        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val forward = targetState > initialState
                if (initialState == Step.Welcome) {
                    // The wordmark lifts away, the first card rises in
                    (slideInVertically(motion.spring.firm.spec()) { it / 3 } + fadeIn(motion.tween(motion.duration.medium)))
                        .togetherWith(slideOutVertically(motion.spring.firm.spec()) { -it / 4 } + fadeOut(motion.tween(motion.duration.short)))
                } else {
                    (slideInHorizontally(motion.spring.firm.spec()) { if (forward) it / 2 else -it / 2 } + fadeIn(motion.tween(motion.duration.medium)))
                        .togetherWith(slideOutHorizontally(motion.spring.firm.spec()) { if (forward) -it / 3 else it / 3 } + fadeOut(motion.tween(motion.duration.short)))
                }
            },
            label = "onboarding step",
            modifier = Modifier.fillMaxSize(),
        ) { s ->
            when (s) {
                Step.Welcome -> Welcome(statusTop)
                else -> Column(
                    Modifier.fillMaxSize().padding(top = statusTop + Size.categoryBar + Spacing.s32),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when (s) {
                        Step.Spaces -> { Head(Mdi.shape, vita.badge.brush, "Pick your spaces"); SpacesStep(settings) }
                        Step.Tap -> { Head(Mdi.gestureTap, vita.success.brush, "How do you want apps to open?", "You can change it later in Settings."); TapStep(settings) }
                        Step.Feel -> { Head(Mdi.tuneVariant, vita.orb.brush, "Make it feel right", "Try them, and tilt your phone."); FeelStep(settings) }
                        Step.Wallpaper -> { Head(Mdi.imageFilterHdr, vita.routeOn.brush, "Match your wallpaper"); WallpaperStep(wallpaper) }
                        Step.Permissions -> { Head(Mdi.shieldCheck, vita.play.brush, "A couple of permissions"); PermissionsStep() }
                        Step.Welcome -> {}
                    }
                }
            }
        }

        // Back and the progress dots, over the setup steps
        AnimatedVisibility(
            step != Step.Welcome,
            enter = fadeIn(motion.tween(motion.duration.medium)),
            exit = fadeOut(motion.tween(motion.duration.short)),
            modifier = Modifier.padding(top = statusTop + Spacing.s6).fillMaxWidth().height(Size.categoryBar),
        ) {
            Box(Modifier.fillMaxWidth().padding(horizontal = Spacing.s14)) {
                AnimatedVisibility(step > Step.Spaces, modifier = Modifier.align(Alignment.CenterStart), enter = fadeIn(), exit = fadeOut()) {
                    Row(
                        Modifier.clip(CircleShape).clickable { step = Step.entries[step.ordinal - 1] }.padding(end = Spacing.s12, top = Spacing.s6, bottom = Spacing.s6),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Glyph(Mdi.chevronLeft, vita.accent, Size.icon + Spacing.s6)
                        BasicText("Back", style = Phone2.type.vita.label.copy(color = vita.accent))
                    }
                }
                Progress(SETUP.indexOf(step).coerceAtLeast(0), SETUP.size, Modifier.align(Alignment.Center))
            }
        }

        // The one button: Get started, then Continue, then Jump in on the last page
        val label = when {
            step == Step.Welcome -> "Get started"
            step == Step.Permissions -> "Jump in"
            step == Step.Wallpaper && !wallpaper.matched -> "Not now"
            else -> "Continue"
        }
        val buttonIn = remember { Animatable(0f) }
        LaunchedEffect(Unit) { delay(BUTTON_DELAY_MS); buttonIn.animateTo(1f, motion.spring.firm.spec()) }
        val density = LocalDensity.current
        BigButton(
            label = label,
            onClick = { if (step == Step.Permissions) onDone() else step = Step.entries[step.ordinal + 1] },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = Spacing.s14, end = Spacing.s14, bottom = navBottom + Spacing.s24)
                .graphicsLayer {
                    alpha = buttonIn.value.coerceIn(0f, 1f)
                    translationY = (1f - buttonIn.value) * with(density) { Spacing.s24.toPx() }
                },
        )
    }
}

// ── Welcome ─────────────────────────────────────────────────────────────────────────────────────

@Composable
private fun Welcome(statusTop: Dp) {
    val vita = Phone2.vita
    val type = Phone2.type.vita
    val motion = Phone2.motion
    val density = LocalDensity.current
    val rise = with(density) { Spacing.s24.toPx() }
    val greeting = remember { Animatable(0f) }
    val letters = remember { WORDMARK.map { Animatable(0f) } }
    val glow = remember { Animatable(0f) }
    val orb = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { delay(GREETING_MS); greeting.animateTo(1f, motion.spring.firm.spec()) }
        letters.forEachIndexed { i, a -> launch { delay(LETTERS_MS + i * LETTER_STAGGER_MS); a.animateTo(1f, motion.spring.bouncy.spec()) } }
        launch { delay(GLOW_MS); glow.animateTo(1f, tween(GLOW_SWEEP_MS, easing = motion.easing.standard)) }
        launch { delay(BUTTON_DELAY_MS); orb.animateTo(1f, motion.spring.firm.spec()) }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val h = maxHeight
        // A glow band sweeps across the waves as the last letter lands
        val rim = vita.rim
        Canvas(Modifier.fillMaxSize()) {
            val g = glow.value
            if (g <= 0f || g >= 1f) return@Canvas
            val cx = -size.width * 0.3f + size.width * 1.6f * g
            val band = size.width * 0.35f
            drawRect(
                Brush.horizontalGradient(listOf(rim.copy(alpha = 0f), rim.copy(alpha = 0.55f), rim.copy(alpha = 0f)), cx - band, cx + band),
                topLeft = Offset(0f, size.height * 0.52f), size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.16f),
                alpha = sin(g * Math.PI.toFloat()),
            )
        }
        GhostBubbles(appear = { orb.value })

        Column(
            Modifier.fillMaxWidth().padding(top = h * 0.25f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Sphere(
                SphereFace.Glyph(Mdi.circleMultipleOutline, vita.orb.brush), Size.sphereHero,
                drop = vita.shadow.badge,
                modifier = Modifier.graphicsLayer {
                    val o = orb.value
                    alpha = o.coerceIn(0f, 1f); scaleX = 0.6f + 0.4f * o; scaleY = scaleX
                },
            )
            Spacer(Modifier.height(Spacing.s32))
            BasicText(
                "Welcome to",
                style = type.heading.copy(color = vita.mute),
                modifier = Modifier.graphicsLayer { alpha = greeting.value.coerceIn(0f, 1f); translationY = (1f - greeting.value) * rise / 2 },
            )
            Row {
                WORDMARK.forEachIndexed { i, ch ->
                    BasicText(
                        ch.toString(),
                        style = type.wordmark.copy(color = vita.ink),
                        modifier = Modifier.graphicsLayer {
                            val v = letters[i].value
                            alpha = v.coerceIn(0f, 1f)
                            translationY = (1f - v) * rise
                        },
                    )
                }
            }
            BasicText(
                "A home screen that moves with you.",
                style = type.item.copy(color = vita.mute),
                modifier = Modifier.graphicsLayer { alpha = orb.value.coerceIn(0f, 1f) },
            )
        }
    }
}

/** Faint bubbles drifting up through the waves: a hint of what's coming. */
@Composable
private fun GhostBubbles(appear: () -> Float) {
    val vita = Phone2.vita
    val loop = rememberInfiniteTransition(label = "ghosts")
    val t by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(GHOST_LOOP_MS, easing = LinearEasing), RepeatMode.Restart), label = "ghost t")
    val brushes = listOf(vita.success, vita.play, vita.badge, vita.orb, vita.routeOn)
    val rim = vita.rim
    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = appear().coerceIn(0f, 1f) * GHOST_ALPHA; compositingStrategy = CompositingStrategy.ModulateAlpha }) {
        GHOSTS.forEachIndexed { i, g ->
            val p = (t + g.phase) % 1f
            val r = g.r * size.width
            val x = g.x * size.width + sin((p + g.phase) * 6.283f) * size.width * 0.04f
            val y = size.height * (1.05f - 0.5f * p)
            val pair = brushes[i % brushes.size]
            drawCircle(Brush.verticalGradient(listOf(pair.start, pair.end), y - r, y + r), r, Offset(x, y))
            drawCircle(rim, r, Offset(x, y), style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.08f))
        }
    }
}

private class Ghost(val x: Float, val r: Float, val phase: Float)
private val GHOSTS = listOf(Ghost(0.15f, 0.07f, 0f), Ghost(0.8f, 0.055f, 0.3f), Ghost(0.6f, 0.08f, 0.55f), Ghost(0.3f, 0.045f, 0.75f), Ghost(0.88f, 0.04f, 0.9f))

// ── Shared parts ────────────────────────────────────────────────────────────────────────────────

/** The step's glyph sphere, title and, on some steps, one line under it. */
@Composable
private fun Head(icon: ImageVector, brush: Brush, title: String, line: String? = null) {
    val vita = Phone2.vita
    val type = Phone2.type.vita
    Sphere(SphereFace.Glyph(icon, brush), Size.sphereLarge)
    Spacer(Modifier.height(Spacing.s14))
    BasicText(title, style = type.title.copy(color = vita.ink, textAlign = TextAlign.Center), modifier = Modifier.padding(horizontal = Spacing.s24))
    if (line != null) {
        Spacer(Modifier.height(Spacing.s6))
        BasicText(line, style = type.item.copy(color = vita.mute))
    }
    Spacer(Modifier.height(Spacing.s32))
}

/** The page dots turned sideways: the current one is an accent pill that stretches to the next. */
@Composable
private fun Progress(current: Int, count: Int, modifier: Modifier = Modifier) {
    val vita = Phone2.vita
    val at by animateFloatAsState(current.toFloat(), Phone2.motion.spring.firm.spec(), label = "progress")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.s8), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val near = (1f - abs(at - i)).coerceIn(0f, 1f)
            Box(
                Modifier
                    .width(Size.pageDot + (Size.pageDotOn - Size.pageDot) * near)
                    .height(Size.pageDot)
                    .background(lerp(vita.ink.copy(alpha = if (i < at) 0.45f else 0.22f), vita.accent, near), CircleShape),
            )
        }
    }
}

/** The full-width glossy `vita/routeOn` pill (52), white label; presses like a pill. */
@Composable
private fun BigButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val vita = Phone2.vita
    val motion = Phone2.motion
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) motion.pressedScale.pill else 1f, motion.spring.bouncy.spec(), label = "button press")
    val shape = CircleShape
    Box(
        modifier
            .fillMaxWidth()
            .height(Size.button)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .dropShadow(shape, Shadow(radius = Spacing.s16, color = vita.shadow.badge, offset = DpOffset(Dp.Hairline, Spacing.s6)))
            .glass(shape, vita.routeOn.brush, vita, dropY = Dp.Hairline, dropBlur = Dp.Hairline, rim = vita.rim.copy(alpha = 0.5f))
            .clickable(interaction, null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(label, transitionSpec = { fadeIn(motion.tween(motion.duration.short)) togetherWith fadeOut(motion.tween(motion.duration.short)) }, label = "button label") {
            BasicText(it, style = Phone2.type.vita.hit.copy(color = vita.rim))
        }
    }
}

// ── 2 · Spaces ──────────────────────────────────────────────────────────────────────────────────

@Composable
private fun SpacesStep(settings: LauncherSettings) {
    // The real category bar, live: a space turned off folds out of it
    CategoryBar(
        items = Category.pages.map { CategoryItem(it.label, it.icon, visible = !(it is Category.OfSpace && it.space in settings.hiddenSpaces)) },
        position = { 0f },
        onSelect = {},
    )
    Spacer(Modifier.height(Spacing.s24))
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.s10)) {
        listOf(Space.entries.take(3), Space.entries.drop(3)).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s10)) {
                row.forEach { s ->
                    val on = s !in settings.hiddenSpaces
                    SpaceChip(s, on) { settings.setSpaceShown(s, !on) }
                }
            }
        }
    }
}

@Composable
private fun SpaceChip(space: Space, on: Boolean, onClick: () -> Unit) {
    val vita = Phone2.vita
    val type = Phone2.type.vita
    val motion = Phone2.motion
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) motion.pressedScale.pill else 1f, motion.spring.bouncy.spec(), label = "chip press")
    val onness by animateFloatAsState(if (on) 1f else 0f, motion.tween(motion.duration.short), label = "chip on")
    val ink = lerp(vita.mute, vita.rim, onness)
    Row(
        Modifier
            .height(Size.pill + Spacing.s4)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .glass(CircleShape, vita.pillOff.brush, vita, dropY = Dp.Hairline, dropBlur = Dp.Hairline, rim = vita.rim.copy(alpha = 0.8f))
            // On: the glossy route fill fades over the glass
            .then(Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha })
            .background(Brush.verticalGradient(listOf(vita.routeOn.start.copy(alpha = onness), vita.routeOn.end.copy(alpha = onness))), CircleShape)
            .clickable(interaction, null, role = Role.Switch, onClick = onClick)
            .padding(start = Spacing.s12, end = Spacing.s16),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        Glyph(space.icon, ink, Size.icon)
        BasicText(space.label, style = type.item.copy(color = ink, fontWeight = type.label.fontWeight))
    }
}

// ── 3 · Tap ─────────────────────────────────────────────────────────────────────────────────────

@Composable
private fun TapStep(settings: LauncherSettings) {
    val vita = Phone2.vita
    val type = Phone2.type.vita
    // Both cards take the taller one's height
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = Spacing.s14), horizontalArrangement = Arrangement.spacedBy(Spacing.s20)) {
        TapCard("Shortcuts", "See quick actions", settings.tapOpens == TapOpens.Shortcuts, Modifier.weight(1f).fillMaxHeight(), { settings.tapOpens = TapOpens.Shortcuts }) { OrbitIllustration(it) }
        TapCard("App", "Open it right away", settings.tapOpens == TapOpens.App, Modifier.weight(1f).fillMaxHeight(), { settings.tapOpens = TapOpens.App }) { LaunchIllustration(it) }
    }
    Spacer(Modifier.height(Spacing.s24))
    BasicText("Long-press always shows App actions.", style = type.body.copy(color = vita.mute))
}

@Composable
private fun TapCard(title: String, line: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit, illustration: @Composable BoxScope.(Boolean) -> Unit) {
    val vita = Phone2.vita
    val type = Phone2.type.vita
    val motion = Phone2.motion
    val ring by animateFloatAsState(if (selected) 1f else 0f, motion.spring.bouncy.spec(), label = "card ring")
    // Chosen, the glossy route fill fades over the glass and the words turn white on it
    val fill by animateFloatAsState(if (selected) 1f else 0f, motion.tween(motion.duration.short), label = "card fill")
    val shape = RoundedCornerShape(Size.cardRadius)
    Box(modifier) {
        Column(
            Modifier
                .fillMaxSize()
                .glass(shape, vita.glass.brush, vita, dropY = Spacing.s2 + Size.rimThin, dropBlur = Spacing.s10)
                .graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha }
                .dropShadow(shape, Shadow(radius = Spacing.s16, color = vita.shadow.focus.copy(alpha = vita.shadow.focus.alpha * ring)))
                .background(Brush.verticalGradient(listOf(vita.routeOn.start.copy(alpha = fill), vita.routeOn.end.copy(alpha = fill))), shape)
                .border(Size.focusRing, vita.accent.copy(alpha = ring), shape)
                .clip(shape)
                .clickable(remember { MutableInteractionSource() }, null, role = Role.RadioButton, onClick = onClick)
                .padding(vertical = Spacing.s20, horizontal = Spacing.s12),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(Size.sphereHero + Spacing.s32), contentAlignment = Alignment.Center) { illustration(selected) }
            Spacer(Modifier.height(Spacing.s12))
            BasicText(title, style = type.hit.copy(color = lerp(vita.ink, vita.rim, fill)))
            Spacer(Modifier.height(Spacing.s4))
            BasicText(line, style = type.body.copy(color = lerp(vita.mute, vita.rim.copy(alpha = 0.85f), fill), textAlign = TextAlign.Center))
        }
        AnimatedVisibility(
            selected,
            modifier = Modifier.align(Alignment.TopEnd).padding(Spacing.s10),
            enter = scaleIn(motion.spring.bouncy.spec()) + fadeIn(motion.tween(motion.duration.short)),
            exit = scaleOut(motion.tween(motion.duration.short)) + fadeOut(motion.tween(motion.duration.short)),
        ) { Sphere(SphereFace.Glyph(Mdi.checkBold, vita.success.brush), Size.icon + Spacing.s6) }
    }
}

/** A bubble with four shortcut spheres that fly out and fold back while it's chosen. */
@Composable
private fun BoxScope.OrbitIllustration(active: Boolean) {
    val vita = Phone2.vita
    val loop = rememberInfiniteTransition(label = "orbit")
    val t by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(ORBIT_LOOP_MS, easing = LinearEasing), RepeatMode.Restart), label = "orbit t")
    val density = LocalDensity.current
    val reach = with(density) { (Size.sphereHero / 2).toPx() }
    val shortcuts = listOf(Mdi.send, Mdi.camera, Mdi.plusBox, Mdi.magnify)
    shortcuts.forEachIndexed { i, icon ->
        // Out on a bouncy-ish curve, 40 ms apart, hold, then back in
        val local = ((t * ORBIT_LOOP_MS - i * ORBIT_STAGGER_MS) / ORBIT_LOOP_MS).coerceIn(0f, 1f)
        val out = if (!active) 1f else when {
            local < 0.08f -> 0f
            local < 0.7f -> pop((local - 0.08f) * ORBIT_LOOP_MS)
            else -> (1f - (local - 0.7f) / 0.2f).coerceIn(0f, 1f)
        }
        val angle = (-135f + i * 90f) * (Math.PI.toFloat() / 180f)
        Box(
            Modifier
                .offset { IntOffset((cos(angle) * reach * out).toInt(), (sin(angle) * reach * out).toInt()) }
                .graphicsLayer { scaleX = out.coerceIn(0f, 1.2f); scaleY = scaleX; alpha = out.coerceIn(0f, 1f) },
        ) { Sphere(SphereFace.Glyph(icon, vita.play.brush), Size.sphereSmall + Spacing.s4) }
    }
    Sphere(SphereFace.Glyph(Mdi.heart, vita.play.brush), Size.orbitSphere + Spacing.s8)
}

/** A bubble with an arrow out of it, which pulses once when chosen. */
@Composable
private fun BoxScope.LaunchIllustration(active: Boolean) {
    val vita = Phone2.vita
    val pulse = remember { Animatable(1f) }
    val bouncy = Phone2.motion.spring.bouncy
    LaunchedEffect(active) {
        if (active) { pulse.snapTo(1.25f); pulse.animateTo(1f, bouncy.spec()) }
    }
    Sphere(SphereFace.Glyph(Mdi.heart, vita.play.brush), Size.orbitSphere + Spacing.s8)
    Box(
        Modifier
            .align(Alignment.TopEnd)
            .graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }
            .size(Size.pillSmall)
            .glass(CircleShape, vita.pillOff.brush, vita, dropY = Dp.Hairline, dropBlur = Dp.Hairline),
        contentAlignment = Alignment.Center,
    ) { Glyph(Mdi.arrowTopRight, vita.accent, Size.icon + Spacing.s2) }
}

// ── 4 · Feel ────────────────────────────────────────────────────────────────────────────────────

@Composable
private fun FeelStep(settings: LauncherSettings) {
    val vita = Phone2.vita
    val motion = Phone2.motion
    // Picking a haptic level plays that level's tick
    val haptics = rememberHaptics()
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(settings.haptics) { if (first[0]) first[0] = false else haptics.perform(Haptic.Tick) }
    val context = LocalContext.current
    val tiltSensor = remember { hasTiltSensor(context) }

    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s20), verticalAlignment = Alignment.CenterVertically) {
        listOf(Triple(Mdi.chat, vita.success, 4), Triple(Mdi.musicNote, vita.play, 0), Triple(Mdi.camera, vita.badge, 2)).forEach { (icon, pair, n) ->
            Box {
                Sphere(SphereFace.Glyph(icon, pair.brush), Size.orbitSphere + Spacing.s8)
                androidx.compose.animation.AnimatedVisibility(
                    settings.badges && n > 0,
                    modifier = Modifier.align(Alignment.TopEnd).offset(Spacing.s4, -Spacing.s4),
                    enter = scaleIn(motion.spring.bouncy.spec()) + fadeIn(motion.tween(motion.duration.short)),
                    exit = scaleOut(motion.tween(motion.duration.short)) + fadeOut(motion.tween(motion.duration.short)),
                ) { Badge(n) }
            }
        }
    }
    Spacer(Modifier.height(Spacing.s32))
    SettingsGroup(null) {
        SettingsRow("Wallpaper motion", leading = { GlyphSphere(Mdi.waves) }) {
            Segmented(WallpaperMotion.entries, settings.wallpaperMotion, { settings.wallpaperMotion = it }, { it.label })
        }
        SettingsRow("Haptics", divider = true, leading = { GlyphSphere(Mdi.vibrate) }) {
            Segmented(HapticLevel.entries, settings.haptics, { settings.haptics = it }, { it.label })
        }
        // Tilt shine: the sample spheres above catch the light as you tilt. No permission to ask for
        if (tiltSensor) {
            SettingsRow("Tilt shine", divider = true, leading = { GlyphSphere(Mdi.rotate3dVariant) }) {
                BatteryPill()
                Toggle(settings.tiltShine, { settings.tiltShine = it })
            }
        }
        SettingsRow("Badges", divider = true, leading = { GlyphSphere(Mdi.numeric4Circle) }) {
            Toggle(settings.badges, { settings.badges = it })
        }
    }
}

/** An inline warning that a setting costs battery (it keeps a sensor running). */
@Composable
private fun BatteryPill() {
    val vita = Phone2.vita
    val ink = vita.play.end
    Row(
        Modifier
            .background(vita.play.start.copy(alpha = 0.16f), CircleShape)
            .padding(start = Spacing.s4, end = Spacing.s8, top = Spacing.s2, bottom = Spacing.s2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s2),
    ) {
        Glyph(Mdi.batteryAlertVariantOutline, ink, Size.iconSmall - Spacing.s2)
        BasicText("Battery", style = Phone2.type.vita.hint.copy(color = ink))
    }
}

// ── 5 · Wallpaper ───────────────────────────────────────────────────────────────────────────────

/**
 * Your own wallpaper shows for a moment between an app and Home. Matching it to All's gradient
 * (HomeWallpaper) makes that moment seamless. The lock screen keeps its wallpaper.
 */
@Composable
private fun WallpaperStep(wallpaper: WallpaperMatch) {
    val vita = Phone2.vita
    val type = Phone2.type.vita
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.s14), verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
        PermissionCard(
            Mdi.image, vita.badge.brush, "Home wallpaper",
            "Use Home's colours in place of your wallpaper for a smoother close from any app.",
            wallpaper.matched, action = if (wallpaper.busy) "Matching…" else "Match", onAllow = wallpaper.match,
        )
        Row(Modifier.padding(start = Spacing.s20, top = Spacing.s12), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s6)) {
            Glyph(Mdi.lock, vita.mute, Size.iconSmall - Spacing.s2)
            BasicText("Your lock screen stays as it is.", style = type.body.copy(color = vita.mute))
        }
    }
}

// ── 6 · Permissions ─────────────────────────────────────────────────────────────────────────────

private class Permissions(val home: Boolean, val notifications: Boolean)

/** Whether phone2 is the home app and has notification access, re-checked on every resume. */
@Composable
private fun rememberPermissions(): Permissions {
    val context = LocalContext.current
    var p by remember { mutableStateOf(Permissions(false, false)) }
    LifecycleResumeEffect(Unit) {
        p = Permissions(
            home = context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME),
            notifications = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context),
        )
        onPauseOrDispose {}
    }
    return p
}

@Composable
private fun PermissionsStep() {
    val vita = Phone2.vita
    val type = Phone2.type.vita
    val context = LocalContext.current
    val granted = rememberPermissions()
    val roleRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.s14), verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
        PermissionCard(Mdi.home, vita.badge.brush, "Default home app", null, granted.home) {
            val roles = context.getSystemService(RoleManager::class.java)
            if (roles.isRoleAvailable(RoleManager.ROLE_HOME)) roleRequest.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
            else context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        }
        PermissionCard(Mdi.bellBadge, vita.orb.brush, "Notification access", null, granted.notifications) {
            val component = ComponentName(context, Phone2NotificationListener::class.java).flattenToString()
            val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component)
            runCatching { context.startActivity(detail) }.onFailure { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        }
        Row(Modifier.padding(start = Spacing.s20, top = Spacing.s12), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s6)) {
            Glyph(Mdi.toggleSwitchOutline, vita.mute, Size.iconSmall - Spacing.s2)
            BasicText("Both are optional.", style = type.body.copy(color = vita.mute))
        }
    }
}

@Composable
private fun PermissionCard(icon: ImageVector, brush: Brush, title: String, why: String?, granted: Boolean, action: String = "Allow", onAllow: () -> Unit) {
    val vita = Phone2.vita
    val type = Phone2.type.vita
    val motion = Phone2.motion
    // Coming back granted, the sphere glows once
    val glow = remember { Animatable(0f) }
    val was = remember { booleanArrayOf(granted) }
    LaunchedEffect(granted) {
        if (granted && !was[0]) { glow.snapTo(1f); glow.animateTo(0f, tween(GLOW_SWEEP_MS)) }
        was[0] = granted
    }
    Row(
        Modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(Size.settingsRadius), vita.glass.brush, vita, dropY = Spacing.s2 + Size.rimThin, dropBlur = Spacing.s10)
            .padding(Spacing.s14),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        Sphere(
            SphereFace.Glyph(icon, brush), Size.sphere + Spacing.s4,
            modifier = Modifier.dropShadow(CircleShape, Shadow(radius = Spacing.s20, color = vita.shadow.focus.copy(alpha = glow.value))),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s2)) {
            BasicText(title, style = type.label.copy(color = vita.ink))
            if (why != null) BasicText(why, style = type.body.copy(color = vita.mute))
        }
        AnimatedContent(
            granted,
            transitionSpec = { scaleIn(motion.spring.bouncy.spec()) + fadeIn(motion.tween(motion.duration.short)) togetherWith scaleOut(motion.tween(motion.duration.short)) + fadeOut(motion.tween(motion.duration.short)) },
            label = "permission",
        ) { on ->
            if (on) {
                Sphere(SphereFace.Glyph(Mdi.checkBold, vita.success.brush), Size.pillSmall)
            } else {
                Box(
                    Modifier
                        .height(Size.pillSmall - Spacing.s2)
                        .clip(CircleShape)
                        .background(vita.routeOn.brush)
                        .clickable(onClick = onAllow)
                        .padding(horizontal = Spacing.s14),
                    contentAlignment = Alignment.Center,
                ) { BasicText(action, style = type.label.copy(color = vita.rim)) }
            }
        }
    }
}

private const val WORDMARK = "phone2"
private const val INTRO_SWEEP = 2f
private const val INTRO_MS = 1600
private const val STEP_SWEEP = 0.6f
private const val GREETING_MS = 600L
private const val LETTERS_MS = 900L
private const val LETTER_STAGGER_MS = 30L
private const val GLOW_MS = 1100L
private const val GLOW_SWEEP_MS = 900
private const val BUTTON_DELAY_MS = 1600L
private const val GHOST_LOOP_MS = 14000
private const val GHOST_ALPHA = 0.14f
private const val ORBIT_LOOP_MS = 2400
private const val ORBIT_STAGGER_MS = 40f
