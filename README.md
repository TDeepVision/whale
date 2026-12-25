<div align="center">

<img src="branding/whale-icon-rounded.png" width="170" alt="Whale app icon">

# Whale

**Fast, private video and audio downloads for Android.**<br>
The site support of `yt-dlp`, with a download engine written in Rust.

[![Release](https://img.shields.io/github/v/release/TDeepVision/whale?label=release)](https://github.com/TDeepVision/whale/releases/latest)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Rust](https://img.shields.io/badge/Rust-2024-B7410E?logo=rust&logoColor=white)](https://www.rust-lang.org)

[**Download**](https://github.com/TDeepVision/whale/releases/latest) · [Screenshots](#-screenshots) · [Features](#features) · [Performance](#performance) · [Build](#build-from-source) · [Report an issue](https://github.com/TDeepVision/whale/issues)

</div>

---

Paste or share a link, choose a format, and Whale does the rest. `yt-dlp` works out what a site offers, and Whale's own Rust engine downloads the media files. There are no ads, no analytics and no tracking.

## 📱 Screenshots

<p align="center">
  <img src="docs/screenshots/home.png" width="30%" alt="Home screen during a download">
  &nbsp;
  <img src="docs/screenshots/configure.png" width="30%" alt="Settings before a download: type, format and extras">
  &nbsp;
  <img src="docs/screenshots/format-selection.png" width="30%" alt="Format selection with quality and size">
</p>

<p align="center">
  <img src="docs/screenshots/queue.png" width="30%" alt="Queue with speed, time left and pause">
  &nbsp;
  <img src="docs/screenshots/downloads.png" width="30%" alt="Finished downloads filtered by site">
  &nbsp;
  <img src="docs/screenshots/custom-command.png" width="30%" alt="Custom yt-dlp command templates">
</p>

<p align="center">
  <img src="docs/screenshots/look-and-feel-dark.png" width="30%" alt="Look and feel in the dark theme">
  &nbsp;
  <img src="docs/screenshots/look-and-feel-light.png" width="30%" alt="Look and feel in the light theme">
  &nbsp;
  <img src="docs/screenshots/settings.png" width="30%" alt="Settings">
</p>

<p align="center"><sub>Films shown: open movies by <a href="https://video.blender.org">Blender</a>.</sub></p>

## Features

**Downloading**

- Video and audio from YouTube, TikTok, X and [every other site `yt-dlp` supports](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md).
- Choose quality, codec, container, audio tracks and subtitles, or save only a clip.
- Playlists, SponsorBlock, cookies for sites that need an account, and your own `yt-dlp` command templates.

**Rust engine**

- Downloads direct media files and plain file links over several connections, adding more only while they make the download faster.
- Pause and resume. Progress is saved as it downloads, so it survives a lost Wi-Fi connection and closing the app.
- Files under 10 MB use a single connection, so no mobile data is wasted on splitting them.
- Streams the engine does not handle, such as HLS and live video, go through `yt-dlp` automatically.

**Interface**

- Inspired by [Seal](https://github.com/JunkFood02/Seal), built with Jetpack Compose and Material 3.
- Monet dynamic color, dark theme, download queue and searchable history.
- English and Arabic, with a full right-to-left layout.

## Performance

Medians on a Galaxy S24 Ultra over the same Wi-Fi, comparing `yt-dlp` alone with the Rust engine in Whale 1.0:

| Download | Measure | `yt-dlp` only | Whale 1.0 |
| --- | --- | ---: | ---: |
| **X**, 1080p, 21 MB | First data | 1.7 s | **0.2 s** |
| | Total time | 3.9 s | **1.9 s** |
| | CPU time | 5.3 s | **2.0 s** |
| **TikTok**, 2.6 MB | First data | 1.8 s | **0.2 s** |
| | Total time | 1.8 s | **1.5 s** |
| **YouTube 4K**, 770 MB | First data | 2.2 s | **0.3 s** |
| | CPU time | 33.6 s | **23.5 s** |
| | Average speed | 37.6 MB/s | 38.3 MB/s |
| | Total time | 28.7 s | 28.4 s |

Times start at the last tap, once the formats are loaded. For X, Whale also picks the direct file instead of HLS at the same resolution. Large 4K downloads start sooner and use less CPU, but take about the same total time. The YouTube figures come from a build shortly before 1.0. Method and details: [docs/PERFORMANCE.md](docs/PERFORMANCE.md).

## Install

Whale needs **Android 10 (API 29)** or newer. Get the APK from the [latest release](https://github.com/TDeepVision/whale/releases/latest):

| APK | For |
| --- | --- |
| `Whale-arm64-v8a-release.apk` | Most phones from recent years |
| `Whale-armeabi-v7a-release.apk` | Older 32-bit phones |
| `Whale-x86_64-release.apk`, `Whale-x86-release.apk` | Emulators and x86 devices |
| `Whale-universal-release.apk` | Any device, if you are not sure (larger download) |

- The application ID is `com.tdeepvision.whale`.
- Official APKs are published only on GitHub Releases, and all are signed with the same Whale release key. New versions install over old ones and keep your data.
- If Android refuses an update because the signatures differ, one of the two APKs did not come from here.
- Each release lists the SHA-256 of every APK.

Whale asks only for network access, notifications and the foreground service that keeps downloads running.

## Build from Source

| Tool | Version |
| --- | --- |
| JDK | 17 or newer (21 recommended) |
| Android SDK | Platform 37 |
| Android NDK | `30.0.16248370` |
| Rust | 1.100 or newer |
| `cargo-ndk` | Latest |

1. Add the Rust targets and `cargo-ndk`:

   ```bash
   rustup target add aarch64-linux-android armv7-linux-androideabi i686-linux-android x86_64-linux-android
   cargo install cargo-ndk
   ```

2. Clone the repository, and set `ANDROID_HOME` or put `sdk.dir` in `local.properties`:

   ```bash
   git clone https://github.com/TDeepVision/whale.git
   cd whale
   ```

3. Build. Gradle compiles the Rust engine and generates its Kotlin bindings for you:

   ```bash
   ./gradlew assembleDebug      # use gradlew.bat on Windows
   ./gradlew assembleRelease
   ```

The APKs are written to `app/build/outputs/apk/`. To sign releases with your own key, copy `keystore.properties.example` to `keystore.properties` and fill it in. Without it, release builds are signed with the debug key and are only for testing.

**Run the checks**

```bash
./gradlew testDebugUnitTest lintDebug
cd rust_core && cargo test
```

**Project layout**

```text
app/         Android app: Compose UI, Hilt, Room, DataStore, yt-dlp integration
rust_core/   Download engine: Tokio, reqwest, SQLite, exposed to Kotlin through UniFFI
docs/        Engine design and performance notes
```

## Contributing

Issues and pull requests are welcome. Branch from `main`, keep each change focused, make sure the checks above pass, and add new interface text in both English (`values/`) and Arabic (`values-ar/`).

## Support

If Whale is useful to you, you can support its development on Ko-fi:

[![Ko-fi](https://img.shields.io/badge/Ko--fi-tdeepvision-FF5E5B?logo=kofi&logoColor=white)](https://ko-fi.com/tdeepvision)

## Credits

- [Seal](https://github.com/JunkFood02/Seal) by JunkFood02, whose design and `yt-dlp` integration Whale builds on.
- [yt-dlp](https://github.com/yt-dlp/yt-dlp), which makes the site support possible.
- [youtubedl-android](https://github.com/yausername/youtubedl-android), [FFmpeg](https://ffmpeg.org) and [aria2](https://aria2.github.io).

Full notices are in [NOTICE.md](NOTICE.md).

## License

Whale is free software under the [GNU General Public License v3.0](LICENSE).

Download only content you own or have permission to download, and respect copyright law and each site's terms.
