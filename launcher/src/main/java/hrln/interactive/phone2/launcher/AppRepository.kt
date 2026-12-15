package hrln.interactive.phone2.launcher

import android.app.ActivityOptions
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.provider.Settings
import android.view.View
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import hrln.interactive.phone2.designsystem.Vita
import hrln.interactive.phone2.designsystem.components.Mdi
import hrln.interactive.phone2.designsystem.components.SphereFace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** An installed app with a launcher icon. */
data class LaunchableApp(
    val label: String,
    val component: ComponentName,
    val user: UserHandle,
    val icon: ImageBitmap,
    val space: Space?,
    /** Installed in the last [NEW_FOR_MS] and not opened since this launcher started. */
    val isNew: Boolean,
) {
    val key: String = component.flattenToString() + "#" + user.hashCode()
    val packageName: String get() = component.packageName
}

/** An app shortcut (long-press actions) shown as a chip on the search top hit. */
data class AppAction(val label: String, val run: () -> Unit)

/**
 * Something in the app space's orbit: one of the app's shortcuts, or a system action from the
 * long-press. [face] is null for a shortcut without an icon (the orbit uses the app's).
 * [open] takes the sphere's bounds.
 */
data class AppShortcut(val id: String, val label: String, val face: SphereFace?, val open: (Rect?) -> Unit)

private const val PLAY_STORE = "com.android.vending"
private const val NEW_FOR_MS = 3L * 24 * 60 * 60 * 1000

class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val home = ComponentName(context, MainActivity::class.java)

    /** This launcher's own entries (Launcher settings). */
    fun isOwn(app: LaunchableApp) = app.packageName == context.packageName

    /** Every launchable activity for this user, sorted by label, with its sphere icon rendered at [iconPx]. */
    suspend fun launchableApps(iconPx: Int, iconBackground: Int, iconStyle: IconStyle = IconStyle.Default): List<LaunchableApp> = withContext(Dispatchers.Default) {
        val now = System.currentTimeMillis()
        launcherApps.getActivityList(null, Process.myUserHandle())
            // Home itself isn't an app on Home; Launcher settings is
            .filter { it.componentName != home }
            .map { info ->
                val pkg = info.componentName.packageName
                LaunchableApp(
                    label = info.label.toString(),
                    component = info.componentName,
                    user = info.user,
                    icon = info.sphereIcon(iconPx, iconBackground, iconStyle),
                    space = Spaces.classify(pkg, info.applicationInfo.category),
                    isNew = now - info.firstInstallTime < NEW_FOR_MS && !info.isSystemApp() && pkg != context.packageName,
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    /** Emits whenever an app is installed, removed or changed. */
    fun changes(): Flow<Unit> = callbackFlow {
        val cb = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) { trySend(Unit) }
            override fun onPackageAdded(packageName: String, user: UserHandle) { trySend(Unit) }
            override fun onPackageChanged(packageName: String, user: UserHandle) { trySend(Unit) }
            override fun onPackagesAvailable(p: Array<out String>, user: UserHandle, replacing: Boolean) { trySend(Unit) }
            override fun onPackagesUnavailable(p: Array<out String>, user: UserHandle, replacing: Boolean) { trySend(Unit) }
        }
        launcherApps.registerCallback(cb, Handler(Looper.getMainLooper()))
        awaitClose { launcherApps.unregisterCallback(cb) }
    }.conflate()

    /** Opens [app], revealing it from [bounds] (the bubble, in [view]'s window coordinates) when given. */
    fun launch(app: LaunchableApp, view: View? = null, bounds: Rect? = null) {
        val opts: Bundle? = if (view != null && bounds != null) {
            ActivityOptions.makeClipRevealAnimation(view, bounds.left, bounds.top, bounds.width(), bounds.height()).toBundle()
        } else null
        runCatching { launcherApps.startMainActivity(app.component, app.user, bounds, opts) }
    }

    /** The app's shortcuts in its own order, when this launcher is the default home app (otherwise none). */
    private fun shortcutInfos(app: LaunchableApp): List<ShortcutInfo> = runCatching {
        if (!launcherApps.hasShortcutHostPermission()) return@runCatching emptyList<ShortcutInfo>()
        val q = LauncherApps.ShortcutQuery()
            .setPackage(app.packageName)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
        launcherApps.getShortcuts(q, app.user).orEmpty()
            .filter { it.isEnabled }
            // Manifest shortcuts first, then dynamic, each by the app's rank
            .sortedWith(compareBy({ if (it.isDeclaredInManifest) 0 else 1 }, { it.rank }))
    }.getOrDefault(emptyList())

    /** Up to [max] shortcuts with icons rendered as spheres, for the orbit. Empty when there are none. */
    suspend fun shortcuts(app: LaunchableApp, iconPx: Int, iconBackground: Int, max: Int = 4, iconStyle: IconStyle = IconStyle.Default): List<AppShortcut> =
        withContext(Dispatchers.Default) {
            val dpi = context.resources.displayMetrics.densityDpi
            shortcutInfos(app).take(max).mapNotNull { s ->
                val label = (s.shortLabel ?: s.longLabel)?.toString() ?: return@mapNotNull null
                val icon = runCatching { launcherApps.getShortcutIconDrawable(s, dpi) }.getOrNull()?.sphere(iconPx, iconBackground, iconStyle)
                AppShortcut(s.id, label, icon?.let(SphereFace::Icon)) { bounds -> runCatching { launcherApps.startShortcut(s, bounds, null) } }
            }
        }

    /** The app's shortcuts as chips (search top hit), plus App info (not for Launcher settings, whose would be phone2's). */
    fun actions(app: LaunchableApp): List<AppAction> {
        val shortcuts = shortcutInfos(app)
        val fromApp = shortcuts.take(2).mapNotNull { s ->
            val label = (s.shortLabel ?: s.longLabel)?.toString() ?: return@mapNotNull null
            AppAction(label) { runCatching { launcherApps.startShortcut(s, null, null) } }
        }
        return if (isOwn(app)) fromApp else fromApp + AppAction("App info") { appInfo(app) }
    }

    /**
     * The long-press actions for [app] as glyph spheres on [brush]: Collections (when
     * [onCollections] is given), App info, Notifications (its history in [onNotifications] when
     * given, else the system's settings for it), its store page (when the Play Store installed it)
     * and Uninstall (when it isn't a system app).
     */
    fun systemActions(app: LaunchableApp, brush: Brush, onCollections: (() -> Unit)? = null, onNotifications: (() -> Unit)? = null): List<AppShortcut> {
        val pkg = app.packageName
        val pm = context.packageManager
        val own = pkg == context.packageName
        val system = own || runCatching { pm.getApplicationInfo(pkg, 0).flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0 }.getOrDefault(true)
        val fromPlay = runCatching { pm.getInstallSourceInfo(pkg).installingPackageName == PLAY_STORE }.getOrDefault(false)
        return listOfNotNull(
            if (onCollections != null && !own) AppShortcut("collections", "Collections", SphereFace.Glyph(Mdi.folderPlus, brush)) { onCollections() } else null,
            AppShortcut("app-info", "App info", SphereFace.Glyph(Mdi.informationOutline, brush)) { appInfo(app) },
            AppShortcut("notifications", "Notifications", SphereFace.Glyph(Mdi.bell, brush)) {
                onNotifications?.invoke() ?: notificationSettings(app)
            },
            if (fromPlay && !own) AppShortcut("store", "Play Store", SphereFace.Glyph(Mdi.googlePlay, brush)) {
                if (!start(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).setPackage(PLAY_STORE))) {
                    start(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")))
                }
            } else null,
            if (!system) AppShortcut("uninstall", "Uninstall", SphereFace.Glyph(Mdi.delete, brush)) {
                start(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null)))
            } else null,
        )
    }

    fun notificationSettings(app: LaunchableApp) {
        start(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, app.packageName))
    }

    fun appInfo(app: LaunchableApp) {
        start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.packageName, null)))
    }

    /** Web: hands the query to the browser's web search. */
    fun webSearch(query: String) {
        if (!start(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query))) {
            start(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))))
        }
    }

    /** Opens a link the user typed ("example.com/x" gets https://). */
    fun openUrl(text: String) {
        val url = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(text)) text else "https://$text"
        if (!start(Intent(Intent.ACTION_VIEW, Uri.parse(url)))) webSearch(text)
    }

    /** Ask: opens the default assistant with the query; falls back to a web search. */
    fun ask(query: String) {
        val assist = Intent(Intent.ACTION_ASSIST).putExtra(SearchManager.QUERY, query).putExtra(Intent.EXTRA_TEXT, query)
        if (!start(assist)) webSearch(query)
    }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

private fun LauncherActivityInfo.isSystemApp() =
    applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0

/**
 * Renders the icon to fill a sphere: an adaptive icon's background and foreground layers are drawn
 * full-bleed (the layers are 108 units with the visible 72 in the middle, so they're drawn at 1.5×),
 * and a legacy icon sits at 70% on [background].
 */
private fun LauncherActivityInfo.sphereIcon(px: Int, background: Int, style: IconStyle): ImageBitmap = getIcon(0).sphere(px, background, style)

private fun Drawable.sphere(px: Int, background: Int, style: IconStyle): ImageBitmap {
    val bmp = createBitmap(px, px)
    val c = Canvas(bmp)
    when (style) {
        IconStyle.Default -> drawOriginal(c, px, background)
        IconStyle.Themed -> drawTinted(c, px, background, Vita.accent.toArgb())
        IconStyle.Aero -> {
            drawTinted(c, px, background, 0xFF4FB8E8.toInt())
            c.gloss(px)
        }
        IconStyle.Dominant -> {
            drawDominant(c, px)
            c.gloss(px)
        }
    }
    return bmp.asImageBitmap()
}

/** Original: adaptive layers full-bleed, or a legacy icon centred on [background]. */
private fun Drawable.drawOriginal(c: Canvas, px: Int, background: Int) {
    if (this is AdaptiveIconDrawable) {
        val inset = px / 4
        val bounds = Rect(-inset, -inset, px + inset, px + inset)
        background?.apply { setBounds(bounds); draw(c) } ?: c.drawColor(background)
        foreground?.apply { setBounds(bounds); draw(c) }
    } else {
        c.drawColor(background)
        val inset = (px * 0.15f).roundToInt()
        setBounds(inset, inset, px - inset, px - inset)
        draw(c)
    }
}

/** Tints the icon's shape to [tint]. Uses the adaptive monochrome layer when available. */
private fun Drawable.drawTinted(c: Canvas, px: Int, background: Int, tint: Int) {
    val shape = shapeOrNull()
    if (shape == null) {
        drawOriginal(c, px, background)
        return
    }
    val inset = px / 4
    val bounds = Rect(-inset, -inset, px + inset, px + inset)
    if (this is AdaptiveIconDrawable) {
        background?.apply { setBounds(bounds); draw(c) } ?: c.drawColor(background)
    } else {
        c.drawColor(background)
    }
    shape.drawTinted(c, bounds, tint)
}

/** Dominant: the icon's own dominant colour fills the shape, a white copy sits slightly larger behind it. */
private fun Drawable.drawDominant(c: Canvas, px: Int) {
    val dominant = dominantColor()
    val shape = shapeOrNull() ?: return
    val inset = px / 4
    val bounds = Rect(-inset, -inset, px + inset, px + inset)
    val outline = Rect(bounds.left - 2, bounds.top - 2, bounds.right + 2, bounds.bottom + 2)
    c.drawRect(
        0f, 0f, px.toFloat(), px.toFloat(),
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, px.toFloat(), px.toFloat(), mix(dominant, Color.WHITE, 0.22f), mix(dominant, Color.BLACK, 0.3f), Shader.TileMode.CLAMP)
        },
    )
    shape.drawTinted(c, outline, Color.WHITE)
    shape.drawTinted(c, bounds, dominant)
}

/** The drawable whose alpha is the icon's shape: adaptive monochrome, else the whole drawable. */
private fun Drawable.shapeOrNull(): Drawable? = when {
    this is AdaptiveIconDrawable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
        runCatching { monochrome }.getOrNull() ?: foreground ?: this
    this is AdaptiveIconDrawable -> foreground ?: this
    else -> this
}

/** Draws this shape tinted to [tint] within [rect]; clears the filter afterwards. */
private fun Drawable.drawTinted(c: Canvas, rect: Rect, tint: Int) {
    setBounds(rect)
    setColorFilter(PorterDuffColorFilter(tint, PorterDuff.Mode.MULTIPLY))
    draw(c)
    clearColorFilter()
}

/** A soft diagonal highlight, the Frutiger Aero shine. */
private fun Canvas.gloss(px: Int) {
    drawRect(
        0f, 0f, px.toFloat(), px.toFloat(),
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, px * 0.8f, px * 0.8f, 0x2FFFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP)
        },
    )
}

/** Mixes [a] towards [b] by [f] (0..1). */
private fun mix(a: Int, b: Int, f: Float): Int {
    fun ch(x: Int, y: Int) = (x + ((y - x) * f).toInt()).coerceIn(0, 255)
    return Color.argb(Color.alpha(a), ch(Color.red(a), Color.red(b)), ch(Color.green(a), Color.green(b)), ch(Color.blue(a), Color.blue(b)))
}

/** The most common opaque colour in the icon, sampled from a small render. */
private fun Drawable.dominantColor(): Int {
    val size = 48
    val sample = createBitmap(size, size)
    val canvas = Canvas(sample)
    setBounds(0, 0, size, size)
    runCatching { draw(canvas) }
    return dominantFromPixels(sample)
}

private fun dominantFromPixels(bitmap: Bitmap): Int {
    val counts = IntArray(4096); val rs = IntArray(4096); val gs = IntArray(4096); val bs = IntArray(4096)
    var best = 0; var bestCount = 0
    for (y in 0 until bitmap.height step 2) {
        for (x in 0 until bitmap.width step 2) {
            val p = bitmap.getPixel(x, y)
            if (Color.alpha(p) < 64) continue
            val r = Color.red(p); val g = Color.green(p); val b = Color.blue(p)
            val key = (r shr 4) * 256 + (g shr 4) * 16 + (b shr 4)
            counts[key]++; rs[key] += r; gs[key] += g; bs[key] += b
            if (counts[key] > bestCount) { bestCount = counts[key]; best = key }
        }
    }
    if (bestCount == 0) return Vita.accent.toArgb()
    return Color.rgb(rs[best] / bestCount, gs[best] / bestCount, bs[best] / bestCount)
}
