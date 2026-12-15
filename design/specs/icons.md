# Icons

Settings › Icons: how app icons look on Home. A sub-page of Launcher settings with a live
preview: every control redraws the preview bubbles as it moves, and Home picks the same art up
when you come back.

## Getting there

- Look and feel › Icons (› on the root page) opens the sub-page. Back returns to Settings.

## Icon styles

| Style | What it draws |
|---|---|
| Regular | The app icon full-bleed in its sphere, as today: the adaptive icon's layers drawn 1.5×, a legacy icon at 70% on `vita/rim`. |
| Themed | The app's own themed icon: the adaptive icon's monochrome layer (Android 13+; the icon itself below that) tinted with the system's Material You colour — the DeviceDefault accent the stock launchers use — centred in the sphere. |
| Dominant | The icon's own dominant colour as the circle behind it, with the icon's foreground (adaptive foreground layer, or the legacy icon at 70%) on top. |
| Mixed | The themed style's monochrome glyph, tinted with the dominant colour of the regular icon instead of Material You. |
| Aero | The monochrome glyph tinted with the colour you pick, with a reflection whose strength you pick. A glass circle behind it. |

The dominant colour is the icon's most frequent saturated colour (16×16 downsample, hue-bucketed
by saturation × opacity), computed once when the app list loads.

## The circle the icons sit on

Every style but Regular draws a disc behind the icon (Regular's icon covers the sphere anyway).
Three controls, each 0…1, live in the Circles group:

- **Transparency**: the disc's opacity. Down it reveals the wallpaper through the bubble.
- **Blur**: softens the disc's edge (and fill) up to `spacing/8`.
- **Frost**: a white veil over the disc, up to 70% at full frost.

The disc replaces the sphere's white `vita/rim` background; the rim, lights and gloss stay.

## Aero controls

Shown while Aero is the chosen style:

- **Icon colour**: eight swatches (blue, red, green, amber, purple, teal, pink, ink); the chosen
  one wears the focus ring. Stored as ARGB.
- **Reflection**: 0…1; at 1 the glyph carries the full crescent gloss, at 0 none.

## Preview

The first group is a horizontally scrollable row of real `Bubble`s — the first five installed
apps (not phone2's own), drawn with the current style, colour, reflection and circle settings.
It is the only place the settings' art is proven before Home shows it.

## Storage

`LauncherSettings`: `iconStyle` (enum name), `aeroColor` (ARGB int), `aeroReflection`,
`circleTransparency`, `circleBlur`, `circleFrost` (floats). Defaults: Regular, blue
(`0xFF2563FF`), reflection 0.7, transparency 1, blur 0, frost 0.