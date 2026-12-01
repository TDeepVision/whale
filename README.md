# Whale

Open-source Android media downloader. Paste a link, pick a format, and Whale downloads video or audio with
[yt-dlp](https://github.com/yt-dlp/yt-dlp), or with a built-in multi-connection Rust engine when the link is a plain file.
The UI is Jetpack Compose with Material 3 and is designed after [Seal](https://github.com/JunkFood02/Seal).
English and Arabic (RTL) are supported.

> Status: early (`0.1.0`). Whale is not on Google Play or F-Droid. Release builds from this repository are signed with the
> debug key unless you configure your own (see [Release builds](#release-builds-and-signing)).

## Features
- **Any site yt-dlp supports**: look up a link, choose video, audio or both, quality, codec and container, subtitles, and a clip range.
- **Playlists**: choose which items to download.
- **Direct file links**: probed in parallel with the yt-dlp lookup and downloaded by the Rust engine
  (multiple HTTP range connections, pause/resume that survives app restarts, SQLite resume state).
- **Fast large streams**: 4K YouTube streams are fetched in 10 MiB pieces over several connections
  (see [docs/PERFORMANCE.md](docs/PERFORMANCE.md) for measurements).
- **Queue and history**: foreground-service downloads with notifications, history search and filters, export and import of history.
- **Settings**: download folders per type, formats, subtitles, network limits, cookies (WebView login or Netscape import),
  custom yt-dlp command templates, theme (dynamic color, palettes), language.
- **Privacy mode** and no analytics. The app requests only `INTERNET`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`
  (data sync) and `POST_NOTIFICATIONS`.

## Architecture
```
Compose UI (ui/feature/*)  ->  ViewModels (Hilt)  ->  core/download (DownloadManager, MediaInfoFetcher, queue)
                                                         |-- core/ytdlp   yt-dlp via youtubedl-android (process per call)
                                                         |-- com.whale.rust (UniFFI bindings)  ->  rust_core (Tokio)
                                                         `-- data/*       Room, DataStore settings, SAF / MediaStore storage
```
- `app/`: Kotlin app (`core`, `data`, `domain`, `ui`, `di`). Single Gradle module `:app`.
- `rust_core/`: `DownloadEngine`, a Rust crate exposed to Kotlin through UniFFI proc-macros (`probe`, `download`, `pause`,
  `discard`, `list_resumable`). Built as `librust_core.so` for the four Android ABIs. It uses reqwest with rustls on HTTP/1.1
  (so chunk workers get separate TCP connections), `rusqlite` (bundled) for resume state, and Tokio.
- Kotlin bindings (`com.whale.rust`) are generated at build time from the host build of the crate, never checked in.
- `docs/rust-engine-design.md` describes the engine; `docs/PERFORMANCE.md` the yt-dlp speed work.
  `docs/superpowers/` holds historical design specs and implementation plans.
- `re/`: scaffolding for the author's reverse-engineering workflow (`re/targets/` is git-ignored).

## Requirements
| Tool | Version |
|---|---|
| JDK | 17 or newer (the build is verified with JDK 21) |
| Android SDK | `compileSdk` 37, `minSdk` 29 |
| Android NDK | `30.0.16248370` (pinned in `app/build.gradle.kts`) |
| Rust | stable with `rust-version = 1.100` (edition 2024), plus the Android targets for your ABIs: `rustup target add aarch64-linux-android armv7-linux-androideabi i686-linux-android x86_64-linux-android` |
| cargo-ndk | `cargo install cargo-ndk` |

Create `local.properties` (git-ignored) with your SDK path:
```properties
sdk.dir=C\:\\Users\\you\\AppData\\Local\\Android\\Sdk
```

## Build
```powershell
.\gradlew.bat assembleDebug        # debug APK (applicationId com.tdeepvision.whale.debug)
.\gradlew.bat assembleRelease      # minified, resource-shrunk APKs per ABI plus a universal APK
```
APKs land in `app/build/outputs/apk/<buildType>/`. Gradle runs `cargoNdkBuild` and `uniffiBindings` automatically, so the
first build compiles the Rust crate for every ABI and is slow.

On Linux and macOS use `./gradlew` with the same tasks.

### Release builds and signing
The application id is `com.tdeepvision.whale` (`.debug` suffix for debug builds). The Kotlin package is still `com.whale.app`.

Release signing is read from `keystore.properties` in the repo root (copy `keystore.properties.example`) or from the
environment variables `WHALE_KEYSTORE_FILE`, `WHALE_KEYSTORE_PASSWORD`, `WHALE_KEY_ALIAS` and `WHALE_KEY_PASSWORD`.
Create a key with `keytool -genkeypair -v -keystore release.jks -alias whale -keyalg RSA -keysize 4096 -validity 10000`.
Without all four values the release build falls back to the debug key, which is fine for local testing and not for
distribution. `*.jks`, `*.keystore` and `keystore.properties` are git-ignored; keep a backup of the keystore, because
updates must be signed with the same key.

R8 is on with obfuscation disabled (`app/proguard-rules.pro`): yt-dlp's library creates classes by reflection and breaks
when renamed, and the UniFFI/JNA bindings are kept whole. After changing dependencies or keep rules, smoke-test the release
APK on a device.

## Test
```powershell
.\gradlew.bat test                 # JVM unit tests
.\gradlew.bat lint                 # Android lint
cd rust_core
cargo test
cargo clippy --all-targets -- -D warnings
```
`app/src/androidTest` holds instrumented tests. They need a device or emulator and write to its app data, so run them on a
throwaway emulator, not on a device whose app data you want to keep.

## Third-party code and licenses
Whale is licensed under the **GNU GPL v3.0** (see [LICENSE](LICENSE)). It adapts parts of Seal (GPL-3.0) and bundles
yt-dlp, FFmpeg and aria2 through youtubedl-android. Details and attributions are in [NOTICE.md](NOTICE.md).

## Contributing
1. Fork and branch from `main`.
2. Run `.\gradlew.bat test lint` and, for Rust changes, `cargo test` and `cargo clippy` before opening a PR.
3. Add dependencies through `gradle/libs.versions.toml`, never as hardcoded versions in module build files.
4. Add strings to both `values/` and `values-ar/`.
5. Never commit keystores, `local.properties`, tokens, downloaded media or personal data.

Please download only content you have the right to download. You are responsible for complying with the terms of the sites
you use and with copyright law.
