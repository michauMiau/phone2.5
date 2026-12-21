# Changelog

## Drag to reorder and the corner dock

- With *Drag to reorder* on, holding a bubble still picks it up: it rides the finger, lifted and
  above its neighbours, while the grid stays put underneath. Drop it on another bubble to save a
  new order; let go without moving and the bubble's orbit opens, as a plain long press would.
  Dropping on empty space snaps the bubble back. The finger's position is read while drawing, so
  a drag redraws layers instead of recomposing the home.
- The corner dock: two small spheres pinned to the home's bottom corners, on every category page.
  Drag a bubble onto a slot to pin that app there — tap launches it, long-press takes it out.
  An empty slot is a faint ring that brightens while a drag is in flight and turns accent under
  the dragged icon. Assignments live in `cornerLeftApp` / `cornerRightApp` (package names).

## Performance

- The icon-face turn no longer recomposes the whole home on every animation frame. The angle is
  provided as a `State<Float>` and read while drawing, so a spring frame only redraws each face's
  layer. The page dots likewise live in their own composition scope, so a swipe redraws the dots
  instead of the entire home.

## Material You icons

- Every icon can now be converted to its monochrome shape tinted with the system accent, so no
  style is left with a black icon. On by default; the Icons page has the toggle, a hex colour field,
  and a reset row.

## Landscape and page dots

- Home stays locked to portrait, so the bubble grid never re-lays out on rotation. The icon faces
  turn with a firm spring from accelerometer events, not from the display rotation (a locked
  activity never gets one) and not from polling.
- Page dots are drawn outside the category pager, so they stay in place when its pages slide.

## Icons section (merged from the model A/B run)

- Settings › Icons: dedicated page with a live preview, five styles (Regular, Themed, Dominant,
  Mixed, Aero), editable Aero colour and reflection, and circle transparency, blur and frost.
- Themed and Mixed use the app's monochrome layer; Dominant samples the icon's own colour.
- See `design/specs/icons.md`.

## Unreleased (fork `michauMiau/phone2.5`)

### Performance

- The Vita wallpaper shader no longer loops over 26 sparkles per pixel. Their positions are
  computed once per frame on the CPU and drawn as 26 radial-gradient circles. The AGSL fibre loop
  was cut from four strands to two. The ambient drift advances at 30 fps, so a 120 Hz screen redraws
  the full-screen shader four times less often while the rest of the UI stays at display rate.
- App icons are rendered once per style change, not on every recomposition (`LaunchedEffect` keyed
  on `settings.iconStyle`).

### Customization (Settings)

- *Look and feel › Wallpaper* picks an image from the gallery. The URI is persisted with a read
  permission and decoded off the main thread. *Reset wallpaper* returns to the Vita wave.
- *Look and feel › Wallpaper motion*: Drift (ambient wave plus following page swipes), Follow (page
  swipes only) or Still. A picked photo also tracks page swipes unless held Still.
- *Look and feel › Icons*: Original, Themed (accent tint), Frutiger Aero (aqua tint with gloss) and
  Dominant (the icon's own dominant colour fills the shape, with a white outline and an Aero gloss).
  Quick actions keep the app's own icon and are never themed.
- *Gestures* group with independent switches for search-from-top, wallpaper long press, top-bar
  swipe, drag-to-reorder and swipe-to-app-action. New rows carry a NEW chip.

### Gestures

- A downward swipe starting within 16 dp of the top edge opens search even when *Pull down to
  search* is off.
- A long press on empty wallpaper opens Launcher settings. A press that lands on a bubble, or that
  moves before the long-press time, never triggers it.
- A horizontal swipe on the top category bar jumps several pages at once (one page per 64 dp). The
  pill follows the finger during the drag and settles when the page lands.
- With *Drag to reorder* on, long-press a bubble and drag it onto another to save a new order.
  The order survives restarts; new apps keep alphabetical order after the saved ones.
- With *Swipe to app action* on, a mostly horizontal swipe from one bubble to another opens the
  target app's first shortcut, or the app itself when it has none. Vertical swipes still page.

### Landscape

- Home is locked to portrait. When the device turns sideways the icon faces turn a quarter turn on
  the firm spring — the grid, category bar, badges and page dots keep their exact positions — so the
  icons read upright without a re-layout. Orbit spheres, pool balls and search icons turn with them.

### Fixes

- The long-press-on-wallpaper handler waited for a second pointer event before firing, which blocked
  until the finger lifted and made a double tap open settings instead. It now fires the moment the
  hold completes, decided by whether a bubble sits under the press.
- Themed icons rendered the foreground at the adaptive layer's full 108-unit bounds, so tinting
  filled areas that should stay transparent and the icons looked enlarged. The monochrome layer is
  used when available and the tint is applied with MULTIPLY, which keeps the original shape.
- Icons from a previous style lingered over the new ones during a reload; the list is cleared before
  the new style is loaded.
- The white fade at the bottom of the All page is gone.

### Files

- `designsystem/.../components/Wallpaper.kt` — shader, sparkles, drift throttle.
- `launcher/.../AppRepository.kt` — themed and Aero icon rendering.
- `launcher/.../CustomWallpaper.kt` — gallery URI decoding.
- `launcher/.../LauncherSettings.kt` — new preferences, saved order, `ordered`/`moveApp`.
- `launcher/.../HomeScreen.kt` — gesture handling and custom wallpaper display.
- `launcher/.../SettingsActivity.kt` — new settings rows.
- `launcher/.../Orientation.kt` — display rotation tracking and the icon face turn angle.
- `designsystem/.../components/Bubble.kt` — `LocalFaceRotation`; Bubble, Sphere and PoolBall turn
  their faces on the firm spring.
