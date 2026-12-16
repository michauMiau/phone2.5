# Home

The launcher's home screen, in the Vita bubble style. In `phone2.fig` it lives on the
**Design System** page: six screens in a row at y = 0 (the sixth, Home · App space, is in
`app-space.md`), with the **Foundations** and
**Components** boards below them. The concept history is in `concept-05b-vita.md`.
Screens are 393 × 852 dp.

## Structure

- **Status bar**: stock Android, 40 tall. Time and notification icons on the left; wifi, signal,
  battery and % on the right.
- **Category bar** (y 46, 44 tall): swipe left or right between category pages: **All**, **Unread**,
  then the spaces Talk, Listen, Go, Work, Play. The pages loop: right of Play is All again.
  - The current category is a white glossy pill (40 tall) with its icon, label and, on Unread,
    the count.
  - Other categories are glass circles (36). Unread is a small pill that always shows its count;
    the count is hidden at 0.
- **Bubbles**: 84 dp in a honeycomb. Rows of 3 (centres 82 / 196 / 310) and 2 (139 / 253) alternate,
  100 apart.
  - A badge (26) shows the unread count; a "NEW" tag marks newly installed apps; Selected is a
    3 px accent ring with a glow.
  - Each page scrolls vertically. Page dots run down the right edge (x 372), and the current one
    is a 22-tall pill. A small search glyph sits on top of the dots (accent on the first page),
    because pulling down from the first page opens search. Scrolling down past the last page loops to the first, even when a category has a single page (it still shows its one dot); up from the first
    page is pull-to-search, so it doesn't loop that way.
- **Wallpaper** (the PS3 XMB wave): a pastel gradient per category (`vita/wallpaper…`) with the
  XMB wave across it at 60% down. Two translucent silk sheets (`vita/rim`) run side to side, each
  twisting so it folds over itself, brightest where it turns edge-on. Their edges are hairlines with
  a soft glow, four faint strands run along each sheet, and the underside is shaded a touch toward
  `vita/ink`. A light haze sits along the wave, the corners are a shade deeper, and ~26 specks of
  light drift through it, twinkling. Everything drifts on its own (one seamless loop per
  `motion/duration/ambient`); swiping moves it (`size/wallpaperParallax` of the screen per page,
  sheets and sparkles at slightly different rates) and blends the hue into the next category's
  gradient. A shader on Android 13+; Android 12 keeps the older ribbon of thin lines with bokeh.
- **Pull down to search**: pulling down from the top of the list opens the search island over a
  veil (#F1F5FF at 96%).
- **Landscape**: Home stays portrait. Turned sideways, the icon faces turn a quarter turn on the
  firm spring while the grid, bar and page dots keep their positions, so the icons read upright
  without a re-layout.
- **Under the header**: pages run up under the category bar instead of stopping at it. Bubbles
  that scroll up past the first row's place cross-fade (over 24) into a blurred copy (radius 12)
  that thins out towards the top, so they go under the bar, Unread's "12 unread · Mark all read"
  row like frosted glass, not a hard cut (`Modifier.edgeBlur`).

## Pages

| Page | What's on it |
|---|---|
| All | Every app, bubbles from y 118, paged vertically |
| Unread | "12 unread" + **Mark all read**, the apps with notifications, and the reverse sheet (below). Only exists while something is unread |
| Unread (all read) | Not used any more: when everything is read, the sheet drops, the pager slides back to All, and the Unread page and chip are removed until something new arrives |
| Space (Listen) | Tinted wallpaper (#FFF4F0 → #FFD3E0) and the space's apps, from the same top as All |
| Search | Island (369 × 164, radius 34): query, Auto / Web / Ask switch, top hit with actions. Then app pills, Ask card, web rows and the keyboard |

## Reverse sheet (Unread)

- The home page is a card (radius 44, 590 tall) lifted off the bottom of the screen.
  Notifications sit outside it, on black (#05070D) underneath.
- Rows are 64 tall: a 40 sphere, sender (white 13.5 / 600), message (#9AA3BD 12.5), time
  (#5D6680 11) and a blue unread dot.
- At most 3.5 rows show. The half row fades into black to show that the list scrolls, and a thin
  scroll thumb sits at the right edge.
- When everything is read, the sheet goes away, the card fills the screen again, and Unread leaves
  the pager and the category bar.

## Components (Design System page)

- Bubble: Default, Badge, New and Selected
- Sphere: 40 and 28
- Status bar
- Category bar: All, Unread and Space
- Summary row, Now playing strip, Page dots
- Notification row and Notification sheet
- Search island, Glass pill, App switch, Ask orb

The screens are drawn as plain layers, not instances: each bubble needs its own glyph and
colours.

## Tokens

The Vita colours are the `vita/…` group in `design/tokens/Color/*.tokens.json`, the Color
variables in `phone2.fig`, and `VitaColors` (`Phone2.vita`) in `designsystem/`. Gradients are a
`start` / `end` pair (`vita/wallpaper/start` → `vita/wallpaper/end`). Sizes and the layout numbers
above are `size/…` (`Size.kt`), and motion is `motion/…` (see `motion.md`).

## Build notes

- Bubbles show the real app icon full-bleed in the sphere (adaptive icon layers, or a legacy icon
  on white), with the gloss, rim and depth on top. The fig's glyph-on-brand-gradient bubbles stay
  as the reference look.
- Apps go into spaces from a hand-made package map, then Android's `ApplicationInfo.category`.
  Apps that match neither only show in All.
- Unread reads the phone's real notifications through `Phone2NotificationListener` into
  `LiveNotifications` (a `NotificationSource`), once notification access is on. Ongoing ones
  (music, calls, downloads), group summaries and phone2's own are left out. A notice is unread
  until it's read in phone2 or cleared from the shade; history keeps the last 200 in memory, so a
  launcher restart starts it again from what's in the shade. Tapping a notice opens what the
  notification opens while it's still in the shade, else the app.
- Search modes: **Auto** reads the query. A link (`example.com`) opens; a question (ends in "?",
  starts with what / how / can / write…, or 5+ words) goes to Ask; a one- or two-word query that
  starts an app's name (or a word in it) opens the app; anything else is a web search. **Web**
  always hands the query to the browser (`ACTION_WEB_SEARCH`) and **Ask** always to the default
  assistant (`ACTION_ASSIST`). A "↵" marks the row Enter will use. Web and Ask show only their row.
- The switch's thumb slides between modes (`spring/firm`), and can be dragged across them. The island has no orb; the Ask card keeps it.
- The top hit presses like a pill (scales on `spring/bouncy`), with no grey press highlight; so do
  its action chips.
- **Kept query**: closing search without using it (tapping outside, Back, Home) keeps the query
  and mode for a minute (`SearchMemory.KEEP_MS`), in case it was an accident; reopening within
  that brings them back with the cursor at the end. Opening an app, a link, a web search or Ask
  clears them.
- Long-press a bubble to open its system actions (App info, Notifications, Play Store, Uninstall) in the orbit; see app-space.md.
- The bubble's gloss is an oval (x .2d, y .07d, .6d × .34d) so it stays inside the rim; the fig's
  wider stadium gets cut by the circle on a real screen.
- Search motion: the hint in the empty field rolls through "Search apps / Ask anything / Open a
  website / Search the web"; the island grows and shrinks with its content; the top hit slides to
  the next app as you type; app pills pop in one by one; the Ask and Web sections stagger in and
  fold away when you switch to Web or Ask; Auto shows a glyph for its pick; the "↵" pops onto the
  row Enter will use.
