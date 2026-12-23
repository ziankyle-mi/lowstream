# lowstream

A no-account Android video client built with Kotlin, Jetpack Compose, and Media3. It extracts YouTube streams directly through NewPipeExtractor without Google API keys, ads, or account tracking.

| Feed (Light) | Feed (Dark) | Search | Audio Player |
|---|---|---|---|
| ![Feed in warm archival light](docs/feed-light.png) | ![Feed in matte dark void](docs/feed-dark.png) | ![Search results](docs/search-dark.png) | ![Audio player with crop marks](docs/audio-dark.png) |

## Interface

Two fixed palettes replace Material You dynamic color:

| Token | Warm Archival Light | Matte Dark Void |
|---|---|---|
| Surface | `#f7f6f2` | `#0e0f10` |
| Soft | `#efeee8` | `#161718` |
| Ink | `#161614` | `#eceae3` |
| Muted | `#6b685f` | `#8f8c84` |
| Rule | `#dcdad2` | `#262725` |

UI copy uses Inter (400 to 700) and timestamps, sizes, and section labels use JetBrains Mono (400 to 600) with tabular numerals. Both font families are bundled under `app/src/main/res/font/`. Rows use 1dp hairline rules instead of cards, touch targets are at least 48dp, and press feedback is a flat 8% ink overlay with ripples disabled.

## Screens

1. Feed (category chips, hero item, video list, offline banner)
2. Search (`Videos`, `Channels`, `Long-form` filters)
3. Subscriptions (channel strip, Today and This Week groups)
4. Channel (`Videos`, `Playlists`, `About`)
5. Player (16:9 Media3 surface, seek bar with chapter haptics, speed/quality/audio-only/download/save strip, immersive landscape fullscreen, PiP)
6. Playback settings sheet
7. Audio player (grayscale art with crop marks, 10s skip, timestamp bookmarking, Up Next peek)
8. Up Next queue (reorder and remove)
9. Saved (recent history strip with progress rules, Downloads, Watch Later, Playlists, Audio Bookmarks, storage bar)
10. Downloads (offline playback list)
11. Settings (quality, background audio, SponsorBlock toggle, theme, OPML export, cache clear)
12. Lock-screen and notification media controls

## Stack and Layout

```text
app/src/main/kotlin/dev/lowstream/app/
  model/       data classes and formatters
  data/
    extractor/ NewPipeExtractor wrapper, OkHttp downloader, SponsorBlock client
    db/        SQLiteOpenHelper schema and Flow-backed repository
    prefs/     SharedPreferences store
  playback/    Media3 MediaSessionService and PlaybackController
  download/    WorkManager foreground download worker
  ui/
    theme/     light/dark tokens, bundled fonts, flat press indication
    components/ shared top bar, chips, hairline rules, seek bar, icons
    feed/ search/ subs/ channel/ player/ saved/ settings/
```

Dependencies stay minimal:

- Kotlin `2.3.20`, AGP `9.0.1`, Gradle `9.1.0`, `minSdk 26`, `targetSdk 36`
- Jetpack Compose BOM `2026.03.01`
- Media3 `1.9.0` (ExoPlayer, HLS, DASH, MediaSession, UI)
- `NewPipeExtractor v0.26.5` with `desugar_jdk_libs_nio 2.1.5` (pinned here because `v0.27.2` ships Kotlin `2.5.0` metadata incompatible with Kotlin `2.3.20`)
- Coil 3 `3.3.0`, OkHttp `4.12.0`, WorkManager `2.11.0`, `kotlinx-serialization-json 1.8.1`

Local storage uses Android's built-in `SQLiteOpenHelper` wrapped in `StateFlow` rather than Room/KSP, wired manually through `AppContainer` with no DI framework.

## Build

Requires JDK 17+ and Android SDK 36.

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On Windows PowerShell, use `.\gradlew.bat assembleDebug`.

Release builds enable R8 with `app/proguard-rules.pro` rules for Rhino JS inside NewPipeExtractor.

## Design Source

The original HTML/CSS mockup lives in `mockup/` (`mockup/index.html`, `mockup/style.css`). It defines the layout, proportions, and token values used by the Compose screens.

## Caveats

- YouTube changes break unofficial extractors periodically; update `newpipeExtractor` in `gradle/libs.versions.toml` when extraction fails.
- Intended for personal sideloaded use.
- Manual device checks still pending: TalkBack pass across all screens, 200% font scale, airplane-mode download playback, and signed release builds.
