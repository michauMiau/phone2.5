# Launcher settings

phone2's own settings: a page of grouped glass cards over the wallpaper's calm gradient. Drawn as
**Settings**, **Settings · Sort into spaces** and **Settings · Categories** on the Design System
page of `phone2.fig`, with its parts on the **Components · Settings** board.

## Getting there

- **Launcher settings** is a bubble on Home, like any app: a `vita/badge` sphere with a white
  `mdi:tune` glyph. (A cog would read as the system Settings app, which sits on the same grid.)
  It's in All only, never in a space, and has no "NEW" tag.
- It's also a search result: typing "launcher" or "settings" brings it up as an app, top hit
  included. It has no App info chip: that would be phone2's own app info, not settings.
- It's its own activity (`SettingsActivity`, label "Launcher settings"), so it also shows in other
  launchers' app lists. Back, or "‹ Home" at the top, returns to Home.
- Long-pressing its bubble gives App info and Notifications only (no Play Store or Uninstall).

## Layout

- Background `vita/wallpaper` (no waves or bokeh). Content scrolls under the status bar, blurring
  into it rather than being cut off (home.md › Under the header).
- "‹ Home" (or "‹ Settings" on a sub-page) in `vita/accent`, then the page title in `type/title`.
- Groups: a Geist Mono caption (`type/caption`, `vita/mute`), then a `vita/glass` card, radius 24
  (`size/settingsRadius`), 14 from the screen edges.
- Rows are at least 52 (`size/settingsRow`): a title only (`type/label`, `vita/ink`), then the
  control on the right. No subtitles: the title and control say enough. A count or current value,
  when useful, sits in the Disclosure on the right (Hidden apps "None", a collection's "3"). A hairline (`vita/ink` at 6%) sits
  between rows, inset 12.
- Controls:
  - **Toggle**: 44 × 26 (`size/toggleWidth`, `size/toggleHeight`), `vita/track` off and the glossy
    `vita/routeOn` on, with a white 20 knob (`size/toggleKnob`) that slides on `spring/bouncy`.
  - **Segmented**: the search App switch, generalised. The `vita/routeOn` thumb slides on
    `spring/firm`. Tap an option, or drag the thumb: it follows the finger and picks the option
    it's over, then settles on it when you let go.
  - **Text field**: a `vita/track` capsule. The keyboard's Done (or Search) puts the keyboard away.
  - **Disclosure**: a muted value and a chevron, for rows that open a sub-page or the system.

## Settings

| Group | Row | Control | What it does |
|---|---|---|---|
| Home | Start on | All · Last | Where the Home button takes you: back to All, or stay on the current category |
| Home | Categories | › | Sub-page: a toggle per space (Talk, Listen, Go, Work, Play). Off removes the chip and page; if you were on it, you land on All. All and Unread are always on |
| Home | Unread page | Toggle | Off: no Unread page or reverse sheet; badges still show |
| Collections | One row per collection | › | Opens the collection: name, icon, apps, delete (collections.md) |
| Collections | New collection | › | Makes "Collection N" and opens it |
| Apps | Sort into spaces | › | Sub-page: every app with its icon, where it is now, and five space picks. Tap a space to move it there; tap the chosen one again for All only |
| Apps | Hidden apps | › None / count | Sub-page: a toggle per app. Hidden apps leave the grid but stay in search |
| Apps | Tap opens | Shortcuts · App | Shortcuts: a tap opens the orbit (app-space.md). App: a tap opens the app; long-press still shows App actions |
| Search | Pull down to search | Toggle | Off: pulling down on the first page does nothing (search is still in the app list) |
| Search | Starts in | Auto · Web · Ask | The mode search opens in |
| Look and feel | Moving wallpaper | Toggle | Off: the waves hold still (they still follow swipes) |
| Look and feel | Haptics | Off · Subtle · Full | motion.md › Haptics. Full uses firmer clicks for ticks and focus |
| Look and feel | Tilt shine | Toggle, on | Bubbles and spheres catch the light as you tilt the phone (motion.md › Tilt shine). Off: the still gloss |
| Look and feel | Motion sensor | "No permission needed ✓" / "Not on this phone" | Status only. Android asks no permission for motion sensors; they're read only while Home or Settings is on screen. Without a sensor, Tilt shine is off and can't be turned on |
| Look and feel | Badges | Toggle | Off: no counts on bubbles |
| Look and feel | Icons | › | Sub-page (icons.md): the icon style (Regular, Themed, Dominant, Mixed, Aero) with a live preview, Aero's colour and reflection, and the circles' transparency, blur and frost |
| Look and feel | Match wallpaper | Match / Matched ✓ | Sets the system home-screen wallpaper to All's gradient (onboarding.md › Setup · Wallpaper). "Matched" while it's still the one phone2 set |
| About | Default home app | › phone2 / Change | Opens the system's home app picker |
| About | Version | Text | The app's version name |

Settings are stored on the device (`LauncherSettings`, SharedPreferences) and Home picks up a
change as soon as you come back to it.

## Not now

- **Theme**: the Vita home is light only, so there's no Light / Dark switch yet.
- **Loop pages**: the category pager always loops.
- Reordering categories.
