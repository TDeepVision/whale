# whale: Rust Direct-Download Engine (Kotlin + Rust 1.100 + UniFFI) — Design

> Approved design; lives at `docs/rust-engine-design.md`. Crate: `rust_core/`. Phase plans: `docs/superpowers/plans/`.

## 1. Intent

whale downloads through **yt-dlp** (Python), with ffmpeg and optional aria2c. That stays.
This adds a **second download path in Rust** for **direct-file links** (`.zip`, `.apk`, `.mp4`, `.pdf`, …), which today go through yt-dlp's generic extractor: a ~2 s Python start, one connection, no pause, and no resume.

- **Goals:** multi-connection range downloads, pause/resume that survives an app restart, and safe handling of servers that lie about ranges. It should feel like one app: same task list, notifications, export, and history.
- **Non-goals:** YouTube or any site extraction; HLS/DASH fragments; replacing aria2c; rewriting UI in Rust.
- **Anti-goals (a failure even if it "works"):**
  - Any regression in yt-dlp downloads.
  - A corrupted file reported as completed.
  - The release APK crashing on any ABI.
  - Partial files deleted at app start.

## 2. Verified constraints (checked 2026-11-19 on this PC)

| Fact | Source |
|---|---|
| `rustc 1.100.0`, `cargo 1.100.0` installed, edition 2024 | `rustc --version` |
| `!` (never type) and `std::mem::DropGuard` (`new`, `dismiss`) are stable | compiled probe |
| Cargo cooldown key is `[registry] global-min-publish-age = "N days"`; `cooldown-days` is ignored as "unused config key" | `cargo generate-lockfile` probe |
| `unused_crate_dependencies` is an old allow-by-default lint, not new. It fires per target (bins and tests too). | `rustc -W help` |
| reqwest 0.13 removed `rustls-tls`. Its `rustls` feature pulls aws-lc-rs plus `rustls-platform-verifier`, which needs a JNI init on Android. | reqwest 0.13.5 `Cargo.toml` |
| reqwest 0.12.28: `rustls-tls` = webpki-roots + ring, so no JNI and no cmake | reqwest 0.12.28 `Cargo.toml` |
| UniFFI 0.32.2: Kotlin bindings need JNA ≥ 5.12 (`@aar`) and kotlinx-coroutines ≥ 1.6. Bindgen runs as an in-crate `uniffi-bindgen` bin, in `generate --library` mode. | uniffi-rs docs |
| UniFFI foreign traits: a method without `Result<_, E>` (`E: From<UnexpectedUniFFICallbackError>`) **panics in Rust** if Kotlin throws | uniffi-rs docs |
| whale ships ABI splits `arm64-v8a, armeabi-v7a, x86_64, x86`; `jniLibs.useLegacyPackaging = true` | `app/build.gradle.kts` |
| `storage.cleanupAll()` deletes `staging/` and `tmp/` at **every app start**; the task list is in-memory only | `AndroidDownloadStorage.kt`, `WhaleApp.kt`, `DownloadManager.kt` |
| `DownloadService` is `dataSync` and only observes `DownloadManager`; `MAX_PARALLEL_DOWNLOADS = 2`; UI progress interval 250 ms | manifest, `DownloadManager.kt` |
| Not installed yet: Android NDK, `cargo-ndk`, Android rustup targets. The project is not a git repo. | shell checks |

## 3. Approaches considered

1. **Direct links in Rust, sites stay in yt-dlp. (Chosen by the user.)** New capability, zero risk to site downloads, and builds the range/resume core that option 2 would need.
2. yt-dlp extracts, Rust fetches the format URLs. Rejected for now: extraction (8–15 s) dominates time, not transfer (~1 s; `docs/PERFORMANCE.md`). It breaks yt-dlp post-processing (SponsorBlock, metadata, subtitles) and does not cover HLS/DASH fragments.
3. Rust binary posing as aria2c. Rejected: no UniFFI, progress comes from parsing stdout, and aria2c is already multi-connection.

## 4. Architecture

```text
whale/
├── rust_core/                         NEW crate
│   ├── .cargo/config.toml             min-publish-age only
│   ├── Cargo.toml
│   ├── uniffi.toml                    Kotlin package = com.whale.rust
│   ├── uniffi-bindgen.rs              fn main() { uniffi::uniffi_bindgen_main() }
│   ├── src/lib.rs                     UniFFI surface: DownloadEngine, records, errors, observer trait
│   ├── src/downloader.rs              probe, chunk plan, workers, progress monitor
│   ├── src/database.rs                rusqlite resume state
│   ├── src/parser.rs                  Content-Range / Content-Disposition / file-name sanitising
│   └── tests/                         (optional) integration tests; must `#![allow(unused_crate_dependencies)]`
└── app/src/main/kotlin/com/whale/app/
    ├── core/download/DownloadManager.kt   routes direct links to the engine (only Kotlin file with real logic changes)
    ├── core/download/DownloadTask.kt      + DownloadState.Paused, + direct flag on DownloadRequest
    ├── di/RustModule.kt                   NEW: provides the singleton DownloadEngine
    └── ui/feature/download/…              Pause/Resume buttons; probe before yt-dlp prefetch
```

Kotlin owns: UI, the task list (`DownloadManager.tasks`), the foreground service, MediaStore export, and history. These stay unchanged.
Rust owns: HTTP, chunking, file writes, and resume state for direct links.

### 4.1 UniFFI surface (`lib.rs`)

```rust
uniffi::setup_scaffolding!();

#[derive(uniffi::Object)]
pub struct DownloadEngine { /* tokio Runtime, reqwest::Client, Mutex<Db>, Mutex<HashMap<String, CancellationToken>> */ }

#[uniffi::export]
impl DownloadEngine {
    /// Opens/creates `<state_dir>/state.db`, builds a multi-thread runtime (4 workers) and one shared Client.
    #[uniffi::constructor]
    pub fn new(state_dir: String, user_agent: String) -> Result<Arc<Self>, EngineError>;

    /// Is this URL a direct file? Never panics; network errors are `Err`.
    pub async fn probe(&self, url: String) -> Result<ProbeResult, EngineError>;

    /// Downloads into `dest_dir/<file_name>`, resuming automatically if `task_id` has saved state for the same URL.
    /// Returns when completed or paused. Dropping the future (Kotlin coroutine cancelled) pauses gracefully.
    pub async fn download(&self, task_id: String, url: String, dest_dir: String, file_name: String,
                          connections: u8, observer: Arc<dyn DownloadObserver>) -> Result<DownloadOutcome, EngineError>;

    /// Non-blocking. No-op for unknown ids.
    pub fn pause(&self, task_id: String);

    /// Pauses if running, waits until it stopped, then deletes saved state. Kotlin deletes the directory.
    pub async fn discard(&self, task_id: String) -> Result<(), EngineError>;

    /// Saved, unfinished tasks, used to rebuild the Kotlin task list after an app restart.
    pub fn list_resumable(&self) -> Result<Vec<ResumableTask>, EngineError>;
}

#[uniffi::export(foreign)]
pub trait DownloadObserver: Send + Sync {
    /// Called at most every 250 ms per task. Must be cheap: Kotlin only updates a StateFlow.
    fn on_progress(&self, task_id: String, downloaded: u64, total: Option<u64>, speed_bps: u64) -> Result<(), ObserverError>;
}

#[derive(uniffi::Record)] pub struct ProbeResult { is_direct_file: bool, total_bytes: Option<u64>, supports_range: bool, file_name: String, mime_type: Option<String> }
#[derive(uniffi::Enum)]   pub enum DownloadOutcome { Completed { path: String }, Paused }
#[derive(uniffi::Record)] pub struct ResumableTask { task_id: String, url: String, dest_path: String, downloaded: u64, total: u64 }
#[derive(Debug, thiserror::Error, uniffi::Error)] pub enum EngineError { Network{msg:String}, Http{status:u16}, RangeNotHonored, ResourceChanged, AlreadyRunning, Io{msg:String}, Database{msg:String}, Internal{msg:String} }
#[derive(Debug, thiserror::Error, uniffi::Error)] pub enum ObserverError { Unexpected{msg:String} } // + From<uniffi::UnexpectedUniFFICallbackError>
```

**Why the previous draft's surface changed:**
- **One callback instead of four.** Completion, pause, and error now come back as the `download()` result, so Kotlin handles them inside the existing `runTask` coroutine. There is no second state machine.
- **`async fn` instead of fire-and-forget.** It plugs into whale's `Semaphore` slots and cancellation as they are.
- **Typed `uniffi::Enum`/`uniffi::Error` instead of strings.**

**Thread and FFI rules:**
- Never hold a `Mutex` while calling the observer, because a re-entrant `pause()` would deadlock. Use `std::sync::Mutex` (never held across `.await`).
- Exported functions stay non-blocking. `download()` spawns onto the engine runtime and awaits the `JoinHandle`, so the UniFFI `tokio` feature is not needed.
- Keep `panic = "unwind"`, so UniFFI turns a panic into a Kotlin exception instead of killing the app.

### 4.2 Download algorithm (`downloader.rs`)

1. **Probe.**
   - Send `GET` with `Range: bytes=0-0`, read the headers, and drop the body. Not `HEAD`: many CDNs answer `HEAD` wrongly or with 405.
   - `206` with a valid `Content-Range: bytes 0-N/T` means ranges are supported and the size is `T`. `200` means no ranges; the size comes from `Content-Length` if present.
   - `is_direct_file = false` for non-2xx, `text/html`, `application/xhtml+xml`, HLS (`*mpegurl`), and DASH (`application/dash+xml`). Those links go to yt-dlp.
   - Store the validator: `ETag` if present, else `Last-Modified`.
2. **Plan.**
   - Use `n = connections.clamp(1, 16)` chunks only if ranges are supported and `T ≥ 1 MiB`, with a minimum chunk of 512 KiB. Otherwise use one connection.
   - The last chunk takes the remainder.
   - If the size is unknown: one connection, no resume (restart from 0).
3. **Allocate.**
   - Create `dest_dir/<file_name>.part`, then `set_len(T)` (truncate first on a fresh start).
   - A `DropGuard` deletes this new file if anything fails before the DB row is committed. Call `DropGuard::dismiss` right after the insert.
4. **Workers.** One `tokio` task per chunk, in a `JoinSet`, so dropping it aborts every worker.
   - **Own file handle per worker.** Each worker seeks once and then writes sequentially. There is no shared `Mutex<File>`.
   - **Every ranged response must be `206`** with `Content-Range` starting at the requested offset, else `RangeNotHonored`. This is the corruption fix: a `200` must never be written at an offset.
   - **Every range request sends `If-Range: <validator>`.** On a `200` reply, compare the reply's validator. If it differs, return `ResourceChanged` and Kotlin restarts from 0 via `discard`. If it is the same, the server ignores Range: return `RangeNotHonored`.
   - **Order: write first, then add to the atomic offset.** The saved offset must never exceed the bytes on disk.
   - **`tokio::select!` on the cancel token versus `resp.chunk()`.** Pause takes effect even on a stalled connection.
   - **Per-chunk retry:** 3 attempts with backoff of 1, 2, then 4 s, continuing from the current offset.
5. **Monitor and persist.**
   - A single task loops forever: `async fn monitor(..) -> !`. This is a genuine use of the never type: it ends only by abort.
   - Every 250 ms it calls `on_progress` (speed = byte delta / elapsed).
   - Every 1 s it writes chunk offsets in one transaction via `spawn_blocking`.
   - Its handle sits in a `DropGuard` that aborts it on **any** exit path.
   - After the workers finish, persist offsets one last time.
6. **Finish.**
   - Check that the sum of offsets equals `T` (when known).
   - `flush` and `sync_all` each handle, rename `.part` to the final name, delete the DB rows, and return `Completed { path }`.
   - **On pause:** persist, return `Paused`, and keep the `.part` file.
   - **On error:** persist, return `Err`, and keep the `.part` file so Retry resumes.

**HTTP client:** one `reqwest::Client` per engine, **HTTP/1.1 only** (no `http2` feature). On h2 the pool multiplexes all chunk workers over one TCP connection, which defeats multi-connection downloads.
- **Timeouts:** `connect_timeout(15 s)` and `read_timeout(30 s)`. **No total `timeout()`**: it killed every download longer than 30 s in the old draft.
- **Redirects:** default policy (10).
- **User-Agent:** whale's.

### 4.3 Persistence (`database.rs`)

- File: `<filesDir>/rust_core/state.db`. This is separate from Room and outside every directory that `cleanupAll()` deletes. Use WAL mode.
- `tasks(task_id PK, url, dest_path, total, validator NULL)`. Only range-capable downloads with a known size are stored.
- `chunks(task_id → tasks ON DELETE CASCADE, idx, start, end_, offset_, PRIMARY KEY(task_id, idx))`
- The schema version goes in `PRAGMA user_version`.
- Resume is only valid if the URL matches and the `.part` file exists with length `T`. Otherwise restart.

### 4.4 Kotlin integration (whale)

- **Files.**
  - Partial files: `getExternalFilesDir(null)/rust_dl/<taskId>/`. Not in `staging/` or `tmp/`, so `cleanupAll()` does not delete them.
  - On completion, call `exporter.export(thatDir, isAudio = false, settings)` (the existing `MediaStoreOutputExporter`), then delete the dir.
- **Routing.**
  - `DownloadManager.runTask`: if `request.info == null`, call `engine.probe(url)` first.
    - `isDirectFile` → `runDirect()`.
    - Otherwise, or if the probe fails → the existing yt-dlp path. A probe failure must never block yt-dlp.
  - `DownloadViewModel.schedulePrefetch` and `fetchThenShow`: probe first. A direct file skips the yt-dlp lookup and the format sheet, and is enqueued directly.
- **States.** Add `DownloadState.Paused(downloaded, total)`. It is not active, so the foreground service can stop.
  - `DownloadManager.pause(id)` → `engine.pause(id)`.
  - **Resume** reuses `retry()`.
  - `cancel` and `remove` on a direct task → `engine.discard(id)` and delete the dir. Do this **inside the existing `withContext(NonCancellable)` block** in `launch()`: cancelling the coroutine only *requests* a pause while the Rust task winds down, and `discard` waits for it. Otherwise a quick Retry gets `AlreadyRunning`.
  - In `runDirect`, `ResourceChanged` → `discard`, delete the dir, and restart once from 0. `AlreadyRunning` → wait for `discard`, then retry once.
  - `fail()` must **not** delete the dir for direct tasks.
- **Progress.** The observer maps to `DownloadState.Running(percent, "<size> · <speed>")`. Reuse `ui/util/Formatters.kt`.
- **App restart.** In `WhaleApp` (after `cleanupAll()`), call `engine.list_resumable()` and insert each entry as a `Paused` task with a direct `DownloadRequest`.
- **DI.** In `di/RustModule.kt`, `@Provides @Singleton DownloadEngine(File(filesDir, "rust_core").path, "whale/${BuildConfig.VERSION_NAME}")`. In Kotlin the connection count is a `UByte`, so pass `settings.concurrentFragments.coerceIn(1, 16).toUByte()`. Load it lazily so cold start (~150 ms) is not hurt.
- **Concurrency.** Direct tasks share `MAX_PARALLEL_DOWNLOADS` slots with yt-dlp tasks. No change.
- **No added latency for site links (anti-goal guard).**
  - In `schedulePrefetch`, run the probe and the yt-dlp lookup **in parallel**. If the probe says direct, cancel the lookup.
  - Cache probe results per normalized URL, the same way `MediaInfoFetcher` caches lookups. `runTask` reuses the cached result.
  - An uncached probe in `runTask` has a 5 s cap, then falls back to yt-dlp.
- **Connections.** Reuse the existing `settings.concurrentFragments` (already the "parallel parts" setting for yt-dlp).
- **Free space.** Before `download()`, Kotlin checks `destDir.usableSpace >= total`, else `Failed(FailureKind.Storage)`. `set_len` does not reserve space.
- **History.** `recordHistory` needs a `VideoInfo`. For direct tasks, add a small overload: title = file name, author = host, extractor = `"Direct"`, no thumbnail. It respects `privateMode` as today.
- **Notifications.** A Paused task gets no ongoing notification. It stays visible in the task list only.

- **Phase 4 decisions (2026-11-19).**
  - Proxy users skip the probe: the engine has no proxy support, so yt-dlp downloads the link.
  - The free-space check needs 2× the size on a fresh start, because the exporter copies the file before deleting it.
  - Only `cancel` and `remove` discard. `interruptAll` keeps the partial file, so Retry resumes.
  - `AlreadyRunning` waits 1 s and retries once.
  - Restore skips the engine when `rust_dl/` is empty, deletes folders without saved progress, and discards saved progress without a folder.
  - The history keeps non-media files (such as `.zip`) for direct tasks.
  - The seam is the generated `DownloadEngineInterface`, injected as `dagger.Lazy`; JVM tests fake it directly.

- **Changes (2026-12-25).** These replace the parts of 4.1 to 4.3 they contradict.
  - `download()` takes a `RequestSpec` (headers, longest request). Headers are never saved; Kotlin passes them again.
  - `ranges.rs` hands out the work: one range per connection, and an idle worker splits the largest one or takes over one that
    received nothing for 5 s (doubling with each takeover). Split ranges are saved, so the `chunks` rows of a task change while it runs (same schema).
  - Files under 10 MB use one connection (`ranges::connections_for`): splitting a range throws away bytes that are on their way.
  - Up to 8 connections at the start; more, up to the setting, only while each step makes it at least 10 % faster. A 429/503 sheds
    connections; after 15 quiet seconds they come back one by one.
  - Data is written in blocks of up to 256 KiB (at least every 200 ms) instead of one trip to the disk thread per network read.
  - Without any data for 60 s the download fails; before that it keeps trying, also after a change of network.
  - A new URL for a saved task resumes it when size and validator are the same.
  - A video is one engine task per stream: `<taskId>.0`, `<taskId>.1`.

### 4.5 Build integration

- **Toolchain (one-time, Phase 0):**
  - Install the NDK through the SDK Manager.
  - `rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android`
  - `cargo install cargo-ndk`
- **`app/build.gradle.kts`:**
  - An `Exec` task `cargoNdkBuild` runs from `../rust_core`:
    `cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -t x86 -o <app/build/rustJniLibs> build --release`.
    **All four ABIs**, or the v7a and x86 splits crash with `UnsatisfiedLinkError`.
  - Add `<app/build/rustJniLibs>` to `android.sourceSets["main"].jniLibs`. Do not use `src/main/jniLibs`: generated files stay out of source.
  - An `Exec` task `uniffiBindings` runs from `../rust_core`:
    `cargo run --features bindgen --bin uniffi-bindgen generate --library target/debug/rust_core.dll --language kotlin --out-dir <app/build/generated/uniffi>`.
    `cargo run` builds the host library first (`rust_core.dll` on Windows, `librust_core.so` on Linux, `.dylib` on macOS), so this task does not depend on `cargoNdkBuild`.
    **Do not point it at the Android `.so`.** The release profile's `strip = true` removes the UniFFI metadata symbols, and bindgen then fails with "No UniFFI metadata found" (verified 2026-11-19). The metadata does not depend on the platform, because the crate has no `cfg(target_os)` code. `strip = "debuginfo"` would also work, but costs +1.5 MB per ABI (arm64: 4.8 → 6.3 MB).
  - Add the generated dir to the Kotlin sources. `preBuild` depends on `uniffiBindings`.
- **`gradle/libs.versions.toml`:**
  - `jna = "5.17.0"` with `net.java.dev.jna:jna:5.17.0@aar`.
  - kotlinx-coroutines 1.11.0 is already there.
- **`app/proguard-rules.pro`:** `-keep class com.sun.jna.** { *; }`, `-keep class * implements com.sun.jna.** { *; }`, `-keep class com.whale.rust.** { *; }`, `-dontwarn java.awt.**`.
  Smoke-test `assembleRelease` on a device. whale's release build has broken before on missing keep rules.
- **JNA note:** each callback from a tokio thread attaches/detaches a JVM thread. At ≤ 4 calls/s per task this is fine. Don't add the `jni` crate unless profiling says so.

## 5. Rust 1.100 usage — where it fits, not everywhere

- **`!`:** `monitor() -> !`.
  The old rule "use `Result<T, !>` for every infallible call" is dropped: an infallible function should just return `T`. `Result<_, !>` is for trait impls that demand a `Result`.
- **`DropGuard`:** in three places:
  - the monitor abort,
  - deleting the new `.part` file until it is registered (`dismiss` on success),
  - cancelling the token when Kotlin drops the `download()` future.
- **Lints:** `unused_crate_dependencies = "warn"`. The bindgen bin and integration tests carry `#![allow(unused_crate_dependencies)]`, because the lint fires per target.
- **Supply chain:** `.cargo/config.toml` → `[registry] global-min-publish-age = "3 days"`.

## 6. Tests (all `cargo test` on the Windows host, no network)

Tests use an in-test HTTP server built on `tokio::net::TcpListener` (~60 lines, no extra crate). It can be switched to:
- honour Range,
- ignore Range (send 200),
- drop the connection after N bytes,
- change its ETag,
- stall.

Required cases:
1. Multi-chunk download produces a byte-identical file.
2. A server ignoring Range → `RangeNotHonored` and no completed file.
3. Unknown size → a single connection works.
4. Pause, then resume → identical file; the second run only fetches the missing bytes (server byte counter).
5. Restart simulation (new `DownloadEngine` on the same `state_dir`) → `list_resumable` and resume.
6. Dropped connection → retry continues from the offset.
7. ETag change on resume → `ResourceChanged`.
8. Pause during a stalled read returns within 1 s.
9. `parser.rs` unit tests: `Content-Range`, `Content-Disposition` (`filename*` UTF-8, quoted, and none), sanitising (`/\:*?"<>|`, control chars, leading dots, 200-byte cap).
10. The probe classifies html, m3u8, and mp4 correctly.

Kotlin: unit tests for `DownloadManager` routing (fake engine through an interface) and for restoring Paused tasks.

**Status (2026-11-19):** cases 1–10 above, plus "second download of a running task → `AlreadyRunning`" and "dropping the `download` future (cancelled Kotlin coroutine) pauses and keeps progress", are implemented as 17 tests in `rust_core/src/{tests,parser,database,downloader}.rs`.
- **Rust 1.100 on Windows:** `cargo test` passes 17/17, stable over repeated runs. `cargo clippy --all-targets` reports 0 warnings.
- **Kotlin bindings:** generated in library mode (`com.whale.rust`, `suspend fun download/probe/discard`).
- **Android cross-build:** `cargo ndk` with NDK r30 builds all 4 ABIs. Release `.so` sizes: arm64-v8a 4.8 MB, armeabi-v7a 3.8 MB, x86 5.1 MB, x86_64 5.2 MB.
- **Kotlin bindings:** generated from the host build (see §4.5).

## 7. Phases (each ends green before the next)

0. **Setup: done (2026-11-19).**
   - whale is a git repo; baseline commit `fd45820`.
   - Installed: Android SDK at `%LOCALAPPDATA%\Android\Sdk` (platform-tools, `platforms;android-37.0`, `build-tools;37.0.0`, `ndk;30.0.16248370`), the 4 Android rustup targets, and cargo-ndk 4.1.2.
   - `sdkmanager` needs `SDKMANAGER_OPTS=-Duser.language=en -Duser.country=US -Duser.language.format=en -Duser.country.format=US` on this PC: the Arabic regional format makes it crash.
1. **Rust core: code and tests pass.** Copy `../rust_core/` to `whale/rust_core/`, then rerun `cargo test` and `cargo clippy --all-targets`.
2. **Android cross-build: done (2026-11-19).** All 4 ABIs build with NDK r30 (`30.0.16248370`); ring and bundled SQLite compile with NDK clang.
3. **Build bridge.** Gradle tasks, JNA, ProGuard, `RustModule`. `assembleDebug` succeeds, and `com.whale.rust.DownloadEngine` is importable.
4. **Kotlin routing.** `DownloadManager`, `Paused` state, ViewModel probe, restart restore. `gradlew test` passes.
5. **UI and device.** Pause/Resume on `TaskCard`, strings in both `values` and `values-ar`. `assembleRelease` smoke test on a device (direct mp4 + YouTube regression).

## 8. Left to the builder

- Exact backoff jitter, the SQLite pragma set, and the byte format of progress lines.
- Whether debug builds use `cargo ndk … build` (dev profile) for speed.
- Whether to make `cargoNdkBuild` incremental via Gradle inputs and outputs (`rust_core/src/**`, `Cargo.toml`, `Cargo.lock`).
