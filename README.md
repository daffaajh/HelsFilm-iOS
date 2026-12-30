# HelsFilm iOS

**HelsFilm for iOS** (`v1.04.01`) — streaming client built with **Compose Multiplatform** and native **AVKit / AVPlayer** playback.

- **Version:** `1.04.01` (build `5`)
- **Bundle ID:** `com.helsfilm.app`
- **Platforms:** iOS 15.0+ (iPhone & iPad)
- **Languages:** Kotlin (shared UI + networking + download engine) and Swift (iOS host)

## Features

- **Streaming & Discovery:** Home feed, search, detail pages, seasons & episodes, watch history, and cross-device sync via `https://helsfilm-api.backend.nyc.boxd.sh`.
- **Native AVPlayer:** Picture-in-Picture, landscape fullscreen, double-tap seek (`-10s` / `+10s`), swipe brightness & volume, long-press `2x`, playback speed (`0.5x`–`2x`), screen lock, auto-next episode, and background audio.
- **Unified Kualitas Video:** Single quality selector listing `Auto` (when an adaptive stream is present) and only the real playable resolutions from available streams or HLS variants, sorted highest to lowest.
- **Subtitles & Sync:** SRT / VTT / ASS parsing, customizable font size, weight, color, background opacity, vertical position, smooth `100ms` position polling, and quick `-0.5s` / `-0.1s` / `+0.1s` / `+0.5s` / `Reset` timing offset controls.
- **TV Pairing, Remote TV & Handoff:** QR-based TV pairing (`helsfilm://pair`), HelsFilm Plus plan & voucher redemption (`HELS-XXXX-XXXX`), active playback display + Mini Remote TV (*Play/Pause, -10s, +10s, Prev Ep, Next Ep*), and direct **Putar di TV** handoff to online TV devices.
- **Watch Party & Watchlist Updates:** Host Watch Party rooms (Plus) or join via 6-character code (all plans) with realtime Play/Pause/Seek sync, plus **EP BARU** badges on synced Watchlist titles when newer episodes are available.
- **Offline Downloads:** Single-episode downloads free for all plans with HTTP Range resume, HLS segment downloads, subtitle sidecars, background `NSURLSession` transfers, plus **Unduh 1 Season** and **Smart Downloads (Wi-Fi)** for Plus.

## Architecture

```
composeApp/src/
  commonMain/   Shared Compose UI, providers, player logic, download engine, backend client
  iosMain/      AVPlayer, DoH CONNECT proxy, Keychain/NSUserDefaults, POSIX file IO
  desktopMain/  Desktop preview target
  desktopTest/  JVM unit tests
iosApp/         Swift host, Info.plist, Assets.xcassets, XcodeGen project.yml
```

## CI & Releases

Pushing to `main` runs `.github/workflows/ios-build.yml`:
- **`build-ipa` (`macos-15`):** Generates `HelsFilm.xcodeproj` via XcodeGen, builds and verifies `HelsFilm-v1.04.01-unsigned.ipa`, publishes to GitHub Release `v1.04.01`, and runs an iOS Simulator launch smoke test.
- **`jvm-tests` (`ubuntu-latest`):** Compiles the desktop target and runs offline JVM unit tests (`:composeApp:desktopTest`).
