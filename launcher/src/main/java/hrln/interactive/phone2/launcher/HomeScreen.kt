package hrln.interactive.phone2.launcher

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.core.view.WindowCompat
import hrln.interactive.phone2.designsystem.GradientPair
import hrln.interactive.phone2.designsystem.VitaColors
import hrln.interactive.phone2.designsystem.components.loopNearness
import hrln.interactive.phone2.designsystem.Haptic
import hrln.interactive.phone2.designsystem.Phone2
import hrln.interactive.phone2.designsystem.rememberHaptics
import hrln.interactive.phone2.designsystem.Size
import hrln.interactive.phone2.designsystem.Spacing
import hrln.interactive.phone2.designsystem.components.CategoryBar
import hrln.interactive.phone2.designsystem.components.CategoryItem
import hrln.interactive.phone2.designsystem.components.LocalFaceRotation
import hrln.interactive.phone2.designsystem.components.NotificationItem
import hrln.interactive.phone2.designsystem.components.NotificationSheet
import hrln.interactive.phone2.designsystem.components.PageDots
import hrln.interactive.phone2.designsystem.components.SphereFace
import hrln.interactive.phone2.designsystem.components.VitaWallpaper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Launcher state that outlives a composition: installed apps, notifications, Home presses. */
class HomeState(val repo: AppRepository, val notifications: LiveNotifications, val settings: LauncherSettings) {
    var apps by mutableStateOf(emptyList<LaunchableApp>())
    val homePresses = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Onboarding is over Home: the first arrival waits until it's gone. */
    var onboardingOpen by mutableStateOf(false)
    val arrival = Arrival()
    val search = SearchMemory()
}

/**
 * The phone2 home (design/specs/home.md): a horizontal pager of categories under the category bar,
 * the reverse notification sheet under a lifting home card on Unread, and pull-down search.
 */
@Composable
fun HomeScreen(state: HomeState) {
    val vita = Phone2.vita
    val motion = Phone2.motion
    val density = LocalDensity.current
    val view = LocalView.current
    val haptics = rememberHaptics()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val settings = state.settings
    // Apps: load once, reload when packages change or the icon style changes
    val iconPx = with(density) { Size.bubble.roundToPx() }
    val iconBg = vita.rim.toArgb()
    LaunchedEffect(settings.iconStyle) {
        suspend fun load() {
            state.apps = emptyList()
            state.apps = state.repo.launchableApps(iconPx, iconBg)
        }
        load()
        state.repo.changes().collect { load() }
    }
    val apps = state.apps
    // The grid's apps: hidden ones left out (search still has them), sorted by any space overrides
    val gridApps = remember(apps, settings.hiddenApps, settings.spaceOverrides, settings.appOrder) {
        settings.ordered(apps.filterNot(settings::isHidden).map { it.copy(space = settings.spaceFor(it)) })
    }
    val appsByPackage = remember(apps) { apps.groupBy { it.packageName } }
    // Only notifications from apps on Home: system and shell ones have no bubble to show them on
    val notices = state.notifications.notices.filter { it.packageName in appsByPackage }

    // ── First arrival (onboarding.md): plays once, after onboarding, when the apps are in
    val arriving = !settings.firstArrivalPlayed
    val arrival = state.arrival
    LaunchedEffect(arriving, state.onboardingOpen, apps.isNotEmpty()) {
        if (!arriving) return@LaunchedEffect
        arrival.clock.snapTo(0f)
        if (state.onboardingOpen || apps.isEmpty()) return@LaunchedEffect
        coroutineScope {
            // A light tick as each row lands, bottom row first
            launch {
                var at = 0f
                repeat(arrival.rows) { n ->
                    val next = ArrivalTiming.landing(n)
                    kotlinx.coroutines.delay((next - at).toLong())
                    at = next
                    haptics.perform(Haptic.Tick)
                }
            }
            arrival.clock.animateTo(ArrivalTiming.END, androidx.compose.animation.core.tween(ArrivalTiming.END.toInt(), easing = androidx.compose.animation.core.LinearEasing))
        }
        settings.firstArrivalPlayed = true
    }
    // ── Tutorial (onboarding.md › Tutorial): swipe up, sideways, pull down to search (when pull
    // to search is on), then "You're all set"
    var tutorialStep by remember { mutableStateOf(0) }
    fun swipedSideways() { if (tutorialStep == 1) tutorialStep = if (settings.pullToSearch) 2 else 3 }
    val tutorial = !arriving && !settings.tutorialDone && !state.onboardingOpen && apps.isNotEmpty()
    LaunchedEffect(settings.tutorialDone) { if (!settings.tutorialDone) tutorialStep = 0 }

    // Categories loop: a long run of pages, starting in the middle on All. Unread is only a page
    // while there's something unread.
    var showUnread by remember { mutableStateOf(false) }
    var hiddenSpaces by remember { mutableStateOf(settings.hiddenSpaces) }
    var collectionPages by remember { mutableStateOf(settings.collections.map(Category::OfCollection)) }
    val pages by remember {
        derivedStateOf {
            (Category.pages + collectionPages).filter { c -> (c != Category.Unread || showUnread) && !(c is Category.OfSpace && c.space in hiddenSpaces) }
        }
    }
    val startPage = remember { (Category.pages.size - 1) * (LOOPS / 2) }
    val pager = rememberPagerState(initialPage = startPage) { pages.size * LOOPS }
    val position: () -> Float = { (pager.currentPage + pager.currentPageOffsetFraction).mod(pages.size.toFloat()) }
    fun pageFor(i: Int): Int {
        val n = pages.size
        val current = pager.currentPage
        val base = current - current.mod(n) + i
        return listOf(base - n, base, base + n).minBy { kotlin.math.abs(it - current) }
    }
    // A tick each time the category under the finger changes. Scrolls the launcher makes itself
    // (a chip tap, Home, the sheet dropping) are [quiet]: a chip tap ticks once on its own.
    var quiet by remember { mutableStateOf(false) }
    val ticked = remember { arrayOf<Category?>(null) }
    suspend fun glideTo(page: Int) {
        quiet = true
        try { pager.animateScrollToPage(page, animationSpec = motion.spring.firm.spec()) } finally {
            quiet = false
            ticked[0] = pages[pager.currentPage.mod(pages.size)]
        }
    }
    LaunchedEffect(pager) {
        snapshotFlow { pages[pager.currentPage.mod(pages.size)] }.collect { c ->
            if (quiet) return@collect
            if (ticked[0] != null && c != ticked[0]) {
                haptics.perform(Haptic.Tick)
                swipedSideways()
            }
            ticked[0] = c
        }
    }
    // Keeps the wallpaper still when adding or removing Unread renumbers the pages
    var scrollBase by remember { mutableFloatStateOf(0f) }
    suspend fun remap(change: () -> Unit) {
        val old = pages
        val cur = pager.currentPage
        val category = old[cur.mod(old.size)]
        val loop = cur / old.size
        quiet = true
        try {
            change()
            val target = loop * pages.size + pages.indexOf(category).coerceAtLeast(0)
            scrollBase += (cur - target).toFloat()
            pager.scrollToPage(target)
        } finally {
            quiet = false
            ticked[0] = category
        }
    }

    // Spaces turned off in Settings fold out of the pager (landing on All if you were on one)
    LaunchedEffect(settings.hiddenSpaces) {
        if (hiddenSpaces != settings.hiddenSpaces) remap { hiddenSpaces = settings.hiddenSpaces }
    }
    // Collections made or deleted (in Settings or from a long-press) add or remove their pages
    LaunchedEffect(settings.collections.map { it.id }) {
        val now = settings.collections.map(Category::OfCollection)
        if (now != collectionPages) remap { collectionPages = now }
    }

    // ── Reverse sheet: lifts with the pager's distance to Unread. When all is read it drops, the
    // pager slides back to All, and the Unread chip folds away.
    val hasUnread = notices.isNotEmpty() && settings.unreadPage
    val sheetShown = remember { Animatable(0f) }
    LaunchedEffect(hasUnread) {
        if (hasUnread) {
            if (!showUnread) remap { showUnread = true }
            sheetShown.animateTo(1f, motion.spring.firm.spec())
        } else {
            // Drop the sheet and slide back to All together, so the emptied page isn't left showing
            coroutineScope {
                launch { sheetShown.animateTo(0f, motion.spring.firm.spec()) }
                if (showUnread && pages[pager.currentPage.mod(pages.size)] == Category.Unread) {
                    glideTo(pageFor(0))
                }
            }
            if (showUnread) remap { showUnread = false }
        }
    }
    var sheetRows by remember { mutableFloatStateOf(Size.sheetRowsVisible) }
    if (hasUnread) sheetRows = min(notices.size.toFloat(), Size.sheetRowsVisible)
    val sheetHeight = Spacing.s8 + Size.notificationRow * sheetRows + navBottom + Spacing.s4
    val sheetPx = with(density) { sheetHeight.toPx() }
    val radiusPx = with(density) { Size.screenRadius.toPx() }
    val lift: () -> Float = {
        val i = pages.indexOf(Category.Unread)
        if (i < 0) 0f else loopNearness(position(), i, pages.size) * sheetShown.value
    }

    // White nav handle over the black sheet, dark over the wallpaper
    LaunchedEffect(view) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        snapshotFlow { lift() > 0.5f }.collect { overSheet ->
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !overSheet
        }
    }

    // ── Pull to search: a downward drag the pages don't use pulls the island in; release opens it
    val thresholdPx = with(density) { Size.pullThreshold.toPx() }
    var pullPx by remember { mutableFloatStateOf(0f) }
    val opened = remember { Animatable(0f) }
    var searchOpen by remember { mutableStateOf(false) }
    var startedAtTop by remember { mutableStateOf(false) }
    val topEdgePx = with(density) { Spacing.s16.toPx() }
    val searchProgress: () -> Float = { max(opened.value, (pullPx / thresholdPx).coerceIn(0f, 1f)) }
    // Pull to search: a threshold haptic as the pull passes 88 and a softer one if it goes back
    var pastThreshold by remember { mutableStateOf(false) }
    fun trackPull() {
        val past = pullPx >= thresholdPx
        if (past != pastThreshold) {
            pastThreshold = past
            haptics.perform(if (past) Haptic.Threshold else Haptic.ThresholdRelease)
        }
    }
    fun openSearch() {
        if (!pastThreshold) haptics.perform(Haptic.Threshold) // a fast fling opens it short of 88
        pastThreshold = false
        searchOpen = true
        if (tutorialStep == 2) tutorialStep = 3
        scope.launch {
            opened.snapTo((pullPx / thresholdPx).coerceIn(0f, 1f))
            pullPx = 0f
            opened.animateTo(1f, motion.spring.firm.spec())
        }
    }
    fun closeSearch() {
        scope.launch {
            searchOpen = false
            opened.animateTo(0f, motion.spring.firm.spec())
        }
    }
    val pullConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pullPx > 0f && available.y < 0f && source == NestedScrollSource.UserInput) {
                    val used = max(available.y, -pullPx)
                    pullPx += used
                    trackPull()
                    return Offset(0f, used)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0f && source == NestedScrollSource.UserInput && !searchOpen &&
                    (settings.pullToSearch || (settings.searchFromTop && startedAtTop))) {
                    pullPx += available.y * 0.5f // rubber band
                    trackPull()
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pullPx <= 0f) return Velocity.Zero
                if (pullPx >= thresholdPx || available.y > 2400f) {
                    openSearch()
                } else {
                    pastThreshold = false
                    val from = pullPx
                    androidx.compose.animation.core.animate(from, 0f, animationSpec = motion.spring.firm.spec()) { v, _ -> pullPx = v }
                }
                return available
            }
        }
    }
    // ── Add to collection: the long-press orbit's Collections action opens this picker
    var picking by remember { mutableStateOf<LaunchableApp?>(null) }
    // ── Notification history: the long-press orbit's Notifications action
    var historyOf by remember { mutableStateOf<LaunchableApp?>(null) }
    fun openCollectionSettings(id: String?) {
        view.context.startActivity(android.content.Intent(view.context, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_COLLECTION, id))
    }
    fun onJump(i: Int) {
        haptics.perform(Haptic.Tick)
        scope.launch { glideTo(pageFor(i)) }
    }
    var barDragPages by remember { mutableFloatStateOf(0f) }

    // ── App space (Orbit): tapping a bubble with shortcuts opens its orbit instead of the app
    var space by remember { mutableStateOf<OpenSpace?>(null) }
    var spaceOpen by remember { mutableStateOf(false) }
    val orbitIconPx = with(density) { Size.orbitSphere.roundToPx() }
    val actionBrush = vita.badge.brush

    // ── Pool (pool.md): pinch in and the bubbles on screen become balls on a pool table
    var pool by remember { mutableStateOf<PoolSession?>(null) }
    var pinch by remember { mutableFloatStateOf(1f) }
    val placed = remember { HashMap<Any, Pair<LaunchableApp, LayoutCoordinates>>() }
    // The rack's centre (root px): the middle of the bubbles on screen when a pinch starts
    var rackAt by remember { mutableStateOf<Offset?>(null) }
    // Only bubbles on screen join the rack; the pages either side stay where they are
    var rackArea by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    // 0 on Home → 1 on the table: follows the pinch, holds at 1 in the game, runs back down on the way out
    val stage: () -> Float = {
        val game = pool
        when {
            game == null -> ((1f - pinch) / (1f - Size.poolPinch)).coerceIn(0f, 1f)
            game.leaving -> game.shown.value
            else -> 1f
        }
    }
    val tableBehind by remember { derivedStateOf { stage() > 0f } }
    /** The bubbles on screen: app and home centre, top to bottom. */
    fun screenArea(): androidx.compose.ui.geometry.Rect = with(density) {
        androidx.compose.ui.geometry.Rect(0f, (statusTop + Spacing.s6 + Size.categoryBar).toPx(), view.width.toFloat(), view.height - navBottom.toPx())
    }
    fun onScreen(): List<Pair<LaunchableApp, Offset>> {
        val area = screenArea()
        return placed.values.mapNotNull { (app, at) ->
            if (!at.isAttached) return@mapNotNull null
            val c = at.localToRoot(Offset(at.size.width / 2f, at.size.height / 2f))
            if (!area.contains(c)) null else app to c
        }.distinctBy { it.first.key }.sortedWith(compareBy({ it.second.y }, { it.second.x }))
    }
    fun startRack() {
        rackArea = screenArea()
        val homes = onScreen().map { it.second }
        rackAt = if (homes.isEmpty()) null else Offset((homes.minOf { it.x } + homes.maxOf { it.x }) / 2, (homes.minOf { it.y } + homes.maxOf { it.y }) / 2)
    }
    // ── Drag to reorder (home.md): hold a bubble still and it's picked up; it rides the finger
    // until dropped on another bubble (new order) or a corner dock slot (pinned there). The
    // finger's position is read while drawing (Honeycomb.kt), so dragging redraws layers only.
    var dragApp by remember { mutableStateOf<LaunchableApp?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var dragTargetKey by remember { mutableStateOf<String?>(null) }
    var dragCorner by remember { mutableStateOf<DockCorner?>(null) }
    // The corner dock slots' bounds (root px), reported by CornerDockSlot for drop hit-testing
    val dockRects = remember { HashMap<DockCorner, androidx.compose.ui.geometry.Rect>() }
    val dockPadPx = with(density) { Spacing.s12.toPx() }
    fun dockAt(p: Offset): DockCorner? = DockCorner.entries.firstOrNull { side ->
        val r = dockRects[side]
        r != null && p.x >= r.left - dockPadPx && p.x <= r.right + dockPadPx && p.y >= r.top - dockPadPx && p.y <= r.bottom + dockPadPx
    }
    /** The bubble's bounds in root px, for the orbit's reveal; null when it isn't on screen. */
    fun boundsOf(app: LaunchableApp): android.graphics.Rect? {
        val r = placed.values.firstOrNull { it.first.key == app.key }?.second?.boundsInRoot() ?: return null
        return android.graphics.Rect(r.left.roundToInt(), r.top.roundToInt(), r.right.roundToInt(), r.bottom.roundToInt())
    }
    val canPinch by rememberUpdatedState(
        !searchOpen && !spaceOpen && picking == null && historyOf == null && pool == null &&
            dragApp == null && (!tutorial || tutorialStep == 3) && !arriving && pullPx == 0f,
    )
    /** A reorder drag may be picked up on the same free screen a pinch may start on. */
    val canDrag by rememberUpdatedState(canPinch)
    fun enterPool() {
        val bubbles = onScreen()
        val c = rackAt ?: Offset.Zero
        // They're already ball-sized and racked where the balls start: the rest of the table fades in
        val session = PoolSession(
            bubbles.map { it.first },
            bubbles.map { it.second },
            bubbles.map { c + (it.second - c) * PoolRackPack },
            Size.poolZoom,
        )
        pool = session
        pinch = 1f
        if (tutorialStep == 3) tutorialStep = 4 // the tutorial's last step: "You're all set" over the table
        scope.launch { session.shown.animateTo(1f, motion.tween(motion.duration.long, motion.easing.emphasized)) }
    }
    fun leavePool() {
        val session = pool ?: return
        if (session.leaving) return
        session.leaving = true
        session.anchorScale = 1f
        scope.launch {
            session.shown.animateTo(0f, motion.tween(motion.duration.long, motion.easing.standard))
            if (pool === session) pool = null
        }
    }
    BackHandler(enabled = pool != null) { leavePool() }

    BackHandler(enabled = searchOpen) { closeSearch() }
    BackHandler(enabled = !searchOpen && spaceOpen) { spaceOpen = false }
    BackHandler(enabled = picking != null) { picking = null }
    BackHandler(enabled = historyOf != null) { historyOf = null }
    LaunchedEffect(pager) { snapshotFlow { pager.isScrollInProgress }.collect { if (it) spaceOpen = false } }

    // Home pressed while home: close the orbit or search, else go back to All
    LaunchedEffect(Unit) {
        state.homePresses.collect {
            if (pool != null) leavePool()
            else if (spaceOpen) spaceOpen = false
            else if (searchOpen) closeSearch()
            else if (settings.startOn == StartOn.All && pager.currentPage.mod(pages.size) != 0) glideTo(pageFor(0))
        }
    }

    fun open(app: LaunchableApp, bounds: android.graphics.Rect?) {
        state.notifications.markAppRead(app.packageName)
        state.repo.launch(app, view, bounds)
    }
    fun tap(app: LaunchableApp, bounds: android.graphics.Rect?) {
        if (spaceOpen && space?.app?.key == app.key) {
            spaceOpen = false
            open(app, bounds)
            return
        }
        if (settings.tapOpens == TapOpens.App) {
            open(app, bounds)
            return
        }
        scope.launch {
            val shortcuts = state.repo.shortcuts(app, orbitIconPx, iconBg)
            if (shortcuts.isEmpty()) open(app, bounds)
            else {
                haptics.perform(Haptic.Focus)
                space = OpenSpace(app, bounds, shortcuts)
                spaceOpen = true
            }
        }
    }
    fun longPress(app: LaunchableApp, bounds: android.graphics.Rect?) {
        haptics.perform(Haptic.LongPress)
        space = OpenSpace(app, bounds, state.repo.systemActions(app, actionBrush, onCollections = { picking = app }, onNotifications = { historyOf = app }))
        spaceOpen = true
    }
    // The themed style's tint: the system's Material You accent, or the token's when there is none
    var gridDots by remember { mutableStateOf(GridDots()) }
    val accent = remember { systemAccent(view.context) ?: vita.accent }
    // Search priority: count how many times each package was launched
    val launchCounts = remember { mutableStateMapOf<String, Int>() }
    val host = remember(state, actionBrush, settings.iconStyle, settings.aeroColor, settings.aeroReflection, settings.circleTransparency, settings.circleBlur, settings.circleFrost, settings.materialYouIcons, accent) {
        BubbleHost(
            badge = { if (settings.badges) state.notifications.countFor(it.packageName) else 0 },
            onOpen = { app, bounds ->
                launchCounts[app.packageName] = (launchCounts[app.packageName] ?: 0) + 1
                tap(app, bounds)
            },
            // With drag-to-reorder on, the bubble's long press belongs to the drag gesture;
            // letting go without moving opens the orbit from there instead (HomeScreen's handler)
            onLongPress = { app, bounds -> if (!settings.dragReorder) longPress(app, bounds) },
            orbitKey = { space?.app?.key },
            onVerticalPage = { if (tutorialStep == 0) tutorialStep = 1 },
            shrink = { lerp(1f, Size.poolZoom, stage()) },
            pull = { home ->
                val c = rackAt
                if (c == null || !rackArea.contains(home)) Offset.Zero else (c - home) * ((1f - PoolRackPack) * stage())
            },
            chrome = { 1f - stage() },
            face = { app -> iconFace(app, settings.iconStyle, Color(settings.aeroColor), settings.aeroReflection, accent, settings.materialYouIcons) },
            circle = { app -> iconCircle(app, settings.iconStyle, vita.rim, settings.circleTransparency, settings.circleBlur, settings.circleFrost) },
            onPlaced = { slot, app, at -> if (at == null) placed.remove(slot) else placed[slot] = app to at },
            dragKey = { dragApp?.key },
            dragFinger = { dragPos },
            dropKey = { dragTargetKey },
        )
    }

    // Landscape: the activity stays portrait, so every icon face under Home turns a quarter turn
    // with the device while the grid, bar and page dots keep their exact spots
    // One shared spring drives every face, so the 84 bubbles rotate in lockstep instead of each
    // running its own animation and starting on a different frame.
    val deviceTurn = rememberDeviceTurn()
    val turnTarget = if (settings.rotationEnabled) deviceTurn else 0f
    // The angle goes to the faces as a state and is read while drawing (Bubble.kt), so the spring's
    // frames redraw each face's layer instead of recomposing Home and every bubble on it per frame.
    val turn = animateFloatAsState(turnTarget, motion.spring.firm.spec(), label = "icon turn")
    androidx.compose.runtime.CompositionLocalProvider(LocalFaceRotation provides turn) {
    Box(Modifier.fillMaxSize().background(vita.sheet)) {
        // The notifications live on black under the card
        if (sheetShown.value > 0f) {
            NotificationSheet(
                items = notices.mapNotNull { n ->
                    val app = appsByPackage[n.packageName]?.firstOrNull() ?: return@mapNotNull null
                    NotificationItem(n.id, SphereFace.Icon(app.icon), n.sender, n.message, ago(n.postedAt))
                },
                onOpen = { item ->
                    val n = notices.firstOrNull { it.id == item.key } ?: return@NotificationSheet
                    state.notifications.markRead(n.id)
                    if (!state.notifications.openNotification(view.context, n.id)) appsByPackage[n.packageName]?.firstOrNull()?.let { state.repo.launch(it) }
                },
                contentPadding = PaddingValues(top = Spacing.s8, bottom = navBottom),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(sheetHeight)
                    .graphicsLayer {
                        val l = lift()
                        translationY = (1f - l) * sheetPx * 0.3f
                        alpha = l
                    },
            )
        }

        // The home card: full screen, cut from the bottom (radius 44) as the sheet lifts. A pinch in
        // shrinks the bubbles in place with the fingers; let go past size/poolPinch and the table fades in.
        val pinchSlop = with(density) { Spacing.s16.toPx() }
        Box(
            Modifier
                .fillMaxSize()
                // Before the pinch: the clip also bounds touches, so the lifted sheet below gets its taps
                .graphicsLayer {
                    val l = lift()
                    // Home stays put: the table fades in behind the bubbles and covers it (PoolTableArt)
                    shape = CardShape(l * sheetPx, radiusPx * (l * 3f).coerceAtMost(1f))
                    clip = true
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var pinching = false
                        var start = 0f
                        var past = false
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            val down = e.changes.filter { it.pressed }
                            if (down.isEmpty()) break
                            if (down.size >= 2) {
                                val span = (down[0].position - down[1].position).getDistance()
                                if (!pinching && canPinch) {
                                    // Only fingers moving together: spreading them does nothing
                                    if (start == 0f) start = span
                                    else if (start - span > pinchSlop) { pinching = true; start = span; startRack() }
                                }
                                if (pinching) {
                                    pinch = (span / start).coerceIn(PINCH_FLOOR, 1f)
                                    val now = pinch < Size.poolPinch
                                    if (now != past) {
                                        past = now
                                        haptics.perform(if (now) Haptic.Threshold else Haptic.ThresholdRelease)
                                    }
                                }
                            }
                            if (pinching) e.changes.forEach { it.consume() }
                        }
                        if (pinching) {
                            if (pinch < Size.poolPinch) enterPool()
                            else scope.launch {
                                androidx.compose.animation.core.animate(pinch, 1f, animationSpec = motion.spring.firm.spec()) { v, _ -> pinch = v }
                            }
                        }
                    }
                }
                // Edge gesture, empty-wallpaper long press, drag reorder and swipe-to-app.
                // Recognition never consumes, so the pager and bubbles keep their own gestures —
                // except once a reorder drag picks a bubble up: from there on its events are
                // consumed in the Initial pass, so the grid stays put under the finger.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        startedAtTop = down.position.y <= topEdgePx
                        val id = down.id
                        val slopPx = with(density) { Spacing.s8.toPx() }
                        var moved = false
                        var last = down.position
                        // held == null: the finger held still for the whole long-press time.
                        // held == true: it moved or lifted before that.
                        val held = withTimeoutOrNull(LONG_PRESS_MS) {
                            while (true) {
                                val e = awaitPointerEvent(PointerEventPass.Final)
                                val c = e.changes.firstOrNull { it.id == id } ?: break
                                if (!c.pressed) break
                                last = c.position
                                if ((c.position - down.position).getDistance() > slopPx) {
                                    moved = true
                                    break
                                }
                            }
                            true
                        }
                        val at: (Offset) -> LaunchableApp? = { p ->
                            placed.values.firstOrNull { it.second.isAttached && it.second.boundsInRoot().contains(p) }?.first
                        }
                        // No bubble under the finger means the press landed on the wallpaper.
                        val from = at(down.position)
                        val target = at(last)
                        if (settings.dragReorder && held == null && from != null && canDrag) {
                            // The bubble is picked up: it rides the finger until it's dropped.
                            dragApp = from
                            dragPos = last
                            haptics.perform(Haptic.Threshold)
                            var dragged = false
                            var over: LaunchableApp? = null
                            var corner: DockCorner? = null
                            while (true) {
                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                val c = e.changes.firstOrNull { it.id == id } ?: break
                                if (!c.pressed) break
                                e.changes.forEach { it.consume() }
                                last = c.position
                                dragPos = last
                                if ((last - down.position).getDistance() > slopPx) dragged = true
                                corner = dockAt(last)
                                over = if (corner == null) at(last)?.takeIf { it.key != from.key } else null
                                dragTargetKey = over?.key
                                dragCorner = corner
                            }
                            val onto = over
                            val pinned = corner
                            dragApp = null
                            dragTargetKey = null
                            dragCorner = null
                            dragPos = Offset.Zero
                            when {
                                pinned != null -> {
                                    if (pinned == DockCorner.Left) settings.cornerLeftApp = from.packageName
                                    else settings.cornerRightApp = from.packageName
                                    haptics.perform(Haptic.Confirm)
                                }
                                dragged && onto != null -> {
                                    settings.moveApp(state.apps, from, onto)
                                    haptics.perform(Haptic.Confirm)
                                }
                                // Letting go without moving is a plain long press: open the orbit
                                !dragged -> longPress(from, boundsOf(from))
                                // Dropped on empty space: the bubble snaps back to its slot
                            }
                        } else when {
                            held == null && from == null && settings.wallpaperLongPress ->
                                view.context.startActivity(Intent(view.context, SettingsActivity::class.java))
                            settings.swipeToAction && held == true && moved && from != null && target != null && from.key != target.key &&
                                kotlin.math.abs(last.x - down.position.x) > kotlin.math.abs(last.y - down.position.y) * 2f -> {
                                scope.launch {
                                    // Quick actions never get themed; the orbit shows the app's own icon.
                                    val shortcuts = state.repo.shortcuts(target, orbitIconPx, iconBg)
                                    if (shortcuts.isEmpty()) open(target, null) else shortcuts.first().open(null)
                                }
                                haptics.perform(Haptic.Confirm)
                            }
                        }
                    }
                }
        ) {
            val cat = pages.getOrNull(pager.currentPage.mod(pages.size))
            val catKey = when (cat) {
                Category.All -> "all"
                Category.Unread -> "unread"
                is Category.OfSpace -> "space:${cat.space.name}"
                is Category.OfCollection -> "collection:${cat.id}"
                else -> null
            }
            val uri = if (catKey != null) settings.categoryWallpaper(catKey).ifEmpty { settings.customWallpaperUri } else settings.customWallpaperUri
            PagerWallpaper(
                pages = pages,
                position = position,
                motion = settings.wallpaperMotion,
                custom = rememberCustomWallpaper(uri),
                scroll = { pager.currentPage + pager.currentPageOffsetFraction - startPage + scrollBase },
            )
            // Pool: the table fades in over the wallpaper, under the bubbles, as the pinch closes
            if (tableBehind) PoolTableArt(stage)
            // The pages run under the category bar (and blur as they go under it: edgeBlur)
            val header = statusTop + Spacing.s6 + Size.categoryBar
            HorizontalPager(
                state = pager,
                beyondViewportPageCount = 1,
                flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = motion.spring.firm.spec()),
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(pullConnection)
                    .graphicsLayer { translationY = pullPx * 0.6f },
            ) { page ->
                androidx.compose.runtime.CompositionLocalProvider(LocalArrival provides if (arriving) arrival else null) {
                when (val c = pages[page.mod(pages.size)]) {
                    Category.All -> AllPage(gridApps, host, header, navBottom) { gridDots = it }
                    Category.Unread -> UnreadPage(
                        apps = notices.map { it.packageName }.distinct().mapNotNull { appsByPackage[it]?.firstOrNull() },
                        unread = notices.size,
                        host = host,
                        header = header,
                        reserved = sheetHeight,
                        onMarkAllRead = { haptics.perform(Haptic.Confirm); state.notifications.markAllRead() },
                        onDots = { gridDots = it },
                    )
                    is Category.OfSpace -> SpacePage(c.space, gridApps.filter { it.space == c.space }, host, header, navBottom) { gridDots = it }
                    is Category.OfCollection -> CollectionPage(
                        settings.collection(c.id), gridApps, host, header, navBottom, { openCollectionSettings(c.id) }
                    ) { gridDots = it }
                }
                }
            }
            // ── Corner dock: quick-launch spheres pinned to the bottom corners, on every
            // category page. Drag a bubble onto a slot (with *Drag to reorder* on) to pin it
            // there; tap launches, long-press takes it out. They fade with the pool table.
            val dockLeft = settings.cornerLeftApp.takeIf { it.isNotEmpty() }?.let { appsByPackage[it]?.firstOrNull() }
            val dockRight = settings.cornerRightApp.takeIf { it.isNotEmpty() }?.let { appsByPackage[it]?.firstOrNull() }
            CornerDockSlot(
                app = dockLeft,
                host = host,
                dragging = dragApp != null,
                hovered = dragCorner == DockCorner.Left,
                onPlaced = { dockRects[DockCorner.Left] = it },
                onLaunch = { app, bounds ->
                    launchCounts[app.packageName] = (launchCounts[app.packageName] ?: 0) + 1
                    open(app, bounds)
                },
                onRemove = { settings.cornerLeftApp = ""; haptics.perform(Haptic.Confirm) },
                modifier = Modifier.align(Alignment.BottomStart).padding(start = Spacing.s12, bottom = navBottom + Spacing.s4).graphicsLayer { alpha = host.chrome() },
            )
            CornerDockSlot(
                app = dockRight,
                host = host,
                dragging = dragApp != null,
                hovered = dragCorner == DockCorner.Right,
                onPlaced = { dockRects[DockCorner.Right] = it },
                onLaunch = { app, bounds ->
                    launchCounts[app.packageName] = (launchCounts[app.packageName] ?: 0) + 1
                    open(app, bounds)
                },
                onRemove = { settings.cornerRightApp = ""; haptics.perform(Haptic.Confirm) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = Spacing.s12, bottom = navBottom + Spacing.s4).graphicsLayer { alpha = host.chrome() },
            )
            // Dots live outside the category pager, so they stay in place when its pages slide.
            // The pager's fractional position is read inside DotsColumn, so a swipe only redraws
            // the dots instead of recomposing the whole home every frame.
            DotsColumn(
                gridDots,
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(top = header)
                    .padding(end = Spacing.s6 + Size.rimThin)
                    .graphicsLayer {
                        val k = gridDots.entrance() * host.chrome()
                        alpha = k; scaleY = k; transformOrigin = TransformOrigin(0.5f, 0f)
                    },
            )
            // The category bar slides up and away as the table comes in
            val barHide = with(density) { (statusTop + Spacing.s6 + Size.categoryBar).toPx() }
            Column(Modifier.fillMaxWidth().graphicsLayer { val k = stage(); translationY = -barHide * k; alpha = 1f - k }) {
                Spacer(Modifier.height(statusTop + Spacing.s6))
                CategoryBar(
                    items = Category.withCollections(settings.collections).map {
                        CategoryItem(it.label, it.icon, if (it == Category.Unread) notices.size else null, visible = it in pages)
                    },
                    position = { position() + barDragPages },
                    onSelect = { i ->
                        if (pageFor(i) != pager.currentPage) {
                            haptics.perform(Haptic.Tick)
                            swipedSideways()
                        }
                        scope.launch { glideTo(pageFor(i)) }
                    },
                    // First arrival: the chips pop in one by one after the bubbles land
                    modifier = Modifier.pointerInput(settings.topBarSwipe, pages.size) {
                        if (!settings.topBarSwipe) return@pointerInput
                        val stepPx = with(density) { (Spacing.s32 * 2).toPx() }
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            var dx = 0f
                            while (true) {
                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                dx = c.position.x - down.position.x
                                barDragPages = dx / stepPx
                                }
                                val steps = barDragPages.toInt()
                                if (steps != 0) {
                                val current = position().roundToInt().mod(pages.size.coerceAtLeast(1))
                                onJump((current + steps).mod(pages.size.coerceAtLeast(1)))
                                }
                                barDragPages = 0f
                        }
                    },
                    entrance = if (arriving) { i -> pop(arrival.clock.value - ArrivalTiming.CHIPS - i * ArrivalTiming.CHIP) } else null,
                )
            }
        }

        space?.let { s ->
            OrbitSpace(
                space = s,
                open = spaceOpen,
                badge = if (settings.badges) state.notifications.countFor(s.app.packageName) else 0,
                top = statusTop + Spacing.s6 + Size.categoryBar,
                bottom = navBottom,
                onOpenApp = { r -> spaceOpen = false; open(s.app, r) },
                onShortcut = { sc, r ->
                    spaceOpen = false
                    state.notifications.markAppRead(s.app.packageName)
                    sc.open(r)
                },
                onClose = { spaceOpen = false },
                onClosed = { if (!spaceOpen) space = null },
            )
        }

        CollectionPicker(
            app = picking,
            settings = settings,
            onClose = { picking = null },
        )

        NotificationHistory(
            app = historyOf,
            notifications = state.notifications,
            onOpen = { app, n ->
                historyOf = null
                state.notifications.markRead(n.id)
                if (!state.notifications.openNotification(view.context, n.id)) open(app, null)
            },
            onSettings = { app -> historyOf = null; state.repo.notificationSettings(app) },
            onClose = { historyOf = null },
        )

        SearchOverlay(
            memory = state.search,
            startMode = settings.searchMode,
            open = searchOpen,
            progress = searchProgress,
            apps = apps.sortedByDescending { launchCounts[it.packageName] ?: 0 },
            repo = state.repo,
            onClose = ::closeSearch,
            onLaunch = { app -> closeSearch(); open(app, null) },
        )

        pool?.let { androidx.compose.runtime.key(it) { PoolTable(it, onLeave = ::leavePool) } }

        // Over everything, search included: the last step opens search and its toast shows over it
        if (tutorial) {
            TutorialOverlay(
                step = tutorialStep,
                barTop = statusTop + Spacing.s6,
                navBottom = navBottom,
                onSkip = { settings.tutorialDone = true },
                onToastDone = { settings.tutorialDone = true },
                paused = searchOpen && tutorialStep == 3,
                fade = { if (tutorialStep == 3) stage() else 0f },
            )
        }
    }
    }
}

/** How far the pinch reading can drop (the bubbles stop shrinking at size/poolPinch). */
private const val PINCH_FLOOR = 0.5f
private const val LONG_PRESS_MS = 500L

/** Pages in the looping category pager (a long run that starts in the middle). */
private const val LOOPS = 1000

/**
 * The PS3-style wallpaper: its hue moves between each category's `vita/wallpaper…` gradient as you
 * swipe ([position], looping), and the waves and bokeh move with [scroll] (pages from the start).
 */
@Composable
private fun PagerWallpaper(pages: List<Category>, position: () -> Float, motion: WallpaperMotion, scroll: () -> Float, custom: ImageBitmap?) {
    val custom = custom
    if (custom != null) {
        // A picked photo has no wave, but still tracks page swipes unless held Still. Scaled a
        // little so the parallax shift never reveals an edge.
        Image(
            custom, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                if (motion != WallpaperMotion.Still) {
                    // Parallax off the fractional page offset only, so a looping pager can't drag it off.
                    translationX = -(scroll() % 1f) * size.width * 0.008f
                    scaleX = 1.2f
                    scaleY = 1.2f
                }
            },
        )
        return
    }
    val vita = Phone2.vita
    val gradients = remember(vita, pages) { pages.map { it.wallpaper(vita) } }
    val still = motion == WallpaperMotion.Still
    VitaWallpaper(
        colors = {
            val p = position()
            val i = p.toInt() % gradients.size
            val f = p - p.toInt()
            val a = gradients[i]
            val b = gradients[(i + 1) % gradients.size]
            GradientPair(lerp(a.start, b.start, f), lerp(a.end, b.end, f))
        },
        scroll = if (still) ({ 0f }) else scroll,
        moving = motion == WallpaperMotion.Drift,
        modifier = Modifier.fillMaxSize(),
    )
}

private fun Category.wallpaper(v: VitaColors): GradientPair = when (this) {
    Category.All -> v.wallpaper
    Category.Unread -> v.wallpaperUnread
    // A collection borrows a space's colours, the same one every time
    is Category.OfCollection -> listOf(v.wallpaperTalk, v.wallpaperListen, v.wallpaperGo, v.wallpaperWork, v.wallpaperPlay)[abs(id.hashCode()) % 5]
    is Category.OfSpace -> when (space) {
        Space.Talk -> v.wallpaperTalk
        Space.Listen -> v.wallpaperListen
        Space.Go -> v.wallpaperGo
        Space.Work -> v.wallpaperWork
        Space.Play -> v.wallpaperPlay
    }
}

/** The home card's outline: the screen, shortened by [cutPx], with rounded bottom corners. */
private class CardShape(private val cutPx: Float, private val radiusPx: Float) : Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = CornerRadius(radiusPx)
        return Outline.Rounded(
            RoundRect(0f, 0f, size.width, size.height - cutPx, CornerRadius.Zero, CornerRadius.Zero, r, r),
        )
    }
}

/** The page dots in their own composition scope, so the pager's fractional position only
 * invalidates the dots instead of the whole home around them. */
@Composable
private fun DotsColumn(dots: GridDots, modifier: Modifier) {
    PageDots(
        count = dots.count,
        position = dots.position(),
        modifier = modifier,
        searchHint = true,
    )
}
