# Whale

Open-source Android media downloader built with Jetpack Compose and Material 3 (inspired by [Seal](https://github.com/JunkFood02/Seal)), pairing [yt-dlp](https://github.com/yt-dlp/yt-dlp) with a built-in multi-connection Rust download engine (`Tokio` + `UniFFI`). Supports English and Arabic (RTL).

- **Repository:** https://github.com/TDeepVision/whale
- **Releases:** https://github.com/TDeepVision/whale/releases
- **Issues:** https://github.com/TDeepVision/whale/issues
- **Maintainer:** TDeepVision

> **Status:** `v0.1.0` initial open-source release. Distributed exclusively via [GitHub Releases](https://github.com/TDeepVision/whale/releases) (not on Google Play or F-Droid).

## Core Features

- **Site & Format Selection (`yt-dlp`):** Fetch media metadata and choose video, audio-only, or combined streams with explicit quality, codec, container, subtitle, and clip range controls.
- **Playlists:** Select and queue individual items from playlists.
- **Multi-Connection Rust Engine:** Direct file links use HTTP range workers in Rust with SQLite-backed pause/resume across app restarts. Large and 4K YouTube streams go through `yt-dlp`, fetched in 10 MiB pieces over several parallel connections (see `docs/PERFORMANCE.md`).
- **Queue & History:** Foreground-service execution with notifications, search/filters, and history import/export.
- **Configuration:** Per-type output folders, network limits, cookies (WebView sign-in or Netscape file import), custom `yt-dlp` templates, dynamic Material 3 themes, and English/Arabic (RTL) UI.
- **Zero Telemetry:** No analytics or tracking. Permissions are strictly limited to `INTERNET`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE` (`dataSync`), and `POST_NOTIFICATIONS`.

## Architecture

```text
Compose UI (ui/feature/*)
  └── ViewModels (Hilt)
        └── core/download (DownloadManager, MediaInfoFetcher, Queue)
              ├── core/ytdlp      yt-dlp via youtubedl-android
              ├── com.whale.rust  Generated UniFFI bindings ──▶ rust_core (Tokio)
              └── data/*          Room, DataStore, SAF / MediaStore
```

- `app/`: Single `:app` Gradle module (`applicationId = "com.tdeepvision.whale"`, Kotlin package `com.whale.app`).
- `rust_core/`: Rust crate (`DownloadEngine`) exposing `probe`, `download`, `pause`, `discard`, and `list_resumable` via UniFFI, built as `librust_core.so` (`reqwest` + `rustls` HTTP/1.1 range workers, bundled `rusqlite`, `Tokio`).
- `docs/`: Technical specs (`docs/rust-engine-design.md`, `docs/PERFORMANCE.md`).
- UniFFI Kotlin bindings (`com.whale.rust`) are generated at build time and never committed.

## Requirements & Setup

| Component | Requirement |
| --- | --- |
| **JDK** | 17+ (verified on JDK 21) |
| **Android SDK** | `compileSdk` 37, `minSdk` 29 |
| **Android NDK** | `30.0.16248370` |
| **Rust** | `1.100` / stable (`edition = 2024`) |
| **`cargo-ndk`** | Latest (`cargo install cargo-ndk`) |

1. **Install Rust Android targets:**

   ```bash
   rustup target add aarch64-linux-android armv7-linux-androideabi i686-linux-android x86_64-linux-android
   cargo install cargo-ndk
   ```

2. **Configure `local.properties`** (git-ignored) at the repository root:

   ```properties
   sdk.dir=C\:\\Users\\<user>\\AppData\\Local\\Android\\Sdk
   ```

## Build & Signing

```powershell
.\gradlew.bat assembleDebug      # Debug APK (com.tdeepvision.whale.debug)
.\gradlew.bat assembleRelease    # Release APKs per ABI + universal APK
```

*(Use `./gradlew` on Linux/macOS. Outputs are written to `app/build/outputs/apk/<buildType>/`.)*

### Release Signing Rules

- Release builds read signing credentials from `keystore.properties` (see `keystore.properties.example`) or environment variables: `WHALE_KEYSTORE_FILE`, `WHALE_KEYSTORE_PASSWORD`, `WHALE_KEY_ALIAS`, and `WHALE_KEY_PASSWORD`.
- Generate a release keystore if building your own distribution:

  ```bash
  keytool -genkeypair -v -keystore release.jks -alias whale -keyalg RSA -keysize 4096 -validity 10000
  ```

- Without signing credentials, Gradle falls back to the debug key for local testing only.
- **Strict Rule:** Never commit `*.jks`, `*.keystore`, `keystore.properties`, or `local.properties`. Keep an offline backup of your keystore; Android requires updates to use the exact same signing key.
- R8 resource shrinking is enabled with obfuscation disabled (`app/proguard-rules.pro`) to preserve `yt-dlp` reflection and UniFFI/JNA bindings.

## Verification & Testing

```powershell
.\gradlew.bat test               # JVM unit tests
.\gradlew.bat lint               # Android Lint
cd rust_core && cargo test && cargo clippy --all-targets -- -D warnings
```

- Instrumented tests (`app/src/androidTest`) modify app storage; run them only on a disposable emulator or test device.

## License & Attribution

- Licensed under **GNU GPL v3.0** ([LICENSE](LICENSE)).
- Adapts UI/workflow patterns from [Seal](https://github.com/JunkFood02/Seal) (GPL-3.0) and bundles `yt-dlp` / `FFmpeg` via `youtubedl-android`. See [NOTICE.md](NOTICE.md).

## Contributing

We welcome any developer who wants to collaborate with the team to accelerate, develop, and polish **Whale**.

1. **Fork and branch from `main`**, keeping each pull request focused and well-scoped.
2. All JVM tests, Android Lint, `cargo test`, and `cargo clippy` checks must pass before merging.
3. Declare dependencies exclusively in `gradle/libs.versions.toml` and localize all UI strings in both `values/` and `values-ar/`.
4. Never commit keystores, credentials, local paths, or media files.

> **Legal Notice:** Download only content you own or have explicit permission to download, in compliance with applicable copyright laws and platform terms.