# lowstream

A no-account Android video client built with Kotlin, Jetpack Compose, and Media3. It extracts YouTube streams directly through NewPipeExtractor without Google API keys, ads, telemetry, or cloud backups.

| Feed (Light) | Feed (Dark) | Search | Audio Player |
|---|---|---|---|
| ![Feed in warm archival light](docs/feed-light.png) | ![Feed in matte dark void](docs/feed-dark.png) | ![Search results](docs/search-dark.png) | ![Audio player](docs/audio-dark.png) |

## Interface

Two base polarities plus six curated architectural palettes (**Editorial**, **Pure Void**, **Shinonome**, **Sumi**, **Koke**, **Aizome**) and six restrained accent-dot overrides (**Auto**, **Coral**, **Mono**, **Lavender**, **Amber**, **Sage**) replace Material You dynamic color, following system theme by default with smooth 180ms transitions:

| Token | Light | Dark |
|---|---|---|
| Surface | `#f7f6f2` | `#0e0f10` |
| Soft | `#efeee8` | `#161718` |
| Ink | `#161614` | `#eceae3` |
| Muted | `#6b685f` | `#8f8c84` |
| Rule | `#dcdad2` | `#232422` |
| Accent | `#e05a34` | `#ff734c` |

UI copy uses Inter (400 / 600 / 700, tight `-0.03em` display tracking) and timestamps, sizes, and metadata use JetBrains Mono (400 to 600) with tabular numerals. Both font families are bundled under `app/src/main/res/font/`. `home`, `search`, and `saved` sit in a pure typographic bottom bar with a single Shinonome dawn-coral active dot, paired with a full-bleed hero frame and clean dividerless video rows. Touch targets are at least 48dp, press feedback is a flat 8% ink overlay with a 1.5% depress and ripples disabled, and motion uses a single `130–220ms` damped ease-out curve that collapses under system reduced-motion settings.

## Screens & Features

1. **Feed:** Top (confidence-scaled on-device taste feed with diversity protection, followed-creator & related-creator blending, and **Not interested** hiding + negative signals), **Following** (inline local creator avatar filter strip & uploads grouped by date — no account required), Podcasts, Essays, Coding, Music, Gaming, Tech, Science, and Film tabs, pull-to-refresh, continue watching strip, offline banner, and row overflow (`⋮`) + long-press actions (including one-tap Follow creator).
2. **Search:** Quiet hairline search bar, quick topic links, Videos / Channels (with inline Follow) / Long-form filters, paginated results.
3. **Following:** Full-screen creator avatar strip and uploads grouped by local date.
4. **Channel:** `Videos`, `Playlists`, and `About` tabs with local Follow toggle.
5. **Player:** 16:9 Media3 surface, low-latency streaming (HTTP/2 `OkHttpDataSource`, anti-throttling chunked `googlevideo.com` range loading, 100 MB LRU disk cache, 400ms initial buffer, 15s RAM back-buffer, `CLOSEST_SYNC` instant seeks, hardware `avc1` priority, Auto adaptive quality, multi-item stream prefetching, and isolated seek-bar ticks for jank-free scrolling), double-tap ±10s seek, vertical swipe-down-to-collapse with haptics, chapter-notched seek bar, quick speed / captions / quality / audio controls, HD offline download, Save sheet, **Comments & threaded replies**, Chapters, expandable Description, **Up Next / Related** videos, immersive landscape fullscreen, and Picture-in-Picture.
6. **Playback settings:** Tabbed speed (`0.5×`–`2.0×`), resolution, original and dubbed audio tracks, TTML/WebVTT captions, background audio, and SponsorBlock toggle.
7. **Audio player:** Full-color artwork, 10s skip, timestamp bookmarking, swipe-down-to-collapse, Up Next peek.
8. **Up Next queue:** Reorder, remove, and remaining time readout.
9. **Saved & Downloads:** Recent history strip with progress rules, HD/audio offline files, Watch Later, local Playlists, Audio Bookmarks, storage bar.
10. **Settings:** Preferred quality, background audio, SponsorBlock toggle, customizable Appearance (System/Light/Dark + 6 palettes + 6 accent dots + live preview), history reset, and cache clear.
11. **Deep links & Lock-screen controls:** Opens validated `youtube.com`, `m.youtube.com`, `music.youtube.com`, and `youtu.be` video (with `t=` timestamps), channel, and playlist links directly; exposes lock-screen/notification Media3 controls.

## Reliability & Privacy

- **Automatic stream fallback:** If a separate video+audio `MergingMediaSource` fails (HTTP 403, timeout, or decoder error), playback automatically falls back to HLS (with the original or selected audio language pinned) and then to the best muxed stream before surfacing a calm, specific error with one-tap Retry.
- **HD offline downloads:** `DownloadWorker` downloads separate HD video + original audio tracks and muxes them locally via Android's `MediaMuxer` (falling back to muxed streams when needed), with atomic `.part` writes and `MediaExtractor` track verification.
- **Original audio priority:** Defaults to the video's original track rather than device-locale auto-dubs; dubs remain selectable in Playback settings.
- **Privacy-preserving SponsorBlock:** Queries SponsorBlock's k-anonymous 4-character SHA-256 hash-prefix endpoint (`/api/skipSegments/{prefix}`) and filters locally instead of sending plaintext video IDs.
- **Local-only data:** Zero Google account, zero analytics, zero tracking headers, `android:allowBackup="false"` with explicit cloud-backup/device-transfer exclusion rules, strict UID enforcement on `PlayerService` custom commands, and allowlisted deep-link URL validation.

## Stack and Layout

```text
app/src/main/kotlin/dev/lowstream/app/
  model/       immutable models, fallback & download selection, error classification,
               deep-link parser, TasteProfile, formatters
  data/
    extractor/ NewPipeExtractor wrapper (with stream cache/prefetch & comments), OkHttp downloader, k-anonymous SponsorBlock client
    db/        SQLiteOpenHelper schema, DatabaseLogic, Flow-backed LocalRepository
    prefs/     SharedPreferences store (defaults to ThemeMode.SYSTEM)
  playback/    Media3 MediaSessionService (tuned LoadControl) and fallback-aware PlaybackController
  download/    WorkManager foreground DownloadWorker with local MediaMuxer HD muxing
  ui/
    AppRoot.kt, SubRouteHost.kt, SystemBarsController.kt, VideoActionSheet.kt
    theme/     light/dark tokens, bundled fonts, flat press indication, reduced-motion support
    components/ shared masthead, chips, hairline rules, seek bar, icons, media rows
    feed/ search/ subs/ channel/ player/ saved/ settings/
```

Dependencies stay minimal:

- Kotlin `2.3.20`, AGP `9.0.1`, `minSdk 26`, `targetSdk 36`
- Jetpack Compose BOM `2026.03.01`
- Media3 `1.9.0` (ExoPlayer, HLS, DASH, MediaSession, UI)
- `NewPipeExtractor v0.26.5` with `desugar_jdk_libs_nio 2.1.5` (pinned here because `v0.27.2` ships Kotlin `2.5.0` metadata incompatible with Kotlin `2.3.20`)
- Coil 3 `3.3.0` (shared `OkHttpClient` + bounded memory/disk cache), OkHttp `4.12.0`, WorkManager `2.11.0`, `kotlinx-serialization-json 1.8.1`

Local storage uses Android's built-in `SQLiteOpenHelper` wrapped in `StateFlow` rather than Room/KSP, wired manually through `AppContainer` with no DI framework.

## Build & Verify

Requires JDK 17+ and Android SDK 36.

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
# With an emulator or device connected
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On Windows PowerShell, use `.\gradlew.bat`.

Release builds enable R8 code shrinking and resource shrinking with `app/proguard-rules.pro` rules for NewPipeExtractor/Rhino, Media3, and `kotlinx-serialization`.

## Caveats

- YouTube changes break unofficial extractors periodically; update `newpipeExtractor` in `gradle/libs.versions.toml` when extraction fails.
- Intended for personal sideloaded use.
- Playback progress updates on its own `StateFlow` (`PlaybackProgress`) and `EditorialBottomBar` reads pager offset only inside `drawBehind`, keeping browsing and swiping free of unnecessary recompositions.
