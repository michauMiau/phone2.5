package hrln.interactive.phone2.launcher

import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.LifecycleResumeEffect
import hrln.interactive.phone2.designsystem.HapticLevel
import hrln.interactive.phone2.designsystem.LocalHapticLevel
import hrln.interactive.phone2.designsystem.LocalTilt
import hrln.interactive.phone2.designsystem.hasTiltSensor
import hrln.interactive.phone2.designsystem.rememberTilt
import hrln.interactive.phone2.designsystem.Phone2
import hrln.interactive.phone2.designsystem.Phone2Theme
import hrln.interactive.phone2.designsystem.Size
import hrln.interactive.phone2.designsystem.Spacing
import hrln.interactive.phone2.designsystem.components.Disclosure
import hrln.interactive.phone2.designsystem.components.GlyphSphere
import hrln.interactive.phone2.designsystem.components.SearchMode
import hrln.interactive.phone2.designsystem.components.Segmented
import hrln.interactive.phone2.designsystem.components.SettingsBack
import hrln.interactive.phone2.designsystem.components.SettingsGroup
import hrln.interactive.phone2.designsystem.components.SettingsRow
import hrln.interactive.phone2.designsystem.components.SettingsTitle
import hrln.interactive.phone2.designsystem.components.SpacePicks
import hrln.interactive.phone2.designsystem.components.Sphere
import hrln.interactive.phone2.designsystem.components.SphereFace
import hrln.interactive.phone2.designsystem.components.Toggle
import hrln.interactive.phone2.designsystem.components.IconChoice
import hrln.interactive.phone2.designsystem.components.Mdi
import hrln.interactive.phone2.designsystem.components.SettingsTextField
import hrln.interactive.phone2.designsystem.components.Bubble
import hrln.interactive.phone2.designsystem.components.SettingSlider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import hrln.interactive.phone2.designsystem.components.Glyph
import hrln.interactive.phone2.designsystem.components.PageDots
import hrln.interactive.phone2.designsystem.components.edgeBlur

/**
 * Launcher settings (design/specs/settings.md): its own bubble on Home, labelled "Launcher
 * settings", so it also shows up in search. Changes write straight to [LauncherSettings].
 */
class SettingsActivity : ComponentActivity() {
    companion object {
        const val EXTRA_COLLECTION = "collection"
    }

    /** A collection to open straight away (from a collection page's Add apps). */
    private val requested = mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requested.value = intent.getStringExtra(EXTRA_COLLECTION)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) requested.value = intent.getStringExtra(EXTRA_COLLECTION)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val settings = LauncherSettings.get(this)
        val repo = AppRepository(this)
        setContent {
            Phone2Theme(dark = false) {
                CompositionLocalProvider(LocalHapticLevel provides settings.haptics, LocalTilt provides rememberTilt(settings.tiltShine)) {
                    SettingsScreen(settings, repo, requested.value, onRequestHandled = { requested.value = null }, onDone = ::finish)
                }
            }
        }
    }
}

private enum class SettingsPage { Root, Categories, Sort, Hidden, Collection, Icons, Wallpaper }

@Composable
fun SettingsScreen(settings: LauncherSettings, repo: AppRepository, requested: String?, onRequestHandled: () -> Unit, onDone: () -> Unit) {
    val vita = Phone2.vita
    val density = LocalDensity.current
    var page by rememberSaveable { mutableStateOf(SettingsPage.Root) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(requested) {
        if (requested != null && settings.collection(requested) != null) { editing = requested; page = SettingsPage.Collection }
        if (requested != null) onRequestHandled()
    }
    // A deleted collection's editor falls back to the list
    if (page == SettingsPage.Collection && settings.collection(editing) == null) page = SettingsPage.Root
    var apps by remember { mutableStateOf(emptyList<LaunchableApp>()) }
    val iconPx = with(density) { Size.sphereSmall.roundToPx() * 2 }
    val iconBg = vita.rim.toArgb()
    LaunchedEffect(settings.iconStyle) { apps = emptyList(); apps = repo.launchableApps(iconPx, iconBg).filter { !repo.isOwn(it) } }
    BackHandler(enabled = page != SettingsPage.Root) { page = SettingsPage.Root }

    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val motion = Phone2.motion
    Box(Modifier.fillMaxSize().background(vita.wallpaper.brush)) {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val forward = targetState != SettingsPage.Root
                (slideInHorizontally(motion.spring.firm.spec()) { if (forward) it / 3 else -it / 3 } + fadeIn(motion.tween(motion.duration.medium)))
                    .togetherWith(slideOutHorizontally(motion.spring.firm.spec()) { if (forward) -it / 3 else it / 3 } + fadeOut(motion.tween(motion.duration.short)))
            },
            label = "settings page",
        ) { p ->
            LazyColumn(
                // Groups soften into a blur as they scroll up under the status bar
                Modifier.fillMaxSize().edgeBlur(insets.calculateTopPadding() + Spacing.s8, fade = Spacing.s14),
                contentPadding = PaddingValues(top = insets.calculateTopPadding() + Spacing.s8, bottom = insets.calculateBottomPadding() + Spacing.s24),
            ) {
                when (p) {
                    SettingsPage.Root -> root(settings, apps, open = { page = it }, edit = { editing = it; page = SettingsPage.Collection }, onDone = onDone)
                    SettingsPage.Collection -> settings.collection(editing)?.let { c -> collection(settings, c, apps, back = { page = SettingsPage.Root }) }
                    SettingsPage.Categories -> categories(settings, back = { page = SettingsPage.Root })
                    SettingsPage.Sort -> sort(settings, apps, back = { page = SettingsPage.Root })
                    SettingsPage.Hidden -> hidden(settings, apps, back = { page = SettingsPage.Root })
                    SettingsPage.Icons -> icons(settings, apps, back = { page = SettingsPage.Root })
                    SettingsPage.Wallpaper -> wallpapers(settings, back = { page = SettingsPage.Root })
                }
            }
        }
    }
}

private fun LazyListScope.header(title: String, back: (() -> Unit)?, backLabel: String = "Settings") {
    item {
        if (back != null) SettingsBack(back, label = backLabel) else Spacer(Modifier.height(Spacing.s32))
        SettingsTitle(title, Modifier.padding(top = Spacing.s4, bottom = Spacing.s4))
    }
}

private fun LazyListScope.root(settings: LauncherSettings, apps: List<LaunchableApp>, open: (SettingsPage) -> Unit, edit: (String) -> Unit, onDone: () -> Unit) {
    header("Settings", back = onDone, backLabel = "Home")
    item {
        SettingsGroup("Icons") {
            SettingsRow("Customise icons", onClick = { open(SettingsPage.Icons) }) {
                NewBadge()
                Disclosure(settings.iconStyle.label)
            }
        }
    }
    item {
        SettingsGroup("Wallpaper") {
            SettingsRow("Customise wallpaper", onClick = { open(SettingsPage.Wallpaper) }) {
                Disclosure(if (settings.customWallpaperUri.isEmpty()) "Vita" else "Custom")
            }
        }
    }
    item {
        SettingsGroup("Home") {
            SettingsRow("Start on") {
                Segmented(StartOn.entries, settings.startOn, { settings.startOn = it }, { it.label })
            }
            val shown = Space.entries.count { it !in settings.hiddenSpaces }
            SettingsRow("Categories", divider = true, onClick = { open(SettingsPage.Categories) }) { Disclosure() }
            SettingsRow("Unread page", divider = true) {
                Toggle(settings.unreadPage, { settings.unreadPage = it })
            }
        }
    }
    item {
        SettingsGroup("Collections") {
            settings.collections.forEachIndexed { i, c ->
                val n = c.apps.size
                SettingsRow(c.name, divider = i > 0, onClick = { edit(c.id) }, leading = { GlyphSphere(c.glyph) }) { Disclosure("$n") }
            }
            SettingsRow(
                "New collection",
                divider = settings.collections.isNotEmpty(),
                onClick = { edit(settings.createCollection("").id) },
                leading = { GlyphSphere(Mdi.plus) },
            ) { Disclosure() }
        }
    }
    item {
        SettingsGroup("Apps") {
            SettingsRow("Sort into spaces", onClick = { open(SettingsPage.Sort) }) { Disclosure() }
            val hiddenCount = apps.count(settings::isHidden)
            SettingsRow("Hidden apps", divider = true, onClick = { open(SettingsPage.Hidden) }) {
                Disclosure(if (hiddenCount == 0) "None" else "$hiddenCount")
            }
            SettingsRow(
                "Tap opens",
                divider = true,
            ) { Segmented(TapOpens.entries, settings.tapOpens, { settings.tapOpens = it }, { it.label }) }
        }
    }
    item {
        SettingsGroup("Search") {
            SettingsRow("Pull down to search") {
                Toggle(settings.pullToSearch, { settings.pullToSearch = it })
            }
            SettingsRow("Starts in", divider = true) {
                Segmented(SearchMode.entries, settings.searchMode, { settings.searchMode = it }, { it.label })
            }
        }
    }
    item {
        SettingsGroup("Look and feel") {
            WallpaperRows(settings)
            SettingsRow("Wallpaper motion", divider = true) {
                NewBadge()
                Segmented(WallpaperMotion.entries, settings.wallpaperMotion, { settings.wallpaperMotion = it }, { it.label })
            }
            SettingsRow("Rotate icons with device", divider = true) {
                Toggle(settings.rotationEnabled, { settings.rotationEnabled = it })
            }
            SettingsRow("Haptics", divider = true) {
                Segmented(HapticLevel.entries, settings.haptics, { settings.haptics = it }, { it.label })
            }
            TiltRows(settings)
            SettingsRow("Badges", divider = true) {
                Toggle(settings.badges, { settings.badges = it })
            }
            WallpaperRow(settings)
        }
    }
    item {
        SettingsGroup("Gestures") {
            SettingsRow("Search from top") { ToggleWithBadge(settings.searchFromTop, { settings.searchFromTop = it }) }
            SettingsRow("Wallpaper long press", divider = true) { ToggleWithBadge(settings.wallpaperLongPress, { settings.wallpaperLongPress = it }) }
            SettingsRow("Top bar swipe", divider = true) { ToggleWithBadge(settings.topBarSwipe, { settings.topBarSwipe = it }) }
            SettingsRow("Drag to reorder", divider = true) { ToggleWithBadge(settings.dragReorder, { settings.dragReorder = it }) }
            SettingsRow("Swipe to app action", divider = true) { ToggleWithBadge(settings.swipeToAction, { settings.swipeToAction = it }) }
        }
    }
    item { AboutGroup() }
}

@Composable
private fun WallpaperRows(settings: LauncherSettings) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            settings.customWallpaperUri = uri.toString()
        }
    }
    SettingsRow("Wallpaper", onClick = { picker.launch("image/*") }) {
        NewBadge()
        Disclosure(if (settings.customWallpaperUri.isEmpty()) "Vita" else "Custom")
    }
    if (settings.customWallpaperUri.isNotEmpty()) {
        SettingsRow("Reset wallpaper", divider = true, onClick = { settings.customWallpaperUri = "" }) { Disclosure() }
    }
}

/** Small "NEW" chip marking a setting this fork added. */
@Composable
private fun NewBadge() {
    val vita = Phone2.vita
    Box(
        Modifier
            .background(vita.accent.copy(alpha = 0.16f), RoundedCornerShape(Spacing.s4))
            .padding(horizontal = Spacing.s4, vertical = Spacing.s2),
    ) {
        BasicText("NEW", style = Phone2.type.vita.caption.copy(color = vita.accent))
    }
}

/** A toggle with the "NEW" chip in front of it, for rows this fork added. */
@Composable
private fun ToggleWithBadge(checked: Boolean, onChange: (Boolean) -> Unit) {
    NewBadge()
    Toggle(checked, onChange)
}

/**
 * Look and feel › Tilt shine, and what it runs on. Motion sensors need no Android permission, so
 * there's nothing to grant: the second row says whether this phone has one, and that it's read
 * only while Home is on screen.
 */
@Composable
private fun TiltRows(settings: LauncherSettings) {
    val vita = Phone2.vita
    val type = Phone2.type.vita
    val context = LocalContext.current
    val sensor = remember { hasTiltSensor(context) }
    SettingsRow("Tilt shine", divider = true) {
        Toggle(settings.tiltShine && sensor, { if (sensor) settings.tiltShine = it })
    }
    SettingsRow("Motion sensor", divider = true) {
        if (sensor) {
            BasicText("No permission needed", style = type.body.copy(color = vita.mute))
            Glyph(Mdi.checkBold, vita.mute, Size.iconSmall)
        } else {
            BasicText("Not on this phone", style = type.body.copy(color = vita.mute))
        }
    }
}

/** Look and feel › Match wallpaper: the system home wallpaper in All's colours (HomeWallpaper). */
@Composable
private fun WallpaperRow(settings: LauncherSettings) {
    val vita = Phone2.vita
    val type = Phone2.type.vita
    val wallpaper = rememberWallpaperMatch(settings)
    SettingsRow("Match wallpaper", divider = true, onClick = wallpaper.match) {
        if (wallpaper.matched) {
            BasicText("Matched", style = type.body.copy(color = vita.mute))
            Glyph(Mdi.checkBold, vita.mute, Size.iconSmall)
        } else {
            BasicText(if (wallpaper.busy) "Matching…" else "Match", style = type.label.copy(color = vita.accent))
        }
    }
}

@Composable
private fun AboutGroup() {
    val context = LocalContext.current
    // Re-checked on resume, after a trip to the system's home app picker
    var isHome by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        isHome = context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
        onPauseOrDispose {}
    }
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "" }
    SettingsGroup("About") {
        SettingsRow(
            "Default home app",
            onClick = { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
        ) { Disclosure(if (isHome) "phone2" else "Change") }
        SettingsRow("Replay onboarding", divider = true, onClick = {
            LauncherSettings.get(context).replayOnboarding()
            context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }) { Disclosure() }
        SettingsRow("Version", divider = true) {
            BasicText(version, style = Phone2.type.vita.body.copy(color = Phone2.vita.mute))
        }
    }
}

private fun LazyListScope.categories(settings: LauncherSettings, back: () -> Unit) {
    header("Categories", back)
    item {
        SettingsGroup("All and Unread are always on") {
            Space.entries.forEachIndexed { i, s ->
                val shown = s !in settings.hiddenSpaces
                SettingsRow(s.label, divider = i > 0, leading = { GlyphSphere(s.icon, on = shown) }) {
                    Toggle(shown, { settings.setSpaceShown(s, it) })
                }
            }
        }
    }
}

private fun LazyListScope.sort(settings: LauncherSettings, apps: List<LaunchableApp>, back: () -> Unit) {
    header("Sort into spaces", back)
    item {
        SettingsGroup(null, Modifier.padding(top = Spacing.s14)) {
            apps.forEachIndexed { i, app ->
                val space = settings.spaceFor(app)
                SettingsRow(app.label, divider = i > 0, leading = { Sphere(SphereFace.Icon(app.icon), Size.sphereSmall) }) {
                    SpacePicks(Space.entries, space, { it.icon }) { settings.setSpace(app, it) }
                }
            }
        }
    }
}

private fun LazyListScope.hidden(settings: LauncherSettings, apps: List<LaunchableApp>, back: () -> Unit) {
    header("Hidden apps", back)
    item {
        SettingsGroup("Hidden apps stay in search") {
            apps.forEachIndexed { i, app ->
                SettingsRow(app.label, divider = i > 0, leading = { Sphere(SphereFace.Icon(app.icon), Size.sphereSmall) }) {
                    Toggle(settings.isHidden(app), { settings.setHidden(app, it) })
                }
            }
        }
    }
}

/**
 * The collection icons in pages of three rows (Settings · Collection › Icon), swiped up and down
 * like Home's pages, with the same page dots on the right. Opens on the chosen icon's page.
 */
@Composable
private fun IconPages(selected: String, onPick: (String) -> Unit) {
    val motion = Phone2.motion
    val pages = remember { CollectionIcons.all.chunked(CollectionIcons.PER_PAGE) }
    val pager = rememberPagerState(initialPage = pages.indexOfFirst { p -> p.any { it.first == selected } }.coerceAtLeast(0)) { pages.size }
    val rows = CollectionIcons.PER_PAGE / CollectionIcons.PER_ROW
    val row = Size.sphere + Spacing.s8 + Spacing.s4 * 2
    Box(Modifier.fillMaxWidth().height(row * rows + Spacing.s8)) {
        VerticalPager(
            state = pager,
            flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = motion.spring.firm.spec()),
            modifier = Modifier.fillMaxSize().padding(end = Size.iconSmall + Spacing.s6),
        ) { p ->
            Column(Modifier.fillMaxSize().padding(vertical = Spacing.s4)) {
                pages[p].chunked(CollectionIcons.PER_ROW).forEach { line ->
                    Row(Modifier.fillMaxWidth().height(row).padding(horizontal = Spacing.s8, vertical = Spacing.s4), horizontalArrangement = Arrangement.SpaceBetween) {
                        line.forEach { (name, glyph) -> IconChoice(glyph, selected = name == selected) { onPick(name) } }
                        // A short last row keeps the grid's columns
                        repeat(CollectionIcons.PER_ROW - line.size) { Spacer(Modifier.size(Size.sphere + Spacing.s8)) }
                    }
                }
            }
        }
        PageDots(
            count = pages.size,
            position = pager.currentPage + pager.currentPageOffsetFraction,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = Spacing.s8),
        )
    }
}

private fun LazyListScope.collection(settings: LauncherSettings, c: AppCollection, apps: List<LaunchableApp>, back: () -> Unit) {
    header(c.name, back)
    item {
        SettingsGroup("Name") {
            SettingsRow(null) {
                SettingsTextField(
                    c.name, { n -> settings.updateCollection(c.id) { it.copy(name = n) } },
                    placeholder = "Collection name",
                    maxLength = AppCollection.NAME_MAX,
                    modifier = Modifier.weight(1f),
                )
                // The cap keeps the open chip on screen; the count shows how close you are
                BasicText("${c.name.length}/${AppCollection.NAME_MAX}", style = Phone2.type.vita.body.copy(color = Phone2.vita.mute))
            }
        }
    }
    item {
        SettingsGroup("Icon") { IconPages(c.icon) { name -> settings.updateCollection(c.id) { it.copy(icon = name) } } }
    }
    item {
        // What was in the collection when you opened it comes first; the order then holds still
        // while you toggle, so rows don't jump under your finger
        val opened = remember(c.id, apps) { c.apps.toSet() }
        val ordered = remember(opened, apps) { apps.sortedBy { if (it.component.flattenToString() in opened) 0 else 1 } }
        var query by rememberSaveable(c.id) { mutableStateOf("") }
        val q = query.trim()
        val shown = remember(ordered, q) { if (q.isEmpty()) ordered else ordered.filter { it.label.contains(q, ignoreCase = true) } }
        SettingsGroup("Apps · ${apps.count { it in c }}") {
            SettingsRow(null, leading = { GlyphSphere(Mdi.magnify, on = q.isNotEmpty()) }) {
                SettingsTextField(
                    query, { query = it },
                    placeholder = "Search apps",
                    words = false,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                    modifier = Modifier.weight(1f),
                )
                if (query.isNotEmpty()) {
                    Box(Modifier.clip(androidx.compose.foundation.shape.CircleShape).clickable { query = "" }.padding(Spacing.s4)) {
                        Glyph(Mdi.close, Phone2.vita.mute, Size.icon)
                    }
                }
            }
            if (shown.isEmpty()) {
                SettingsRow(null, divider = true) {
                    BasicText("No apps match \u201c$q\u201d", style = Phone2.type.vita.body.copy(color = Phone2.vita.mute))
                }
            }
            shown.forEach { app ->
                SettingsRow(app.label, divider = true, leading = { Sphere(SphereFace.Icon(app.icon), Size.sphereSmall) }) {
                    Toggle(app in c, { settings.setInCollection(c.id, app, it) })
                }
            }
        }
    }
    item {
        SettingsGroup(null, Modifier.padding(top = Spacing.s14)) {
            SettingsRow("Delete collection", onClick = { settings.deleteCollection(c.id); back() }, leading = { GlyphSphere(Mdi.delete) })
        }
    }
}

/**
 * Settings › Icons (design/specs/icons.md): a live preview of the first five apps, the five
 * styles each with a mini preview, Aero's colour and reflection while Aero is chosen, and the
 * circles' transparency, blur and frost. Every control redraws the preview as it moves.
 */
private fun LazyListScope.wallpapers(settings: LauncherSettings, back: () -> Unit) {
    header("Wallpaper", back = back)
    item {
        val context = LocalContext.current
        val global = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                settings.customWallpaperUri = uri.toString()
            }
        }
        SettingsGroup("Wallpaper") {
            SettingsRow("Default picture", onClick = { global.launch(arrayOf("image/*")) }) {
                Disclosure(if (settings.customWallpaperUri.isEmpty()) "Vita" else "Custom")
            }
            if (settings.customWallpaperUri.isNotEmpty()) {
                SettingsRow("Reset default", divider = true, onClick = { settings.customWallpaperUri = "" }) { Disclosure() }
            }
            SettingsRow("Motion", divider = true) {
                Segmented(WallpaperMotion.entries, settings.wallpaperMotion, { settings.wallpaperMotion = it }, { it.label })
            }
        }
    }
    // Per-category overrides, keyed by a stable id per category — the same keys HomeScreen reads.
    // Collections follow the spaces, in the order the category bar shows them.
    val cats = Category.pages + settings.collections.map { Category.OfCollection(it) }
    cats.forEach { cat ->
        val key = when (cat) {
            Category.All -> "all"
            Category.Unread -> "unread"
            is Category.OfSpace -> "space:${cat.space.name}"
            is Category.OfCollection -> "collection:${cat.id}"
        }
        item {
            val context = LocalContext.current
            val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) {
                    runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    settings.setCategoryWallpaper(key, uri.toString())
                }
            }
            SettingsGroup(cat.label) {
                SettingsRow("Wallpaper", onClick = { pick.launch(arrayOf("image/*")) }) {
                    Disclosure(if (settings.categoryWallpaper(key).isEmpty()) "Default" else "Custom")
                }
                if (settings.categoryWallpaper(key).isNotEmpty()) {
                    SettingsRow("Reset", divider = true, onClick = { settings.setCategoryWallpaper(key, "") }) { Disclosure() }
                }
            }
        }
    }
}

private fun LazyListScope.icons(settings: LauncherSettings, apps: List<LaunchableApp>, back: () -> Unit) {
    header("Icons", back)
    item {
        val context = LocalContext.current
        val accent = systemAccent(context) ?: Phone2.vita.accent
        SettingsGroup("Preview") {
            Row(Modifier.fillMaxWidth().padding(Spacing.s12), horizontalArrangement = Arrangement.Center) {
                val app = apps.firstOrNull()
                if (app == null) {
                    BasicText("No apps to preview", style = Phone2.type.vita.body.copy(color = Phone2.vita.mute))
                } else {
                    Sphere(
                        face = iconFace(app, settings.iconStyle, androidx.compose.ui.graphics.Color(settings.aeroColor), settings.aeroReflection, accent, settings.materialYouIcons, settings.themedColor),
                        size = Size.sphereHero,
                        circle = iconCircle(app, settings.iconStyle, Phone2.vita.rim, settings.circleTransparency, settings.circleBlur, settings.circleFrost),
                    )
                }
            }
        }
    }
    item { IconsPreview(settings, apps) }
    item {
        SettingsGroup("Material You") {
            SettingsRow("Convert all icons") {
                NewBadge()
                Toggle(settings.materialYouIcons, { settings.materialYouIcons = it })
            }
            SettingsRow("Tint", divider = true) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s6),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(if (settings.themedColor == 0) Phone2.vita.track else androidx.compose.ui.graphics.Color.Transparent)
                            .border(
                                if (settings.themedColor == 0) Size.focusRing else Size.rimThin,
                                if (settings.themedColor == 0) Phone2.vita.accent else Phone2.vita.rim,
                                CircleShape,
                            )
                            .clickable { settings.themedColor = 0 }
                            .padding(horizontal = Spacing.s8, vertical = Spacing.s4),
                    ) { BasicText("Auto", style = Phone2.type.vita.body.copy(color = Phone2.vita.mute)) }
                    aeroSwatches.forEach { c ->
                        val on = settings.themedColor == c.toArgb()
                        Box(
                            Modifier
                                .size(Size.sphereSmall - Spacing.s4)
                                .clip(CircleShape)
                                .background(SolidColor(c))
                                .border(if (on) Size.focusRing else Size.rimThin, if (on) Phone2.vita.accent else Phone2.vita.rim, CircleShape)
                                .clickable { settings.themedColor = c.toArgb() },
                        )
                    }
                }
            }
        }
    }
    item {
        SettingsGroup("Icon style") {
            val sample = apps.firstOrNull()
            IconStyle.entries.forEachIndexed { i, s ->
                SettingsRow(
                    s.label,
                    divider = i > 0,
                    leading = sample?.let { app -> { StylePreview(app, s, settings) } },
                    onClick = { settings.iconStyle = s },
                ) {
                    if (settings.iconStyle == s) Glyph(Mdi.checkBold, Phone2.vita.accent, Size.iconSmall)
                }
            }
        }
    }
    if (settings.iconStyle == IconStyle.Aero) {
        item {
            SettingsGroup("Aero") {
                SettingsRow("Icon colour") {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s6)) {
                        aeroSwatches.forEach { c ->
                            val on = androidx.compose.ui.graphics.Color(settings.aeroColor) == c
                            Box(
                                Modifier
                                    .size(Size.sphereSmall - Spacing.s4)
                                    .clip(CircleShape)
                                    .background(SolidColor(c))
                                    .border(if (on) Size.focusRing else Size.rimThin, if (on) Phone2.vita.accent else Phone2.vita.rim, CircleShape)
                                    .clickable { settings.aeroColor = c.toArgb() },
                            )
                        }
                    }
                }
                SettingsRow("Colour hex", divider = true) {
                    var hex by remember(settings.aeroColor) {
                        mutableStateOf("#" + Integer.toHexString(settings.aeroColor and 0xFFFFFF).uppercase().padStart(6, '0'))
                    }
                    SettingsTextField(
                        hex, { v -> hex = v; runCatching { android.graphics.Color.parseColor(v) }.getOrNull()?.let { settings.aeroColor = 0xFF000000.toInt() or it } },
                        placeholder = "#RRGGBB", maxLength = 7, modifier = Modifier.weight(1f),
                        words = false,
                    )
                }
                SettingsRow("Reflection", divider = true) {
                    SettingSlider(settings.aeroReflection, { settings.aeroReflection = it }, Modifier.weight(1f))
                }
            }
        }
    }
    item {
        SettingsGroup("Circles") {
            SettingsRow("Transparency") {
                SettingSlider(settings.circleTransparency, { settings.circleTransparency = it }, Modifier.weight(1f))
            }
            SettingsRow("Blur", divider = true) {
                SettingSlider(settings.circleBlur, { settings.circleBlur = it }, Modifier.weight(1f))
            }
            SettingsRow("Frost", divider = true) {
                SettingSlider(settings.circleFrost, { settings.circleFrost = it }, Modifier.weight(1f))
            }
        }
    }
    item {
        SettingsRow("Reset icons", onClick = {
            settings.materialYouIcons = true
            settings.iconStyle = IconStyle.Regular
            settings.aeroColor = 0xFF2563FF.toInt()
            settings.themedColor = 0
            settings.aeroReflection = 0.7f
            settings.circleTransparency = 1f
            settings.circleBlur = 0f
            settings.circleFrost = 0f
        }) { BasicText("Defaults", style = Phone2.type.vita.body.copy(color = Phone2.vita.mute)) }
    }
}

/** The live preview: real Home bubbles for the first five apps, drawn with the current settings. */
@Composable
private fun IconsPreview(settings: LauncherSettings, apps: List<LaunchableApp>) {
    val context = LocalContext.current
    val fallback = Phone2.vita.accent
    val accent = remember { systemAccent(context) ?: fallback }
    SettingsGroup("Preview") {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(Spacing.s12),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s10),
        ) {
            apps.take(5).forEach { app ->
                Bubble(
                    face = iconFace(app, settings.iconStyle, androidx.compose.ui.graphics.Color(settings.aeroColor), settings.aeroReflection, accent, settings.materialYouIcons, settings.themedColor),
                    circle = iconCircle(app, settings.iconStyle, Phone2.vita.rim, settings.circleTransparency, settings.circleBlur, settings.circleFrost),
                    contentDescription = app.label,
                )
            }
            if (apps.isEmpty()) BasicText("No apps to preview", style = Phone2.type.vita.body.copy(color = Phone2.vita.mute))
        }
    }
}

/** A style's mini preview on a sample app's icon, for the style rows. */
@Composable
private fun StylePreview(app: LaunchableApp, style: IconStyle, settings: LauncherSettings) {
    val context = LocalContext.current
    val fallback = Phone2.vita.accent
    val accent = remember { systemAccent(context) ?: fallback }
    Sphere(
        face = iconFace(app, style, androidx.compose.ui.graphics.Color(settings.aeroColor), settings.aeroReflection, accent, settings.materialYouIcons, settings.themedColor),
        Size.sphereSmall,
        circle = iconCircle(app, style, Phone2.vita.rim, settings.circleTransparency, settings.circleBlur, settings.circleFrost),
    )
}

