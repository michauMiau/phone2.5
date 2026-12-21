package hrln.interactive.phone2.launcher

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import hrln.interactive.phone2.designsystem.Phone2
import hrln.interactive.phone2.designsystem.Size
import hrln.interactive.phone2.designsystem.components.Sphere
import kotlin.math.roundToInt

/** Which bottom corner of Home a docked app sits in. */
enum class DockCorner { Left, Right }

/**
 * One corner-dock slot (home.md › the corner dock): a small sphere pinned to a bottom corner of
 * the home card, on every category page. Drag an app bubble onto it — with *Drag to reorder* on —
 * to pin that app there; tap a pinned slot to launch it, long-press to take it out. An empty slot
 * is a faint ring that never eats taps: it brightens while a reorder drag is in flight and turns
 * accent-coloured while the dragged icon is over it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CornerDockSlot(
    app: LaunchableApp?,
    host: BubbleHost,
    /** A reorder drag is in flight: the empty slot brightens, inviting the drop. */
    dragging: Boolean,
    /** The dragged icon is over this slot. */
    hovered: Boolean,
    /** Reports the slot's bounds in root px, so Home can hit-test drops onto it. */
    onPlaced: (androidx.compose.ui.geometry.Rect) -> Unit,
    onLaunch: (LaunchableApp, android.graphics.Rect) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vita = Phone2.vita
    val bounds = remember { android.graphics.Rect() }
    val scale by animateFloatAsState(
        if (hovered) 1.18f else 1f,
        Phone2.motion.spring.bouncy.spec(),
        label = "dock hover",
    )
    Box(
        modifier
            .size(Size.sphere)
            .onGloballyPositioned {
                val r = it.boundsInRoot()
                bounds.set(r.left.roundToInt(), r.top.roundToInt(), r.right.roundToInt(), r.bottom.roundToInt())
                onPlaced(r)
            }
            .graphicsLayer { scaleX = scale; scaleY = scale },
        contentAlignment = Alignment.Center,
    ) {
        if (app != null) {
            Sphere(
                face = host.face(app),
                size = Size.sphere,
                circle = host.circle(app),
                modifier = Modifier.combinedClickable(
                    onClick = { onLaunch(app, android.graphics.Rect(bounds)) },
                    onLongClick = onRemove,
                ),
            )
        } else {
            Box(
                Modifier
                    .size(Size.sphere)
                    .border(
                        width = if (hovered || dragging) Size.focusRing else Size.rimThin * 1.5f,
                        color = when {
                            hovered -> vita.accent
                            dragging -> vita.ink.copy(alpha = 0.55f)
                            else -> vita.ink.copy(alpha = 0.3f)
                        },
                        shape = CircleShape,
                    ),
            )
        }
    }
}