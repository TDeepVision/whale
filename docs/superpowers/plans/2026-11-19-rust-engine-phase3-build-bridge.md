# Rust Engine Phase 3: Build Bridge — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** whale's APKs (debug and release, all 4 ABIs) contain `librust_core.so` and the generated `com.whale.rust` Kotlin bindings. Hilt provides a `DownloadEngine` that loads on a real device. No download behavior changes yet.

**Architecture:**
- The tested crate moves from `../rust_core` to `whale/rust_core`.
- Two config-cache-safe Gradle tasks feed AGP's variant sources:
  - `cargoNdkBuild` runs `cargo ndk` for 4 ABIs and outputs to generated `jniLibs`.
  - `uniffiBindings` runs the in-crate bindgen against the **host** build and outputs to generated Kotlin sources.
- JNA comes in as an AAR, R8 keeps JNA and the bindings, and `di/RustModule.kt` provides the engine.

**Tech Stack:** AGP 9.5.1 (built-in Kotlin), Gradle with configuration cache, Rust 1.100, cargo-ndk 4.1.2, NDK `30.0.16248370`, UniFFI 0.32.2, JNA 5.17.0, Hilt 2.60.1.

**Spec:** `docs/rust-engine-design.md` (copied in Task 1 from `../rust_1_100 (1).md`), §4.5 "Build integration" and §7 phase 3.

## Global Constraints

- **ABIs:** `arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`. All 4, matching `splits.abi` in `app/build.gradle.kts`.
- **NDK:** `30.0.16248370`. Set `android.ndkVersion` to exactly this.
- **Bindings:** Kotlin package `com.whale.rust`, set in `rust_core/uniffi.toml`. Generate from the host library (`target/debug/rust_core.dll` on Windows, `librust_core.so` on Linux, `librust_core.dylib` on macOS), **never from the Android `.so`**. Release `strip = true` removes the UniFFI metadata.
- **Generated outputs:** under `app/build/` only. Never write into `app/src/main/jniLibs`.
- **Dependency versions:** only in `gradle/libs.versions.toml`.
  - `jna = "5.17.0"`, artifact `net.java.dev.jna:jna`, type `aar`.
- **Configuration cache:** `org.gradle.configuration-cache=true` stays on. Task actions must not touch `Project`.
- **Locale:** keep the `-Duser.language.format=en` JVM args in `gradle.properties`. The PC has an Arabic locale.
- **Cargo cooldown:** `rust_core/.cargo/config.toml` keeps `[registry] global-min-publish-age = "3 days"`.
- **Device:** ask the user before installing or running anything on a device (whale `CLAUDE.md`, Safety).
- **Change size:** no extra files, dependencies, or boilerplate beyond what each task names.

## Review Focus

1. **Gradle launched without `~/.cargo/bin` on PATH** (Android Studio, a fresh shell).
   - Expected: the build still finds cargo, because the tasks fall back to `~/.cargo/bin/cargo(.exe)`. If cargo is truly missing, it fails with a message naming cargo, not a bare "CreateProcess error=2".
   - Test: Task 2, Step 6.
2. **A removed or renamed Rust API.**
   - Expected: no stale Kotlin file survives in the generated dir, because `uniffiBindings` empties its output dir before generating.
   - Test: Task 2, Step 5.
3. **A second build with no Rust change.**
   - Expected: both cargo tasks are UP-TO-DATE and the configuration cache entry is reused. A config-cache violation fails the build loudly.
   - Test: Task 2, Step 4.
4. **The project path contains spaces** (for example `D:\My Projects\…`).
   - Expected: every command gets its arguments as a list, never as one joined string.
   - Covered by every build in this plan, because the real path has spaces.
5. **R8 in the release build.** R8 may strip or rename JNA classes or the generated bindings, which load by reflection.
   - Expected: the classes are present in the release dex.
   - Test: Task 3, Step 3.
   - Runtime reflection in release is only proven on a device in phase 5. The keep rules keep everything in both packages to make that low-risk.

---

### Task 1: Bring rust_core and the design into whale; establish a green baseline

**Files:**
- Create: `rust_core/**` (copy of `../rust_core/`, without `target/` and `out-jnilibs/`)
- Create: `docs/rust-engine-design.md` (copy of `../rust_1_100 (1).md`)
- Modify: `CLAUDE.md`: add a "Rust core" block under "Environment (Windows)"

**Interfaces:**
- Produces: a crate at `rust_core/` whose `cargo test` passes 17/17. Later tasks reference `rust_core/` from Gradle as `rootProject.layout.projectDirectory.dir("rust_core")`.

- [ ] **Step 1: Baseline the untouched app on the freshly installed SDK.**
  Run: `.\gradlew.bat assembleDebug test`.
  Expected: BUILD SUCCESSFUL.
  If it fails on stale outputs from the old SDK, run `.\gradlew.bat clean` once and retry. If it still fails, stop and report: it is not caused by this plan.
- [ ] **Step 2: Copy the crate and the design doc.**
  - `robocopy "..\rust_core" rust_core /E /XD target out-jnilibs out`
  - `copy "..\rust_1_100 (1).md" docs\rust-engine-design.md`
  - In the copied doc, change the "Final location" note at the top to say it now lives here.
- [ ] **Step 3: Run the crate checks from `rust_core/`.**
  Run: `cargo test` and `cargo clippy --all-targets`.
  Expected: `test result: ok. 17 passed`, and clippy prints no warnings.
- [ ] **Step 4: Add the "Rust core" block to `CLAUDE.md`, five lines maximum:**
  - Crate is at `rust_core/`; `cargo test` there.
  - Gradle builds it via `cargoNdkBuild` and `uniffiBindings`.
  - Needs cargo-ndk and NDK `30.0.16248370`.
  - `sdkmanager` needs `SDKMANAGER_OPTS=-Duser.language=en -Duser.country=US -Duser.language.format=en -Duser.country.format=US`.
  - Generate bindings from the host build, never the stripped Android `.so`.
- [ ] **Step 5: Confirm git sees only the intended files.**
  Run: `git status --short`.
  Expected: only `rust_core/…` (with no `target/`), `docs/rust-engine-design.md`, and `CLAUDE.md`. Then commit:
  `git add rust_core docs/rust-engine-design.md CLAUDE.md`
  `git commit -m "Add the tested rust_core crate and its design doc"`

### Task 2: Gradle build bridge (debug)

**Files:**
- Modify: `app/build.gradle.kts`: the two task classes, their registration, `ndkVersion`, variant source wiring, and the JNA dependency.
- Modify: `gradle/libs.versions.toml`: the `jna` version and library.

**Interfaces:**
- Consumes: `rust_core/` from Task 1.
- Produces:
  - Tasks `:app:cargoNdkBuild` and `:app:uniffiBindings`.
  - Generated sources: the Kotlin class `com.whale.rust.DownloadEngine` with
    `DownloadEngine(stateDir: String, userAgent: String)`, `suspend fun probe(url: String): ProbeResult`, `suspend fun download(taskId: String, url: String, destDir: String, fileName: String, connections: UByte, observer: DownloadObserver): DownloadOutcome`, `fun pause(taskId: String)`, `suspend fun discard(taskId: String)`, `fun listResumable(): List<ResumableTask>`.
  - Errors are thrown as `EngineException` subclasses.

**Task contract** (in `app/build.gradle.kts`; both classes are `abstract class … : DefaultTask()` with `@get:Inject abstract val exec: ExecOperations`):

| | `CargoNdkTask` | `UniffiBindingsTask` |
|---|---|---|
| `@InputFiles @PathSensitive(RELATIVE) sources: ConfigurableFileCollection` | `rust_core/src/**`, `Cargo.toml`, `Cargo.lock`, `.cargo/config.toml`, `uniffi.toml`, `uniffi-bindgen.rs` | same |
| `@Internal crateDir: DirectoryProperty` | `rust_core/` | same |
| `@Input abis: ListProperty<String>` | the 4 ABIs | — |
| `@Internal ndkDir: DirectoryProperty` | `androidComponents.sdkComponents.ndkDirectory` | — |
| `@Input hostLibName: Property<String>` | — | from `providers.systemProperty("os.name")`: Windows → `rust_core.dll`, Mac → `librust_core.dylib`, else `librust_core.so` |
| `@OutputDirectory outputDir: DirectoryProperty` | `build/generated/rust/jniLibs` | `build/generated/rust/kotlin` |
| action | `cargo ndk -t <abi>… -o <outputDir> build --release`, env `ANDROID_NDK_HOME=<ndkDir>`, workingDir `crateDir` | empty `outputDir`, then `cargo run --features bindgen --bin uniffi-bindgen generate --library target/debug/<hostLibName> --language kotlin --out-dir <outputDir> --no-format`, workingDir `crateDir` |

- **Cargo executable (both tasks):**
  1. the `CARGO_HOME` env var + `/bin/cargo(.exe)` if that file exists;
  2. else `<user.home>/.cargo/bin/cargo(.exe)` if it exists;
  3. else `"cargo"`.

  Read env and system properties through `providers` at configuration time and store the result in an `@Internal cargo: Property<String>`.
- **Arguments:** always pass them to `exec.exec { commandLine(listOf(...)) }`.
- **Wiring:** `androidComponents { onVariants { v -> v.sources.jniLibs?.addGeneratedSourceDirectory(cargoNdkBuild, CargoNdkTask::outputDir); v.sources.kotlin?.addGeneratedSourceDirectory(uniffiBindings, UniffiBindingsTask::outputDir) } }`.
  If AGP 9.5's `Sources` lacks `kotlin`, use `v.sources.java` and say so in the review notes.
- **Dependency:** `implementation(libs.jna) { artifact { type = "aar" } }`.

- [ ] **Step 1: Confirm the APK has no Rust or JNA content before the change.**
  Run: `.\gradlew.bat :app:assembleDebug`, then
  `tar -tf app\build\outputs\apk\debug\app-universal-debug.apk | findstr /R "librust_core libjnidispatch"`.
  Expected: no output. (If the universal APK file name differs, use the one in that folder and record it.)
- [ ] **Step 2: Implement the contract above, `ndkVersion = "30.0.16248370"`, and the JNA catalog entry and dependency.**
- [ ] **Step 3: Build and check the APK contents.**
  - Run: `.\gradlew.bat :app:assembleDebug`, then the same `tar … | findstr` command.
    Expected: 8 lines, `lib/<abi>/librust_core.so` and `lib/<abi>/libjnidispatch.so` for each of the 4 ABIs.
  - Run: `%LOCALAPPDATA%\Android\Sdk\cmdline-tools\latest\bin\apkanalyzer.bat dex packages --defined-only app\build\outputs\apk\debug\app-universal-debug.apk | findstr com.whale.rust`.
    Expected: at least one line. Run apkanalyzer with `SDKMANAGER_OPTS`-style English locale args in `JAVA_OPTS` if it crashes like sdkmanager did.
- [ ] **Step 4: Check up-to-date behavior and the configuration cache.**
  Run `.\gradlew.bat :app:assembleDebug` again.
  Expected: `Reusing configuration cache.`, and `:app:cargoNdkBuild UP-TO-DATE` and `:app:uniffiBindings UP-TO-DATE` (check with `--console=plain`).
- [ ] **Step 5: Check that stale bindings are cleaned.**
  Create `app\build\generated\rust\kotlin\stale.kt` containing `package x`, then run `.\gradlew.bat :app:uniffiBindings --rerun-tasks`.
  Expected: `stale.kt` is gone, and `com\whale\rust\rust_core.kt` exists.
- [ ] **Step 6: Check the cargo fallback without PATH.**
  In PowerShell:
  `$env:PATH = ($env:PATH -split ';' | ? { $_ -notmatch '\\.cargo' }) -join ';'; .\gradlew.bat --stop; .\gradlew.bat :app:cargoNdkBuild --rerun-tasks`
  Expected: BUILD SUCCESSFUL.
- [ ] **Step 7: Run the existing unit tests.**
  Run: `.\gradlew.bat test`.
  Expected: BUILD SUCCESSFUL, with no test count lower than the Task 1 baseline.
- [ ] **Step 8: Commit.**
  `git add app/build.gradle.kts gradle/libs.versions.toml`
  `git commit -m "Build rust_core and its UniFFI bindings from Gradle"`

### Task 3: Release build and R8 rules

**Files:**
- Modify: `app/proguard-rules.pro`: add a "Rust core (UniFFI + JNA)" block.

**Interfaces:**
- Consumes: the generated `com.whale.rust` package and the JNA AAR from Task 2.

- [ ] **Step 1: Add the rules, each with a one-line why-comment in the file's existing style.**
  `-keep class com.sun.jna.** { *; }`, `-keep class * implements com.sun.jna.** { *; }`, `-keep class com.whale.rust.** { *; }`, `-dontwarn java.awt.**`.
- [ ] **Step 2: Build the release APK.**
  Run: `.\gradlew.bat :app:assembleRelease`.
  Expected: BUILD SUCCESSFUL, with no R8 "Missing class" errors.
- [ ] **Step 3: Check that the classes survived R8.**
  Run apkanalyzer `dex packages --defined-only` on `app\build\outputs\apk\release\app-universal-release.apk`, filtered with `findstr "com.whale.rust com.sun.jna"`.
  Expected: lines for both packages, including `com.whale.rust.DownloadEngine` and `com.sun.jna.Native`.
- [ ] **Step 4: Run lint.**
  Run: `.\gradlew.bat lint`.
  Expected: BUILD SUCCESSFUL. New lint errors from JNA go in `lint.xml` only if they are vendor-code false positives; name each one in the commit message.
- [ ] **Step 5: Run the release smoke test on a device.**
  whale's `CLAUDE.md` requires this after dependency or rule changes. Ask the user first, then install the release APK matching the device ABI and launch it.
  Expected: the app opens, and one YouTube download completes as before, so there is no regression. The engine is not used in release until phase 4.
- [ ] **Step 6: Commit.**
  `git add app/proguard-rules.pro`
  `git commit -m "Keep UniFFI bindings and JNA in release builds"`

### Task 4: Hilt provider and on-device load test

**Files:**
- Create: `app/src/main/kotlin/com/whale/app/di/RustModule.kt`
- Create: `app/src/androidTest/kotlin/com/whale/app/RustEngineSmokeTest.kt`

**Interfaces:**
- Consumes: `com.whale.rust.DownloadEngine` from Task 2.
- Produces: `@Provides @Singleton fun provideDownloadEngine(@ApplicationContext context: Context): DownloadEngine` in `object RustModule` (`@Module @InstallIn(SingletonComponent::class)`). It returns `DownloadEngine(File(context.filesDir, "rust_core").path, "whale/${BuildConfig.VERSION_NAME}")`.
  - Phase 4 consumers inject `dagger.Lazy<DownloadEngine>` so cold start never loads the library.
  - Nothing injects it in this phase.

- [ ] **Step 1: Write the instrumented test `RustEngineSmokeTest.engineLoadsAndHasNoSavedTasks`.**
  - It builds the engine exactly like `RustModule` does, from `InstrumentationRegistry.getInstrumentation().targetContext`, but with `stateDir = File(context.cacheDir, "rust-smoke-<nanoTime>")`.
  - Assert `engine.listResumable().isEmpty()`.
  - Then `engine.close()`, and delete the dir.
- [ ] **Step 2: Implement `RustModule` as specified under Interfaces.**
- [ ] **Step 3: Compile everything.**
  Run: `.\gradlew.bat assembleDebug assembleDebugAndroidTest test`.
  Expected: BUILD SUCCESSFUL.
- [ ] **Step 4: Ask the user for approval before running on the device.**
  Ask: "May I install the debug app and its test APK on the connected device and run one instrumented test?" Then run:
  `.\gradlew.bat connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.whale.app.RustEngineSmokeTest`
  Expected: `1 test completed, 0 failed`. This proves that `librust_core.so` loads through JNA on real hardware.
- [ ] **Step 5: Commit.**
  `git add app/src/main/kotlin/com/whale/app/di/RustModule.kt app/src/androidTest/kotlin/com/whale/app/RustEngineSmokeTest.kt`
  `git commit -m "Provide DownloadEngine through Hilt and smoke-test it on device"`

---

**Phase 3 is done when:** Tasks 1–4 are committed and every "Expected" above was observed. Record the phase in `HANDOFF.md`, per the user's global `CLAUDE.md` §5. Next is phase 4 (Kotlin routing, design §4.4).
