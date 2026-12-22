package hrln.interactive.phone2.launcher

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import hrln.interactive.phone2.designsystem.HapticLevel
import hrln.interactive.phone2.designsystem.components.SearchMode

/** Where Home takes you (Settings › Home › Start on). */
enum class StartOn(val label: String) { All("All"), Last("Last") }

/** What tapping a bubble does (Settings › Apps › Tap opens). */
enum class TapOpens(val label: String) { Shortcuts("Shortcuts"), App("App") }

/** How app icons are drawn on Home (Settings › Icons, design/specs/icons.md). */
enum class IconStyle(val label: String) {
    Regular("Regular"),
    Themed("Themed"),
    Dominant("Dominant"),
    Mixed("Mixed"),
    Aero("Aero"),
}

/** How the wallpaper behaves while you swipe between pages (Settings › Look › Wallpaper motion). */
enum class WallpaperMotion(val label: String) {
    /** Ambient wave drift plus following page swipes (the default). */
    Drift("Drift"),
    /** Only follows page swipes left and right, no ambient drift. */
    Parallax("Follow"),
    /** Fully fixed: no drift and no parallax. */
    Still("Still"),
}

/**
 * The launcher's settings (design/specs/settings.md), kept in SharedPreferences and exposed as
 * Compose state, so Home picks up a change made in [SettingsActivity] as soon as you come back.
 * One instance per process: [get].
 */
class LauncherSettings private constructor(private val prefs: SharedPreferences) {
    var startOn by pref(StartOn.All, "startOn") { StartOn.valueOf(it) }
    var unreadPage by pref(true, "unreadPage")
    var hiddenSpaces by stringSet("hiddenSpaces") { names -> names.mapNotNull { n -> Space.entries.firstOrNull { it.name == n } }.toSet() }
    var tapOpens by pref(TapOpens.Shortcuts, "tapOpens") { TapOpens.valueOf(it) }
    var pullToSearch by pref(true, "pullToSearch")
    var searchMode by pref(SearchMode.Auto, "searchMode") { SearchMode.valueOf(it) }
    /** Ambient drift, follow page swipes, or fully still. */
    var wallpaperMotion by pref(WallpaperMotion.Drift, "wallpaperMotion") { WallpaperMotion.valueOf(it) }
    /** Tilt shine: the bubbles' reflection follows the phone's tilt (motion sensors, no permission). */
    var tiltShine by pref(true, "tiltShine")
    var haptics by pref(HapticLevel.Subtle, "haptics") { HapticLevel.valueOf(it) }
    var badges by pref(true, "badges")

    /** A user-picked home wallpaper URI; empty means the built-in Vita wave. */
    var customWallpaperUri by pref("", "customWallpaperUri")

    /** Per-category wallpaper URIs, serialized as id=uri;id=uri. Empty value = fall back to global. */
    private var categoryWallpaperRaw by pref("", "categoryWallpaperRaw")
    fun categoryWallpaper(id: String): String =
        categoryWallpaperRaw.split(";").mapNotNull { e ->
            val p = e.split("=", limit = 2)
            if (p.size == 2) p[0] to p[1] else null
        }.toMap()[id] ?: ""
    fun setCategoryWallpaper(id: String, uri: String) {
        val rest = categoryWallpaperRaw.split(";").filter { it.isNotEmpty() && !it.startsWith("$id=") }.toMutableList()
        if (uri.isNotEmpty()) rest.add("$id=$uri")
        categoryWallpaperRaw = rest.joinToString(";")
    }

    /** Gestures (Settings › Gestures), each independently switchable. */
    var searchFromTop by pref(true, "searchFromTop")
    var wallpaperLongPress by pref(true, "wallpaperLongPress")
    var topBarSwipe by pref(true, "topBarSwipe")
    var dragReorder by pref(false, "dragReorder")
    var swipeToAction by pref(false, "swipeToAction")

    /** Saved bubble order, by app key, comma separated. */
    var appOrder by pref("", "appOrder")

    /** Search priority: launch counts by package, serialized pkg=count;pkg=count. */
    private var launchCountsRaw by pref("", "launchCounts")
    fun launchCount(pkg: String): Int = parseLaunchCounts()[pkg] ?: 0
    fun recordLaunch(pkg: String) {
        val counts = parseLaunchCounts().toMutableMap()
        counts[pkg] = (counts[pkg] ?: 0) + 1
        launchCountsRaw = counts.entries.joinToString(";") { "${it.key}=${it.value}" }
    }
    private fun parseLaunchCounts(): Map<String, Int> =
        launchCountsRaw.split(";").mapNotNull { e ->
            val p = e.split("=", limit = 2)
            if (p.size == 2) p[0] to (p[1].toIntOrNull() ?: 0) else null
        }.toMap()

    /** Corner dock (home.md › the corner dock): the app pinned to each bottom corner of Home,
     * by package name. "" is an empty slot. */
    var cornerLeftApp by pref("", "cornerLeftApp")
    var cornerRightApp by pref("", "cornerRightApp")

    // ── Icons (design/specs/icons.md): style, Aero's tint and reflection, the circles' look
    var iconStyle by pref(IconStyle.Regular, "iconStyle") { IconStyle.valueOf(it) }
    /** The Aero glyph's tint, as ARGB. */
    var aeroColor by pref(0xFF2563FF.toInt(), "aeroColor") { it.toInt() }
    /** The Themed style's tint, as ARGB; 0 follows the system accent. */
    var themedColor by pref(0, "themedColor") { it.toInt() }
    var aeroReflection by pref(0.7f, "aeroReflection") { it.toFloat() }
    var circleTransparency by pref(1f, "circleTransparency") { it.toFloat() }
    var circleBlur by pref(0f, "circleBlur") { it.toFloat() }
    var circleFrost by pref(0f, "circleFrost") { it.toFloat() }
    /** Convert every icon to its monochrome shape tinted with a Material You colour. */
    var materialYouIcons by pref(true, "materialYouIcons")
    /** Let the icon faces turn with the device; off holds them upright. */
    var rotationEnabled by pref(true, "rotationEnabled")

    /** The id the system gave phone2's matched home wallpaper (HomeWallpaper), or -1. */
    var wallpaperId by pref(-1, "wallpaperId") { it.toInt() }

    // Onboarding (design/specs/onboarding.md): shown until done; the drop-in plays once after it
    var onboardingDone by pref(false, "onboardingDone")
    var firstArrivalPlayed by pref(false, "firstArrivalPlayed")
    var tutorialDone by pref(false, "tutorialDone")

    /** Settings › About › Replay onboarding: the welcome, the drop-in and the tutorial again. */
    fun replayOnboarding() {
        tutorialDone = false
        firstArrivalPlayed = false
        onboardingDone = false
    }

    /** Apps hidden from the grid, by component (they stay in search). */
    var hiddenApps by stringSet("hiddenApps") { it }

    /** Per-app space, by package: a [Space] name, or [NO_SPACE] for All only. Missing = automatic. */
    var spaceOverrides: Map<String, String> by mutableStateOf(
        prefs.getStringSet("spaceOverrides", emptySet()).orEmpty()
            .mapNotNull { e -> e.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap(),
    )
        private set

    // ── Collections (design/specs/collections.md)
    var collections: List<AppCollection> by mutableStateOf(collectionsFromJson(prefs.getString("collections", null)))
        private set

    private fun saveCollections(list: List<AppCollection>) {
        collections = list
        prefs.edit { putString("collections", list.toJson()) }
    }

    fun collection(id: String?): AppCollection? = collections.firstOrNull { it.id == id }

    /** Makes a collection (named "Collection 2"… when [name] is blank) and returns it. */
    fun createCollection(name: String, apps: List<LaunchableApp> = emptyList()): AppCollection {
        val c = AppCollection(
            id = java.util.UUID.randomUUID().toString(),
            name = name.trim().take(AppCollection.NAME_MAX).ifEmpty { "Collection ${collections.size + 1}" },
            icon = CollectionIcons.next(collections.map { it.icon }),
            apps = apps.map { it.component.flattenToString() },
        )
        saveCollections(collections + c)
        return c
    }

    fun updateCollection(id: String, change: (AppCollection) -> AppCollection) =
        saveCollections(collections.map { if (it.id == id) change(it) else it })

    fun deleteCollection(id: String) {
        // Drop the collection's wallpaper override too, or the entry lingers forever.
        setCategoryWallpaper("collection:$id", "")
        saveCollections(collections.filterNot { it.id == id })
    }

    /** Adds [app] to collection [id], or takes it out. */
    fun setInCollection(id: String, app: LaunchableApp, inIt: Boolean) = updateCollection(id) { c ->
        val key = app.component.flattenToString()
        c.copy(apps = if (inIt) (c.apps - key) + key else c.apps - key)
    }

    fun spaceFor(app: LaunchableApp): Space? = when (val o = spaceOverrides[app.packageName]) {
        null -> app.space
        NO_SPACE -> null
        else -> Space.entries.firstOrNull { it.name == o }
    }

    fun setSpace(app: LaunchableApp, space: Space?) {
        spaceOverrides = spaceOverrides + (app.packageName to (space?.name ?: NO_SPACE))
        prefs.edit { putStringSet("spaceOverrides", spaceOverrides.map { "${it.key}=${it.value}" }.toSet()) }
    }

    fun setHidden(app: LaunchableApp, hidden: Boolean) {
        val key = app.component.flattenToString()
        hiddenApps = if (hidden) hiddenApps + key else hiddenApps - key
    }

    fun isHidden(app: LaunchableApp) = app.component.flattenToString() in hiddenApps

    fun setSpaceShown(space: Space, shown: Boolean) {
        hiddenSpaces = if (shown) hiddenSpaces - space else hiddenSpaces + space
    }

    // ── Storage: every setter writes through
    private fun <T> pref(default: T, key: String, parse: ((String) -> T)? = null) =
        object : kotlin.properties.ReadWriteProperty<Any?, T> {
            @Suppress("UNCHECKED_CAST")
            private val state = mutableStateOf(
                when (default) {
                    is Boolean -> prefs.getBoolean(key, default) as T
                    else -> prefs.getString(key, null)?.let { runCatching { parse!!(it) }.getOrNull() } ?: default
                },
            )
            override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>): T = state.value
            override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: T) {
                state.value = value
                prefs.edit {
                    when (value) {
                        is Boolean -> putBoolean(key, value)
                        is Enum<*> -> putString(key, value.name)
                        else -> putString(key, value.toString())
                    }
                }
            }
        }

    private fun <T> stringSet(key: String, parse: (Set<String>) -> Set<T>) =
        object : kotlin.properties.ReadWriteProperty<Any?, Set<T>> {
            private val state = mutableStateOf(parse(prefs.getStringSet(key, emptySet()).orEmpty()))
            override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>): Set<T> = state.value
            override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: Set<T>) {
                state.value = value
                prefs.edit { putStringSet(key, value.map { if (it is Enum<*>) it.name else it.toString() }.toSet()) }
            }
        }

    /** Applies saved reorders to [apps]: known keys first in their saved order, new apps after. */
    fun ordered(apps: List<LaunchableApp>): List<LaunchableApp> {
        val rank = parseOrder(appOrder)
        if (rank.isEmpty()) return apps
        return apps.sortedWith(compareBy({ rank[it.key] ?: rank.size }, { it.label.lowercase() }))
    }

    fun moveApp(apps: List<LaunchableApp>, from: LaunchableApp, to: LaunchableApp) {
        val keys = ordered(apps).map { it.key }.toMutableList()
        val i = keys.indexOf(from.key)
        val j = keys.indexOf(to.key)
        if (i < 0 || j < 0 || i == j) return
        keys.add(j, keys.removeAt(i))
        appOrder = keys.joinToString(",")
    }

    private fun parseOrder(value: String): Map<String, Int> =
        if (value.isEmpty()) emptyMap() else value.split(',').mapIndexed { i, k -> k to i }.toMap()

    companion object {
        const val NO_SPACE = "-"
        @Volatile private var instance: LauncherSettings? = null
        fun get(context: Context): LauncherSettings = instance ?: synchronized(this) {
            instance ?: LauncherSettings(context.applicationContext.getSharedPreferences("launcher_settings", Context.MODE_PRIVATE)).also { instance = it }
        }
    }
}
