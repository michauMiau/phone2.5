package hrln.interactive.phone2.designsystem.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import hrln.interactive.phone2.designsystem.LocalTilt
import hrln.interactive.phone2.designsystem.Phone2
import hrln.interactive.phone2.designsystem.Size
import hrln.interactive.phone2.designsystem.Spacing

/** What fills a bubble or sphere. */
sealed interface SphereFace {
    /** A full-bleed app icon (the adaptive icon's layers, already cropped to a square). */
    data class Icon(val bitmap: ImageBitmap) : SphereFace

    /** A white mdi glyph on a token gradient, as the design file draws it. */
    data class Glyph(val icon: ImageVector, val brush: Brush) : SphereFace

    /** A plain token gradient, like the pool table's cue ball. */
    data class Solid(val brush: Brush) : SphereFace

    /**
     * An icon's silhouette (its monochrome layer, or the icon itself) tinted with [color], as the
     * themed and aero styles draw it (design/specs/icons.md). [reflection] is the extra gloss
     * over the glyph, 0…1: Aero's editable reflection.
     */
    data class Tinted(val mask: ImageBitmap, val color: Color, val reflection: Float = 0f) : SphereFace
}

/**
 * The disc an icon sits on (design/specs/icons.md › The circle): [color] at [transparency],
 * its edge softened by [blur] (0…1 of `spacing/8`) and veiled in white by [frost] (0…1, up to
 * 70%). It replaces the sphere's white `vita/rim` background, so transparency shows the wallpaper.
 */
data class IconCircle(val color: Color, val transparency: Float, val blur: Float, val frost: Float)

/**
 * How far every icon face is turned, in degrees (launcher/Orientation.kt): Home locks portrait and
 * turns the faces a quarter turn when the device lies in landscape, so the icons read upright
 * without the grid moving. Zero in portrait; every face under HomeScreen reads this.
 *
 * The angle is a state read while drawing, like [LocalTilt]'s highlight: the spring's frames
 * redraw each face's layer instead of recomposing Home and every bubble on it.
 */
val LocalFaceRotation = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

@Composable
private fun BoxScope.Face(face: SphereFace, d: Dp, glyphRatio: Float) {
    // With Tilt shine on, the face rolls a little under the glass, against the reflection
    Box(Modifier.matchParentSize().faceRoll(LocalTilt.current)) {
        when (face) {
            is SphereFace.Icon -> Image(
                face.bitmap, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            is SphereFace.Glyph -> {
                Box(Modifier.matchParentSize().background(face.brush))
                Glyph(face.icon, vita.rim, d * glyphRatio, Modifier.align(Alignment.Center))
            }
            is SphereFace.Solid -> Box(Modifier.matchParentSize().background(face.brush))
            is SphereFace.Tinted -> {
                Image(
                    face.mask, contentDescription = null, contentScale = ContentScale.Crop,
                    colorFilter = ColorFilter.tint(face.color),
                    modifier = Modifier.matchParentSize(),
                )
                // Aero's reflection: a crescent gloss and a specular spot over the glyph
                if (face.reflection > 0f) {
                    val a = face.reflection
                    Box(
                        Modifier.matchParentSize().drawBehind {
                            drawRect(
                                Brush.linearGradient(
                                    listOf(Color.White.copy(alpha = 0.4f * a), Color.Transparent),
                                    start = Offset.Zero, end = Offset(0f, size.height * 0.45f),
                                ),
                            )
                            drawCircle(
                                Brush.radialGradient(
                                    0f to Color.White.copy(alpha = 0.5f * a), 1f to Color.White.copy(alpha = 0f),
                                    center = Offset(size.width * 0.5f, size.height * 0.16f), radius = size.width * 0.22f,
                                ),
                            )
                        },
                    )
                }
            }
        }
    }
}

/**
 * The Vita bubble (Components › Bubble): an 84 glossy sphere with a 3 px white rim, the
 * crescent gloss and bottom bounce light. States: default, [badge] count, [isNew] tag, [selected]
 * focus ring. Pressing scales it to `motion/pressedScale/bubble` on the bouncy spring; a changing
 * badge count rolls and the badge itself pops in and out on the same spring.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Bubble(
    face: SphereFace,
    modifier: Modifier = Modifier,
    badge: Int = 0,
    isNew: Boolean = false,
    selected: Boolean = false,
    circle: IconCircle? = null,
    contentDescription: String? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit = {},
) {
    val d = Size.bubble
    val motion = Phone2.motion
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) motion.pressedScale.bubble else 1f,
        motion.spring.bouncy.spec(),
        label = "bubble press",
    )
    val ring by animateFloatAsState(if (selected) 1f else 0f, motion.spring.bouncy.spec(), label = "bubble ring")
    // The rotation is already animated once by Home; all faces use that same angle

    Box(
        modifier
            .requiredSize(d)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .combinedClickable(
                interactionSource = interaction, indication = null,
                onClickLabel = contentDescription, onLongClick = onLongClick, onClick = onClick,
            ),
    ) {
        // Selected: 3 px accent ring 7 out from the rim, with a glow
        if (ring > 0f) {
            val ringShape = CircleShape
            Box(
                Modifier
                    .align(Alignment.Center)
                    .requiredSize(d + Size.focusGap * 2)
                    .graphicsLayer {
                        alpha = ring; scaleX = 0.9f + 0.1f * ring; scaleY = scaleX
                        compositingStrategy = CompositingStrategy.ModulateAlpha // keeps the glow unclipped
                    }
                    .dropShadow(ringShape, Shadow(radius = Spacing.s16, color = vita.shadow.focus))
                    .border(Size.focusRing, vita.accent, ringShape),
            )
        }
        BubbleGlass(face, Modifier.fillMaxSize(), circle, LocalFaceRotation.current)
        // Badge: 26 at x d−24, y −2
        AnimatedVisibility(
            visible = badge > 0,
            modifier = Modifier.align(Alignment.TopEnd).offset(Spacing.s2, -Spacing.s2),
            enter = scaleIn(motion.spring.bouncy.spec()) + fadeIn(motion.tween(motion.duration.short)),
            exit = scaleOut(motion.tween(motion.duration.short)) + fadeOut(motion.tween(motion.duration.short)),
        ) { Badge(badge) }
        if (isNew) {
            NewTag(Modifier.align(Alignment.BottomCenter).offset(y = Spacing.s8))
        }
    }
}

/** The bubble's glass sphere itself, without its states or touch handling. */
@Composable
private fun BubbleGlass(face: SphereFace, modifier: Modifier, circle: IconCircle? = null, faceTurn: State<Float> = mutableFloatStateOf(0f)) {
    val d = Size.bubble
    Box(
        modifier
            .sphereDepth(d, vita)
            .clip(CircleShape),
    ) {
        // The icon's circle replaces the white rim background when the style draws one
        if (circle == null) Box(Modifier.matchParentSize().background(vita.rim)) else IconDisc(circle)
        // The face turns as one (landscape), inside the round clip; the gloss and rim stay still.
        // The angle is read while drawing, so the spring's frames redraw this layer alone
        Box(Modifier.matchParentSize().graphicsLayer { rotationZ = faceTurn.value }) { Face(face, d, glyphRatio = 0.48f) }
        Box(Modifier.matchParentSize().sphereLights(d, vita))
        // Crescent gloss: an oval (x .2d, y .07d, .6d × .34d) that stays inside the rim; the fig's
        // .66d-wide stadium pokes past the circle at its top corners and gets cut by the clip.
        // With Tilt shine on it slides as you tilt, with a pool-ball specular spot
        Box(Modifier.matchParentSize().tiltGloss(vita.gloss, vita.rim, vita.light.core, LocalTilt.current))
        Box(Modifier.matchParentSize().border(Size.bubbleRim, vita.rim, CircleShape))
    }
}

/** The disc behind an icon: [IconCircle]'s colour at its transparency, blurred edge, white frost. */
@Composable
private fun BoxScope.IconDisc(circle: IconCircle) {
    Box(
        Modifier
            .matchParentSize()
            .background(circle.color.copy(alpha = circle.transparency))
            .then(if (circle.blur > 0f) Modifier.blur(Spacing.s8 * circle.blur) else Modifier),
    ) {
        if (circle.frost > 0f) Box(Modifier.matchParentSize().background(Color.White.copy(alpha = circle.frost * 0.7f)))
    }
}

/**
 * A pool ball (design/specs/pool.md › Balls), at bubble size for the table to move and scale with a
 * graphics layer. No rim: the face is the ball's paint. Lit like a phenolic ball under the table
 * lamp: shaded towards its edges, a crisp lamp specular in a soft sheen, and green bounce light
 * from the felt along its bottom. With Tilt shine the light slides as you tilt. No touch handling;
 * the table draws its shadow on the cloth.
 */
@Composable
fun PoolBall(face: SphereFace, modifier: Modifier = Modifier) {
    val d = Size.bubble
    val tilt = LocalTilt.current
    val bounce = Phone2.pool.cushionEdge
    val faceTurn = LocalFaceRotation.current
    Box(modifier.requiredSize(d).clip(CircleShape)) {
        Box(Modifier.matchParentSize().graphicsLayer { rotationZ = faceTurn.value }) { Face(face, d, glyphRatio = 0.48f) }
        Box(Modifier.matchParentSize().ballLight(tilt, bounce))
    }
}

/** The ball's lighting, drawn over its face (see [PoolBall]). */
private fun Modifier.ballLight(tilt: hrln.interactive.phone2.designsystem.Tilt?, bounce: androidx.compose.ui.graphics.Color): Modifier =
    drawBehind {
        val w = size.width
        val h = tilt?.highlight ?: androidx.compose.ui.geometry.Offset.Zero
        val black = androidx.compose.ui.graphics.Color.Black
        val white = androidx.compose.ui.graphics.Color.White
        val light = androidx.compose.ui.geometry.Offset(w * (0.36f + h.x * 0.1f), w * (0.3f + h.y * 0.1f))
        // Form shading: the far side of the sphere turns away from the lamp
        drawRect(Brush.radialGradient(0f to black.copy(alpha = 0f), 0.42f to black.copy(alpha = 0f), 0.78f to black.copy(alpha = 0.3f), 1f to black.copy(alpha = 0.62f), center = light, radius = w * 0.98f))
        // Edge falloff all round (a sphere's silhouette is always darker)
        val mid = androidx.compose.ui.geometry.Offset(w / 2, w / 2)
        drawRect(Brush.radialGradient(0.78f to black.copy(alpha = 0f), 1f to black.copy(alpha = 0.38f), center = mid, radius = w / 2))
        // Felt bounce along the bottom
        drawRect(Brush.radialGradient(0f to bounce.copy(alpha = 0.42f), 1f to bounce.copy(alpha = 0f), center = androidx.compose.ui.geometry.Offset(w / 2, w * 1.04f), radius = w * 0.42f))
        // Broad sheen, then the lamp's hot spot, and a faint second reflection low on the far side
        drawRect(Brush.radialGradient(0f to white.copy(alpha = 0.38f), 1f to white.copy(alpha = 0f), center = light, radius = w * 0.4f))
        drawCircle(Brush.radialGradient(0f to white, 0.45f to white.copy(alpha = 0.92f), 1f to white.copy(alpha = 0f), center = light, radius = w * 0.1f), w * 0.1f, light)
        val low = androidx.compose.ui.geometry.Offset(w * (0.7f - h.x * 0.06f), w * (0.8f - h.y * 0.06f))
        drawCircle(Brush.radialGradient(0f to white.copy(alpha = 0.22f), 1f to white.copy(alpha = 0f), center = low, radius = w * 0.11f), w * 0.11f, low)
    }

/** The unread count bubble: `vita/badge` gradient, white rim, the number rolls when it changes. */
@Composable
fun Badge(count: Int, modifier: Modifier = Modifier) {
    val motion = Phone2.motion
    val shape = CircleShape
    Box(
        modifier
            .defaultMinSize(Size.badge, Size.badge)
            .dropShadow(shape, Shadow(radius = Spacing.s6, color = vita.shadow.badge, offset = down(Spacing.s2)))
            .background(vita.badge.brush, shape)
            .border(Size.badgeRim, vita.rim, shape)
            .padding(horizontal = Spacing.s6),
        contentAlignment = Alignment.Center,
    ) {
        RollingCount(count, Phone2.type.vita.badge.copy(color = vita.rim))
    }
}

/** A number that rolls up when it grows and down when it shrinks (bouncy spring). */
@Composable
fun RollingCount(count: Int, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
    val motion = Phone2.motion
    AnimatedContent(
        targetState = count,
        modifier = modifier,
        transitionSpec = {
            val up = targetState > initialState
            (slideInVertically(motion.spring.bouncy.spec()) { if (up) it else -it } + fadeIn(motion.tween(motion.duration.short)))
                .togetherWith(slideOutVertically(motion.tween(motion.duration.short)) { if (up) -it else it } + fadeOut(motion.tween(motion.duration.short)))
        },
        label = "count",
    ) { BasicText(it.toString(), style = style) }
}

/** The blue "NEW" tag for newly installed apps (44 × 20). */
@Composable
fun NewTag(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Size.tagHeight / 2)
    Box(
        modifier
            .size(Size.tagWidth, Size.tagHeight)
            .dropShadow(shape, Shadow(radius = Spacing.s6, color = vita.shadow.badge, offset = down(Spacing.s2)))
            .background(vita.badge.brush, shape)
            .border(Size.rimThin * 1.5f, vita.rim, shape),
        contentAlignment = Alignment.Center,
    ) { BasicText("NEW", style = Phone2.type.vita.tag.copy(color = vita.rim)) }
}

/**
 * Inline sphere (Components › Sphere): 28–52, 1.5–2 px rim, lit from the top. Used in
 * notification rows, search pills, the top hit and the Now Playing strip. [circle] draws an
 * [IconCircle] disc instead of the white background, as the icon styles do on Home's bubbles.
 */
@Composable
fun Sphere(face: SphereFace, size: Dp, modifier: Modifier = Modifier, drop: androidx.compose.ui.graphics.Color = vita.shadow.bubble, circle: IconCircle? = null) {
    val faceTurn = LocalFaceRotation.current
    Box(
        modifier
            .size(size)
            .dropShadow(CircleShape, Shadow(radius = size / 5, color = drop, offset = down(size / 12)))
            .clip(CircleShape),
    ) {
        if (circle == null) Box(Modifier.matchParentSize().background(vita.rim)) else IconDisc(circle)
        Box(Modifier.matchParentSize().graphicsLayer { rotationZ = faceTurn.value }) { Face(face, size, glyphRatio = 0.5f) }
        Box(Modifier.matchParentSize().smallSphereLights(size, vita))
        LocalTilt.current?.let { Box(Modifier.matchParentSize().tiltSpot(vita.rim, vita.light.core, it)) }
        Box(Modifier.matchParentSize().border(if (size >= Size.pillSmall) Spacing.s2 else Size.rimThin * 1.5f, vita.rim, CircleShape))
    }
}

/** The Ask orb: a sphere on `vita/orb` with the sparkle glyph. */
@Composable
fun Orb(size: Dp, modifier: Modifier = Modifier) {
    Sphere(SphereFace.Glyph(Mdi.creation, vita.orb.brush), size, modifier, drop = vita.shadow.badge)
}

/** An ellipse filling its bounds. */
internal val OvalShape = GenericShape { size, _ -> addOval(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height)) }
