package hrln.interactive.phone2.launcher

import android.content.Context
import android.util.TypedValue
import androidx.compose.ui.graphics.Color
import hrln.interactive.phone2.designsystem.components.IconCircle
import hrln.interactive.phone2.designsystem.components.SphereFace

/**
 * The face each icon style draws (design/specs/icons.md › Icon styles): Regular is the icon
 * full-bleed, Themed and Mixed tint the app's monochrome layer (Material You and the icon's own
 * dominant colour), Dominant puts the foreground on its dominant colour, and Aero tints with the
 * chosen colour and adds [reflection]'s gloss.
 */
fun iconFace(app: LaunchableApp, style: IconStyle, aero: Color, reflection: Float, accent: Color, materialYou: Boolean = false, themedColor: Int = 0): SphereFace {
    val themed = app.mono ?: app.front
    val tint = when (style) {
        IconStyle.Dominant, IconStyle.Mixed -> app.dominant
        IconStyle.Aero -> aero
        else -> if (themedColor != 0) Color(themedColor) else accent
    }
    if (materialYou || style == IconStyle.Themed || style == IconStyle.Mixed || style == IconStyle.Aero)
        return SphereFace.Tinted(themed, tint, if (style == IconStyle.Aero) reflection else 0f)
    return when (style) {
        IconStyle.Regular -> SphereFace.Icon(app.icon)
        IconStyle.Dominant -> SphereFace.Icon(app.front)
        else -> SphereFace.Icon(app.icon)
    }
}

/**
 * The disc behind the icon for [style], with the circles' [transparency], [blur] and [frost], or
 * null when the style covers the sphere anyway (Regular). Themed, Mixed and Aero sit on the
 * sphere's white rim; Dominant on the icon's dominant colour.
 */
fun iconCircle(app: LaunchableApp, style: IconStyle, rim: Color, transparency: Float, blur: Float, frost: Float): IconCircle? = when (style) {
    IconStyle.Regular -> null
    IconStyle.Dominant -> IconCircle(app.dominant, transparency, blur, frost)
    else -> IconCircle(rim, transparency, blur, frost)
}

/**
 * The system's Material You colour — the DeviceDefault overlay's accent the stock launchers use —
 * or null when this phone has no dynamic palette to read.
 */
fun systemAccent(context: Context): Color? {
    val theme = context.resources.newTheme()
    theme.applyStyle(android.R.style.Theme_DeviceDefault_Light, true)
    val tv = TypedValue()
    return if (theme.resolveAttribute(android.R.attr.colorAccent, tv, true))
        Color(0xFF000000.toInt() or tv.data) else null
}

/** The Aero colour swatches (design/specs/icons.md › Aero controls). */
val aeroSwatches = listOf(
    Color(0xFF2563FF), Color(0xFFE5484D), Color(0xFF30A46C), Color(0xFFF5A623),
    Color(0xFF8E4EC6), Color(0xFF12A594), Color(0xFFE93D82), Color(0xFF0F1B3D),
)