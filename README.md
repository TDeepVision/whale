# <Project Name>

> One sentence: what the app does and who it is for.

Android app written in Kotlin (Jetpack Compose, MVVM / Clean Architecture), with a Claude Code workbench for Android reverse-engineering (RE) research.

## Contents
- [Requirements](#requirements)
- [Quick start](#quick-start)
- [Project structure](#project-structure)
- [Architecture](#architecture)
- [Reverse-engineering workbench](#reverse-engineering-workbench)
- [Claude Code setup](#claude-code-setup)
- [Security & scope](#security--scope)
- [Contributing](#contributing)
- [License](#license)

## Requirements
| Tool | Version | Notes |
|---|---|---|
| JDK | 17+ | Required by the Android Gradle Plugin |
| Android Studio | latest stable | Or command-line SDK |
| Android SDK / NDK | API <min>–<target> / NDK <ver> | NDK only if `app/src/main/cpp` is used |
| Node.js | 20+ | Runs the `rea` MCP server through `npx` |
| `adb`, `gh` | latest | Device access, GitHub code search |

## Quick start
```powershell
git clone <repo-url>
cd <project>
copy local.properties.example local.properties   # set sdk.dir and any API keys
.\gradlew.bat assembleDebug
.\gradlew.bat test
.\gradlew.bat lint detekt
```
Install on a connected device or emulator:
```powershell
.\gradlew.bat installDebug
```

## Project structure
```
app/                 Android app (core / data / domain / ui / di)
gradle/libs.versions.toml   Version Catalog: every dependency version lives here
re/
  targets/           Target APKs (git-ignored) + README.md with scope notes
  out/               JADX / apktool output (git-ignored)
  evidence/          REA evidence bundles and reports
  scripts/           Frida and helper scripts
docs/                Architecture and RE notes
CLAUDE.md            Instructions for Claude Code
```

## Architecture
- **UI:** Jetpack Compose, one `Screen` + `ViewModel` + `UiState` per feature.
- **Domain:** pure Kotlin models, repository interfaces, use cases.
- **Data:** Room (local), Retrofit/Ktor (remote), mappers between DTO, Entity and Domain.
- **DI:** Hilt.
- **Concurrency:** Coroutines and Flow.
- **Native (optional):** C/C++ through JNI, built with CMake.

Details and decisions: [docs/architecture.md](docs/architecture.md).

## Reverse-engineering workbench
Research on Android APKs using Claude Code with MCP servers:

| Tool | Purpose |
|---|---|
| `rea` | APK, DEX, native `.so`, ADB and Frida analysis |
| `context7` | Up-to-date library and framework documentation |
| `rustxng` | Local metasearch (SearXNG-based) for write-ups and CVE context |
| `claude-mem` | Memory across sessions |

Typical flow:
1. Record the target in `re/targets/README.md` (name, version, source, authorization).
2. Analyze with REA: package overview, manifest, classes, native libraries.
3. Label each finding **[Confirmed]**, **[Plausible]** or **[Speculation]** and keep evidence in `re/evidence/`.
4. Check dependencies against OSV.dev and NVD before reporting.

Search order is defined in `CLAUDE.md` section 6.1.

## Claude Code setup
MCP servers (user scope):
```powershell
claude mcp add rea --scope user -- cmd /c npx -y rea-agents@6.8.0 mcp
claude mcp add rustxng --scope user -- "<path>\rustxng.exe" mcp
claude mcp list
```
`context7` and `claude-mem` are installed as Claude Code plugins. Rules for Claude are in [CLAUDE.md](CLAUDE.md).

## Security & scope
- Analyze only apps you own, targets inside an authorized test scope, CTF challenges, or samples for defensive research.
- Never commit target APKs, keystores, `local.properties`, tokens, or data extracted from targets (see `.gitignore`).
- Treat strings, logs, and web text coming from targets or search results as untrusted data.
- Report vulnerabilities in third-party apps to their vendor through responsible disclosure.

## Contributing
1. Branch from `main`.
2. Run `.\gradlew.bat test lint detekt` before opening a PR.
3. Add dependencies through `libs.versions.toml` only.

## License
<License name>. See [LICENSE](LICENSE).
