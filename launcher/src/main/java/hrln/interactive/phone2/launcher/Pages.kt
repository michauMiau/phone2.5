package hrln.interactive.phone2.launcher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import hrln.interactive.phone2.designsystem.Phone2
import hrln.interactive.phone2.designsystem.Size
import hrln.interactive.phone2.designsystem.Spacing
import hrln.interactive.phone2.designsystem.components.Glyph
import hrln.interactive.phone2.designsystem.components.GlassPill
import hrln.interactive.phone2.designsystem.components.Mdi
import hrln.interactive.phone2.designsystem.components.RollingCount
import hrln.interactive.phone2.designsystem.components.Sphere

// Each page fills the screen and runs under the category bar: [header] is the bar's bottom edge.

/** All: every app. */
@Composable
fun AllPage(apps: List<LaunchableApp>, host: BubbleHost, header: Dp, navBottom: Dp, onDots: (GridDots) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        HoneycombPager(apps, host, top = header + Size.gridTop, bottom = navBottom, header = header, onDots = onDots)
    }
}

/**
 * Unread: "12 unread" and Mark all read, the apps with notifications, above the reverse sheet. The
 * page only exists while something is unread.
 */
@Composable
fun UnreadPage(apps: List<LaunchableApp>, unread: Int, host: BubbleHost, header: Dp, reserved: Dp, onMarkAllRead: () -> Unit, onDots: (GridDots) -> Unit) {
    val vita = Phone2.vita
    val type = Phone2.type.vita
    Box(Modifier.fillMaxSize()) {
        // The grid fills the page, so the summary row goes on top of it to stay tappable; the
        // grid blurs as it scrolls up under it
        HoneycombPager(apps, host, top = header + Size.gridTopUnread, bottom = reserved + Spacing.s20, header = header, onDots = onDots)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.s24).padding(top = header + Spacing.s14).height(Size.pillSmall),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RollingCount(unread, type.heading.copy(color = vita.ink))
            BasicText(" unread", style = type.heading.copy(color = vita.ink), modifier = Modifier.weight(1f))
            GlassPill(onClick = onMarkAllRead) {
                Box(Modifier.padding(start = Spacing.s4)) { Glyph(Mdi.checkAll, vita.accent, Size.iconSmall) }
                BasicText("Mark all read", style = type.body.copy(color = vita.accent, fontWeight = type.label.fontWeight))
            }
        }
    }
}

/**
 * A space (Talk, Listen, Go, Work, Play): its apps.
 */
@Composable
fun SpacePage(space: Space, apps: List<LaunchableApp>, host: BubbleHost, header: Dp, navBottom: Dp, onDots: (GridDots) -> Unit) {
    val vita = Phone2.vita
    val type = Phone2.type.vita
    Box(Modifier.fillMaxSize()) {
        if (apps.isEmpty()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = header + Size.sphereHero * 2),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText("Nothing in ${space.label} yet", style = type.label.copy(color = vita.mute))
            }
        } else {
            HoneycombPager(apps, host, top = header + Size.gridTop, bottom = navBottom, header = header, onDots = onDots)
        }
    }
}

/**
 * A collection's page (collections.md): its apps in the order they were added. Empty, it says so
 * and offers Add apps, which opens the collection in Launcher settings.
 */
@Composable
fun CollectionPage(collection: AppCollection?, gridApps: List<LaunchableApp>, host: BubbleHost, header: Dp, navBottom: Dp, onAddApps: () -> Unit, onDots: (GridDots) -> Unit) {
    val vita = Phone2.vita
    val type = Phone2.type.vita
    val byKey = remember(gridApps) { gridApps.associateBy { it.component.flattenToString() } }
    val apps = remember(collection, byKey) { collection?.apps.orEmpty().mapNotNull(byKey::get) }
    Box(Modifier.fillMaxSize()) {
        if (apps.isEmpty()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = header + Size.sphereHero * 2),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.s12),
            ) {
                BasicText("Nothing in ${collection?.name ?: "this collection"} yet", style = type.label.copy(color = vita.mute))
                GlassPill(onClick = onAddApps) {
                    Box(Modifier.padding(start = Spacing.s4)) { Glyph(Mdi.plus, vita.accent, Size.iconSmall) }
                    BasicText("Add apps", style = type.body.copy(color = vita.accent, fontWeight = type.label.fontWeight))
                }
                BasicText("or long-press any app › Collections", style = type.body.copy(color = vita.mute))
            }
        } else {
            HoneycombPager(apps, host, top = header + Size.gridTop, bottom = navBottom, header = header, onDots = onDots)
        }
    }
}

