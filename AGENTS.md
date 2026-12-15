# phone2

An Android home-screen launcher, with its design system kept beside the code.

## Layout

- `launcher/` — the launcher app (`:launcher`, Kotlin + Jetpack Compose). Package
  `hrln.interactive.phone2.launcher`, application id `hrln.interactive.phone2`. `MainActivity` is
  registered for the `HOME` intent.
- `designsystem/` — Android library (`:designsystem`): `Phone2Theme`, colour, spacing and type
  tokens, shared components. The launcher uses only these, never raw colours or dp literals.
- `design/` — the OpenPencil design file (`phone2.fig`), DTCG tokens, specs, and the MCP helper
  scripts. See `design/README.md`.
- `.agents/skills/openpencil/` — load this skill before driving OpenPencil.

## Rules

- Token names match across `design/tokens/`, the variables in `phone2.fig`, and `designsystem/`.
  Change all three together.
- New UI: write `design/specs/<surface>.md`, then draw it in `phone2.fig`, then build it.
- Don't commit `design/phone2.fig` changes the user didn't ask for.

## Gestures and customization

- Gesture switches in `LauncherSettings` gate the handlers in `HomeScreen`. A pointer handler that
  only observes must not consume changes; the pager and bubbles keep their own gestures.
- Saved bubble order is a comma-separated list of app keys in `appOrder`. New apps sort after it by
  label; never write raw dp literals for gesture thresholds, use `Spacing`.
- The wallpaper shader must not contain per-pixel loops. Specks are drawn on the canvas, and the
  drift state advances at `WALLPAPER_FPS`, not at display refresh rate.

## Commands

- Build: `./gradlew :launcher:assembleDebug`
- Install on a device or emulator: `./gradlew :launcher:installDebug`, then pick phone2 as the
  default home app.
- Release: `scripts/release.sh <version> ["notes"]` on `main`. Installed launchers update themselves
  from the latest GitHub release (`Updater.kt`), so every release must be signed with the same release
  key (`docs/signing.md`: `~/keys/phone2-release.jks`, password in the Keychain). Never commit
  the keystore or its password.
- OpenPencil: `node design/tools/mcp.mjs --list`, `node design/tools/save.mjs`,
  `bash design/tools/recover.sh`.
