# phone2

An Android launcher, built in Kotlin and Jetpack Compose, with its design system designed in
[OpenPencil](https://openpencil.dev) in the same repo.

```
launcher/       the launcher app (:launcher)
designsystem/   Compose theme, tokens and components (:designsystem)
design/         phone2.fig, design tokens, specs, OpenPencil MCP tools
```

## Build

Needs JDK 17+ and the Android SDK (compileSdk 37, minSdk 31).

```sh
./gradlew :launcher:installDebug
```

Then press Home and choose **phone2** as the default home app.

## Release

Releases are minified and signed with the release key: see [`docs/signing.md`](docs/signing.md)
for making it, where it's stored and how to get it back on a new machine. Then on `main`:

```sh
scripts/release.sh 0.3 "Release notes"
```

Installed launchers update themselves from the latest GitHub release, but only to an APK signed
with the same key as the installed one, so keep the keystore and its passwords backed up.

## Design

Open `design/phone2.fig` in OpenPencil. Tokens in `design/tokens/` are mirrored in
`designsystem/`; see [`design/README.md`](design/README.md).

## Customization

Settings › Look and feel holds the wallpaper picker, the ambient-drift switch and the icon style
(Original, Themed, Frutiger Aero). Settings › Gestures holds the five gesture switches. Saved bubble
order lives in the same preferences as everything else. See [`CHANGELOG.md`](CHANGELOG.md) for the
full list of changes in this fork.

## Performance

The wallpaper's drifting specks are canvas draws, not a per-pixel shader loop, and the ambient drift
is capped at 30 fps so high-refresh screens don't repaint the full-screen shader on every UI frame.
