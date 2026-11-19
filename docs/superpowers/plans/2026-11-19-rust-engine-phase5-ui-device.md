# Rust Engine Phase 5: Pause/Resume UI and Device Test — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A running direct-link download can be paused and resumed from its task card, and the whole direct-link path (download, pause, resume, restore after a kill, export, history) is proven on the user's phone in a release build, with no YouTube regression.

**Architecture:**
- `TaskCard` gains a Pause button, shown only for a Running direct task, and a Resume button for a Paused task. They wire through `DownloadViewModel.pause` → `DownloadManager.pause` (phase 4), and Resume → the existing `retry`.
- No logic changes outside the UI. The device test is a checklist on a release APK, with logcat checked for crashes.

**Tech Stack:** Jetpack Compose Material 3, `material-icons-extended` (already a dependency: `Icons.Rounded.Pause`, `Icons.Rounded.PlayArrow`), adb.

**Spec:** `docs/rust-engine-design.md` §7 phase 5 ("Pause/Resume on `TaskCard`, strings in both `values` and `values-ar`. `assembleRelease` smoke test on a device (direct mp4 + YouTube regression)"), and §4.4 (including "Phase 4 decisions").

## Global Constraints

- **Workflow (user's global `CLAUDE.md`):** OpenCode (`deepseek/deepseek-flash`) writes the code, run with `-f <spec.md>`. Claude reviews `git diff`. Each code task ends in its own commit with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- **No new dependencies.** Icons come from the existing `androidx.compose.material.icons.extended`.
- **Strings:** every new string goes in both `app/src/main/res/values/strings.xml` and `values-ar/strings.xml`.
- **Device (whale `CLAUDE.md`):** ask the user before every install, launch or `force-stop`. Before any adb input tap, check that `dumpsys window | grep mCurrentFocus` shows whale.
- **Verification for code:** `.\gradlew.bat assembleDebug testDebugUnitTest lintDebug` → BUILD SUCCESSFUL, 117 or more unit tests.
- **Change size:** no extra files, wrappers or options.

## Review Focus

1. **Kill while Running, not Paused** (Android or the user kills the app mid-download).
   - Expected: after reopening, the task is back as Paused near its last percent, and Resume finishes it.
   - Test: Task 2, Step 6.
2. **Release build calls Kotlin from Rust (`DownloadObserver`) through JNA.** R8 must not break the callback path.
   - Expected: progress updates appear in the release build, and logcat has no `FATAL EXCEPTION`, `UnsatisfiedLinkError` or `NoSuchMethodError`.
   - Test: Task 2, Steps 4 and 9.
3. **Pause tapped in the first instant**, before Rust has registered the task (a known phase 4 no-op).
   - Expected: nothing breaks, the download keeps running, and a second tap pauses it.
   - Test: Task 2, Step 4 (tap Pause right after the card shows Running).
4. **Arabic UI.** The progress line `"<size> / <size> • <speed>/s"` must render left-to-right inside the right-to-left layout.
   - Expected: readable sizes, not mirrored.
   - Test: Task 2, Step 4 with the phone in Arabic (`StateLine` already wraps the line in `isolateLtr()`).
5. **Cancel then Retry** a direct task.
   - Expected: Canceled appears only after the discard finishes, and Retry restarts from 0 without an `AlreadyRunning` failure.
   - Test: Task 2, Step 7.

---

### Task 1: Pause and Resume buttons on `TaskCard`

**Files:**
- Modify: `app/src/main/kotlin/com/whale/app/ui/feature/download/TaskCard.kt` (`TaskCard` signature; `Actions` ~L157)
- Modify: `app/src/main/kotlin/com/whale/app/ui/feature/download/DownloadScreen.kt:210-217` (the `TaskCard(...)` call)
- Modify: `app/src/main/kotlin/com/whale/app/ui/feature/download/DownloadViewModel.kt` (task actions section)
- Modify: `app/src/main/res/values/strings.xml`, `app/src/main/res/values-ar/strings.xml`

**Interfaces:**
- Consumes: `DownloadManager.pause(taskId: String)`, `DownloadState.Paused`, `DownloadTask.request.direct` (phase 4).
- Produces:
  - `DownloadViewModel.pause(taskId: String) = manager.pause(taskId)`, next to `cancel` and `retry`.
  - `TaskCard(task, onCancel, onPause: () -> Unit, onRetry, onRemove, onOpen, onCopyError, modifier)`. The new parameter goes right after `onCancel`.
  - `DownloadScreen` passes `onPause = { viewModel.pause(task.id) }`.
  - Strings `task_pause` = `Pause download` / `إيقاف التنزيل مؤقتًا`, and `task_resume` = `Resume download` / `استئناف التنزيل`.

**`Actions` rules:** pass `isDirect = task.request.direct != null` and `onPause` into `Actions`.

| State | Buttons, in order |
|---|---|
| `Running` and `isDirect` | Pause (`Icons.Rounded.Pause`, `task_pause`, `onPause`), Cancel |
| `Queued`, `FetchingInfo`, `Running` (not direct) | Cancel (unchanged) |
| `Paused` | Resume (`Icons.Rounded.PlayArrow`, `task_resume`, `onRetry`), Remove |
| `Failed`, `Canceled`, `Completed` | unchanged |

No unit test: the project has no Compose UI test setup, and the logic behind the buttons (`pause`, `retry`) is already covered by `DownloadManagerTest`. Task 2 checks the buttons on the device.

- [ ] **Step 1: Write the OpenCode spec** with the rules above and the files list; nothing else may change.
- [ ] **Step 2: Run OpenCode and review the diff.**
  Expected: only the five files above change; the `Paused` branch no longer shares the `Canceled` branch.
- [ ] **Step 3: Run the verification.**
  Run: `.\gradlew.bat assembleDebug testDebugUnitTest lintDebug`.
  Expected: BUILD SUCCESSFUL, 117 tests, no new lint errors (in particular no `MissingTranslation`).
- [ ] **Step 4: Commit.**
  `git add docs/superpowers/plans/2026-11-19-rust-engine-phase5-ui-device.md` plus the five files above.
  `git commit -m "Add Pause and Resume buttons for direct-link downloads"`

### Task 2: Release smoke test on the device

No code. Each step records its observed result for `HANDOFF.md`. A failing step stops the task: diagnose it with `superpowers:systematic-debugging` before changing any code.

- [ ] **Step 1: Pick and pre-check the test file.**
  - Choose a direct `https` `.mp4` of at least 200 MB, so there is time to pause by hand. Either the user picks one, or Claude proposes one and the user approves it.
  - Run: `curl.exe -sI -r 0-0 "<url>"`.
  - Expected: `HTTP/1.1 206`, `Content-Range: bytes 0-0/<size>`, and a `Content-Type` that is not `text/html`. If the PC's curl cannot reach it (TLS error), the phone test still decides.
- [ ] **Step 2: Build the release APK.**
  Run: `.\gradlew.bat assembleRelease`.
  Expected: `app\build\outputs\apk\release\app-arm64-v8a-release.apk` exists. The device is arm64-v8a, and release is signed with the debug key, as in phase 3.
- [ ] **Step 3: Ask the user, then install and clear logcat.**
  Ask: "May I install the release APK over the current app and clear logcat?" Then run:
  `adb install -r app\build\outputs\apk\release\app-arm64-v8a-release.apk`
  `adb logcat -c`
  Expected: `Success`.
- [ ] **Step 4: Direct download and pause.** The user pastes the URL and taps Download, with the phone in Arabic.
  Expected:
  - The task card appears without a format sheet, titled with the file name.
  - The progress line reads `x / y • z/s` left-to-right.
  - The Pause button is visible. Tap it right away, then again if needed (Review Focus 3).
  - The card shows "متوقف مؤقتًا" with the bar kept, the Resume button, and no notification.
- [ ] **Step 5: Resume.** Tap Resume.
  Expected: the percent continues from where it stopped and does not restart from 0.
- [ ] **Step 6: Kill while Running and restore.** With the download running (not paused), ask the user, then run `adb shell am force-stop com.whale.app`. The user reopens the app.
  Expected: the task is listed as Paused near its last percent. Resume finishes it as Completed. The file plays from Downloads, and History shows a row with the file name and the host.
- [ ] **Step 7: Cancel, then Retry.** Start the same URL again, tap Cancel while running, then Retry.
  Expected: Canceled appears, then Retry restarts from 0 and runs with no `AlreadyRunning` failure. Then Cancel and Remove it.
- [ ] **Step 8: YouTube regression.** Download one YouTube video the usual way.
  Expected: the format sheet (if enabled) and the download behave as before phase 4, and Completed.
- [ ] **Step 9: Check logcat for crashes.**
  Run: `adb logcat -d -b crash` and `adb logcat -d *:E | findstr /I "whale jna rust_core UnsatisfiedLink NoSuchMethod"`.
  Expected: no crash buffer entries for `com.whale.app` and no `UnsatisfiedLinkError` or `NoSuchMethodError`.
- [ ] **Step 10: Note the throughput** (informational, not pass or fail). Compare the speed shown in Step 5 with the same file downloaded in the phone's browser. If whale is far slower, record it as a follow-up for Rust's `copy_body` (it flushes after every chunk).

---

**Phase 5 is done when:** Task 1 is committed, and every "Expected" in Task 2 was observed on the device. Write `HANDOFF.md` per the user's global `CLAUDE.md` §5. Not committed: `HANDOFF.md`. After phase 5 the design's §7 is complete; any follow-ups (throughput, the known gaps listed in `HANDOFF.md`) need their own plan.
