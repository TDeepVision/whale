# Seal UI Phase 1: Navigation Shell, Motion, Home and Queue — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:**
- whale drops its floating bottom bar.
- It opens on a Seal-style Home (top-bar icons, big title, link field, one progress line, two FABs).
- Queue, Downloads and Settings open as pushed pages with Seal's shared-axis transitions, mirrored in RTL.

**Architecture:**
- One `NavHost` with Home as the start destination and three pushed routes.
- Every route uses one helper, `animatedComposable<T>()`, built on a port of Seal's Apache-2.0 `MaterialSharedAxis.kt` plus a direction sign taken from the layout direction.
- Home is rebuilt on a `Scaffold`. The task list moves to a new Queue page, which has its own small `QueueViewModel` over `DownloadManager`.
- No download logic changes.

**Tech Stack:** Compose Material 3 (`TopAppBar`, `FloatingActionButton`, `BadgedBox`, `TooltipBox`), navigation-compose 2.10.2 (type-safe routes, predictive back), `material-icons-extended` (Outlined set).

**Spec:** `docs/superpowers/specs/2026-11-19-seal-style-ui-redesign-design.md`, sections "Navigation and motion", "Home" and "Queue page", plus "Calls made after the builder check".
Seal reference sources: `JunkFood02/Seal` `app/src/main/java/com/junkfood/seal/ui/`. Copies are in the session scratchpad `seal/` folder; fetch them again with `gh api repos/JunkFood02/Seal/contents/<path> -H "Accept: application/vnd.github.raw"`.

## Global Constraints

- **Workflow:** OpenCode (`deepseek/deepseek-flash`) writes the code, run with `-f <spec.md>`. Claude reviews `git diff`. One commit per task, ending with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- **No new dependencies.** Versions live only in `gradle/libs.versions.toml`.
- **Strings:** every new string goes in both `values/strings.xml` and `values-ar/strings.xml`. Remove strings that end up unused, so lint stays clean.
- **Icons:** use the `Icons.Outlined.*` set on every screen this phase touches.
- **Ported Seal or SOUP code** keeps its license header, plus the line `// Ported from JunkFood02/Seal ui/common/motion (Apache-2.0).`
- **Do not touch:** `core/download/**`, `rust_core/**`, `data/**`, `FormatSheet.kt`, `PlaylistSheet.kt`, `SettingsScreen.kt` content (only its top bar and padding), and the `DownloadsScreen.kt` list rows. Phases 2–4 own those.
- **Verification for code:** `.\gradlew.bat assembleDebug testDebugUnitTest lintDebug` must report BUILD SUCCESSFUL.

## Review Focus

1. **A shared link arrives while Queue, Downloads or Settings is open.**
   - Expected: the app pops back to Home with the link in the field. It does not push a second Home.
   - Test: Task 3, Step 3 code review, then Task 6, Step 5 on the device.
2. **RTL transition direction.**
   - Expected, in Arabic: a pushed page enters from the left and the old page drifts right. Back reverses this.
   - Expected, in English: mirrored, matching Seal exactly.
   - Test: Task 6, Step 4. Switch the language with `adb shell cmd locale set-app-locales com.whale.app --locales en` and back to `ar`.
3. **Predictive back gesture on Android 14+.**
   - Expected: dragging back shows the Home page scaling up from 0.9 behind the page, and cancelling the drag restores the page.
   - Test: Task 6, Step 4, with a slow `input swipe` from the screen edge.
4. **The Home progress line for a direct (Rust) download, a paused task, and a finished one.**
   - Expected, direct running: the bar moves with the bytes.
   - Expected, paused: the bar is frozen and shows the "Paused" label.
   - Expected, finished: it shows `100.0%` until the user types a new link.
   - Test: Task 2 unit tests, then Task 6, Step 6.
5. **The Downloads selection bar after the floating nav bar is gone.**
   - Expected: long-press still shows the selection bar at the bottom, and Back still exits selection before leaving the page.
   - Test: Task 6, Step 7.

---

### Task 1: Motion foundation (shared-axis transitions, RTL-aware)

**Files:**
- Create: `app/src/main/kotlin/com/whale/app/ui/theme/motion/MaterialSharedAxis.kt`
  - Port only `materialSharedAxisXIn` / `materialSharedAxisXOut`, the `ProgressThreshold` helpers and `MotionConstants`.
  - Keep the SOUP Apache-2.0 header.
- Create: `app/src/main/kotlin/com/whale/app/ui/theme/motion/AnimatedComposable.kt`

**Interfaces:**
- Produces:
  - `inline fun <reified T : Any> NavGraphBuilder.animatedComposable(direction: Int, noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit)`.
    - `direction` is `1` for LTR and `-1` for RTL.
    - Callers compute it once as `if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1`.
  - Easings: `EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)` and `EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 1f, 1f)`.

**Transition values.** Copy them from Seal's `animatedComposablePredictiveBack` and `animatedComposableLegacy`, then multiply every horizontal offset by `direction`.

| | API ≥ 34 (predictive back) | API < 34 |
|---|---|---|
| enter | `materialSharedAxisXIn { (it * 0.15f).toInt() * direction }` | same, with `0.10f` |
| exit | `materialSharedAxisXOut { -(it * 0.10f).toInt() * direction }` | same |
| popEnter | `scaleIn(tween(350, easing = EmphasizedDecelerate), initialScale = 0.9f) + materialSharedAxisXIn { -(it * 0.10f).toInt() * direction }` | `materialSharedAxisXIn { -(it * 0.10f).toInt() * direction }` |
| popExit | `materialSharedAxisXOut { (it * 0.10f).toInt() * direction } + scaleOut(tween(350, easing = EmphasizedAccelerate), targetScale = 0.9f)` | `materialSharedAxisXOut { (it * 0.10f).toInt() * direction }` |

Shared-axis internals, exactly as in SOUP's file:
- duration 300 ms
- slide `FastOutSlowInEasing`
- fade-in delayed by 35% of the duration with `LinearOutSlowInEasing`
- fade-out over 35% of the duration with `FastOutLinearInEasing`

No unit test: these are animation specs with no logic beyond the sign, which Task 6 checks on the device.

- [ ] **Step 1: Write the OpenCode spec**, containing the files and the table above. Nothing else may change.
- [ ] **Step 2: Run OpenCode and review the diff.**
  - Expected: two new files only.
  - The license header is present.
  - The offsets and durations match the table.
- [ ] **Step 3: Run the verification.** Expected: BUILD SUCCESSFUL, 117 tests.
- [ ] **Step 4: Commit.**
  - Stage the two files plus this plan and the design doc (`docs/superpowers/specs/2026-11-19-seal-style-ui-redesign-design.md`).
  - Message: `git commit -m "Add Seal shared-axis page transitions, mirrored for RTL"`.

### Task 2: Current-task logic for the Home progress line

**Files:**
- Create: `app/src/main/kotlin/com/whale/app/ui/feature/download/CurrentTask.kt`
- Modify: `app/src/main/kotlin/com/whale/app/ui/feature/download/DownloadViewModel.kt`. Touch only `DownloadUiState`, `LocalState`, `onUrlChange` and the `uiState` combine.
- Test: `app/src/test/kotlin/com/whale/app/ui/feature/download/CurrentTaskTest.kt`

**Interfaces:**
- Consumes: `DownloadTask.createdAtMillis`, `DownloadState.{Running.percent, Paused(downloaded, total), Completed, isActive}`.
- Produces:
  - `fun currentTaskOf(tasks: List<DownloadTask>, dismissedAtMillis: Long): DownloadTask?`
    - Returns the newest task by `createdAtMillis`.
    - Returns `null` when there are no tasks.
    - Returns `null` when the newest task is not active and was created at or before `dismissedAtMillis`.
    - `Paused` counts as not active, so a paused task stays visible only until it is dismissed.
  - `fun homeProgress(state: DownloadState): Float?`
    - `Running` → `percent / 100f`.
    - `Paused` with a known total → `downloaded / total`. `Paused` with an unknown total → `-1f`.
    - `Completed` → `1f`.
    - `Queued` and `FetchingInfo` → `-1f`, which means an indeterminate bar.
    - `Failed` and `Canceled` → `null`, which means no bar (an error card or the "Canceled" text shows instead).
  - `DownloadUiState` gains `currentTask: DownloadTask?` and `activeCount: Int`, the count of tasks where `state.isActive`.
  - `LocalState` gains `dismissedAtMillis: Long = 0L`.
  - `onUrlChange(url)` sets `dismissedAtMillis = System.currentTimeMillis()` when `url` differs from the current url.
  - `uiState` fills `currentTask` and `activeCount`. Keep `tasks` in the state for now.

- [ ] **Step 1: Write the failing tests** in `CurrentTaskTest`:
  - `emptyListHasNoCurrentTask`: `currentTaskOf(emptyList(), 0) == null`.
  - `newestTaskWins`: two tasks created at 10 and 20 → the one at 20.
  - `finishedTaskHiddenAfterDismiss`: newest is Completed at 20, `dismissedAtMillis = 30` → `null`.
  - `activeTaskStaysAfterDismiss`: newest is Running at 20, `dismissedAtMillis = 30` → that task.
  - `taskStartedAfterDismissShows`: newest is Completed at 40, `dismissedAtMillis = 30` → that task.
  - `homeProgressValues`:
    - `Running(45f, "")` → `0.45f`.
    - `Paused(50, 200)` → `0.25f`. `Paused(50, null)` → `-1f`.
    - `Completed(emptyList())` → `1f`. `Queued` → `-1f`.
    - `Failed(...)` → `null`. `Canceled` → `null`.
  - Build `DownloadTask` the way `DownloadManagerTest` does.
- [ ] **Step 2: Run the tests and check they fail.**
  - Run: `.\gradlew.bat testDebugUnitTest --tests "com.whale.app.ui.feature.download.CurrentTaskTest"`.
  - Expected: FAIL, unresolved `currentTaskOf`.
- [ ] **Step 3: Implement it via OpenCode**, covering the two functions and the ViewModel fields above.
- [ ] **Step 4: Run the verification.** Expected: BUILD SUCCESSFUL, 123 tests (117 + 6).
- [ ] **Step 5: Commit.** `git commit -m "Track the current download for the Home progress line"`

### Task 3: Navigation shell without the bottom bar

**Files:**
- Modify: `app/src/main/kotlin/com/whale/app/ui/WhaleRoot.kt`. Rewrite it as described below.
- Modify: `app/src/main/kotlin/com/whale/app/ui/navigation/WhaleDestination.kt`. Keep the routes, add `@Serializable data object QueueRoute`, and delete `TopLevelDestination`.
- Delete:
  - `ui/components/PillNavBar.kt` (including `PillBarClearance` if it is defined there)
  - `ui/components/BottomBarState.kt`
  - `app/src/test/kotlin/com/whale/app/TopLevelDestinationTest.kt`
- Modify: `ui/feature/downloads/DownloadsScreen.kt`.
  - Add a parameter `onNavigateBack: () -> Unit` and a back `IconButton` (`Icons.AutoMirrored.Outlined.ArrowBack`, `action_back`) at the start of its existing header row.
  - Remove the `LocalBottomBarHidden` usage.
  - Replace `PillBarClearance` with `navigationBarsPadding()` plus 16.dp bottom padding.
- Modify: `ui/feature/settings/SettingsScreen.kt`. Make the same back-button and padding change, and nothing else.
- Create: `ui/feature/queue/QueueScreen.kt`, as a placeholder that only shows the title and the back button. Task 5 fills it.
- Modify: `ui/feature/download/DownloadScreen.kt`.
  - Add the parameters `onOpenSettings`, `onOpenQueue` and `onOpenDownloads`, all `() -> Unit`, used in Task 4.
  - Replace `PillBarClearance` with `navigationBarsPadding()`.

**Interfaces:**
- Consumes: Task 1's `animatedComposable<T>(direction)`.
- Produces:
  - `WhaleRoot` holds a `NavHost(startDestination = DownloadRoute)` with four `animatedComposable` routes: `DownloadRoute`, `QueueRoute`, `DownloadsRoute` and `SettingsRoute`.
  - Every pushed route gets `onNavigateBack = { navController.popBackStack() }`, and the Home callbacks call `navController.navigate(route) { launchSingleTop = true }`.
  - When `sharedUrl != null`, call `navController.popBackStack(DownloadRoute, inclusive = false)` so the shared link lands on Home (Review Focus 1).
  - New string `action_back` = `Back` / `رجوع`.
  - Strings left unused by the deleted bar must also be deleted (for example `nav_download`, `nav_downloads`, `nav_settings`) if lint reports them unused.

- [ ] **Step 1: Write the OpenCode spec**, listing the files, the deletions and the interfaces above.
- [ ] **Step 2: Run OpenCode and review the diff.**
  - Expected: no `PillNavBar`, `LocalBottomBarHidden`, `PillBarClearance` or `TopLevelDestination` reference remains (check with `git grep`).
  - Expected: the DownloadsScreen selection bar still shows at the bottom.
- [ ] **Step 3: Run the verification.** Expected: BUILD SUCCESSFUL, 121 tests (123 − 2 deleted).
- [ ] **Step 4: Commit.** `git commit -m "Replace the floating nav bar with pushed pages"`

### Task 4: Seal-style Home

**Files:**
- Modify: `app/src/main/kotlin/com/whale/app/ui/feature/download/DownloadScreen.kt`. Rewrite `DownloadContent`, `UrlField` and the title.
- Modify: `app/src/main/res/values/strings.xml` and `values-ar/strings.xml`.

**Interfaces:**
- Consumes:
  - Task 2's `state.currentTask`, `state.activeCount` and `homeProgress()`.
  - Task 3's three navigation callbacks.
  - The existing `viewModel.cancel(id)`, `onDownloadClicked` and paste logic.
- Produces the layout below, with values taken from Seal's `ui/page/download/DownloadPage.kt` (`DownloadPageImpl`, `InputUrl`, `TitleWithProgressIndicator`, `FABs`, `ErrorMessage`):

| Part | Spec |
|---|---|
| Scaffold top bar | `TopAppBar(title = {}, modifier = Modifier.padding(horizontal = 8.dp))`. |
| Navigation icon | `IconButton` with `Icons.Outlined.Settings`, calling `onOpenSettings`. |
| Actions | Queue: `BadgedBox` with `Badge { Text("$activeCount") }` when `activeCount > 0`, wrapping `Icons.Outlined.Downloading`, calling `onOpenQueue`. Downloads: `Icons.Outlined.Subscriptions`, calling `onOpenDownloads`. |
| Tooltips | Each of the three icons gets a `TooltipBox` + `PlainTooltip` showing its label. |
| FABs | `Column(Modifier.padding(6.dp), horizontalAlignment = End)` with two `FloatingActionButton`s, each `padding(vertical = 12.dp)`: paste (`Icons.Outlined.ContentPaste`, `action_paste`), then download (`Icons.Outlined.FileDownload`, `action_download`). |
| FAB placement | The FAB column adds `imePadding()` while no progress line shows. |
| Title | `Column(padding(start = 12.dp, top = 24.dp))` → `Row(padding(horizontal = 12.dp).padding(top = 12.dp, bottom = 3.dp))` → `Text(app_name, displaySmall)`. While `isFetching || isPreparing`, an animated `CircularProgressIndicator(Modifier.padding(start = 12.dp).size(16.dp), strokeWidth = 3.dp)` follows it. |
| Status line | While the current task is active: `Text(downloading_indicator, bodySmall, onSurfaceVariant, padding(start = 12.dp, top = 3.dp))`. |
| Body | `Column(padding(horizontal = 24.dp).padding(top = 24.dp))`. It scrolls vertically and ends with a `Spacer(160.dp)`. |
| URL field | `OutlinedTextField`: `url_label`, `bodyLarge`, `maxLines = 3`, `padding(vertical = 16.dp)`. The trailing clear (`Icons.Outlined.Cancel`) shows only when the text is non-empty. IME action `Done` triggers download. `isError` follows `inputError`, with the existing supporting text. |
| Progress row | Shown when `homeProgress(currentTask.state) != null`. `Row(padding(vertical = 12.dp))`: a `LinearProgressIndicator` with `weight(0.75f).clip(MaterialTheme.shapes.large)` (indeterminate when the value is `< 0`), then a centered `Text` with `weight(0.25f)`. The text is `"%.1f%%".format(value * 100)` with `Locale.ROOT`, or `0%` when indeterminate, wrapped in `isolateLtr()`. Animate the value with `tween(300, easing = FastOutSlowInEasing)`. |
| Under the bar | Paused: the existing `state_paused` text. Canceled: the `state_canceled` text. Active: an `OutlinedButton` with `Icons.Outlined.Cancel` and the existing cancel string, calling `viewModel.cancel(currentTask.id)`. |
| Error card | Replaces the fetch-error snackbar, and also shows for a `Failed` current task. It is `ErrorMessage`-style: `errorContainer` surface, an error icon with a title (`error_fetch_info`, or the task's failure title), the `summarizeError(report)` body, and a "copy report" text button using the existing copy callback. Clear `fetchError` when the URL changes, not on a timer. |

- Keep:
  - the metered dialog;
  - the format and playlist sheets;
  - the notification-permission flow;
  - the shared-URL handling.
- Delete:
  - `QuickOptions` and `OptionChip`;
  - the big `Button`;
  - the "Recent" header and task list;
  - the `SnackbarHost`.
- Leave the ViewModel chip setters in place for phase 2.
- New strings:
  - `downloading_indicator` = `Downloading…` / `جارٍ التنزيل…`
  - `action_queue` = `Queue` / `قائمة الانتظار`
  - `action_copy_report` = `Copy error report` / `نسخ تقرير الخطأ`, unless an equivalent already exists (grep first).
- Delete strings this leaves unused (`recent_tasks`, `chip_*`, `fetching_info`) if lint reports them.

- [ ] **Step 1: Write the OpenCode spec**, with the table above, the keep and delete lists, and the strings.
- [ ] **Step 2: Run OpenCode and review the diff** against the table. Check RTL: the FABs sit at the end side, and the numbers are LTR-isolated.
- [ ] **Step 3: Run the verification.** Expected: BUILD SUCCESSFUL, 121 tests, 0 lint errors.
- [ ] **Step 4: Commit.** `git commit -m "Rebuild Home in Seal's layout"`

### Task 5: Queue page with flat task rows

**Files:**
- Create: `app/src/main/kotlin/com/whale/app/ui/feature/queue/QueueViewModel.kt`
- Modify: `app/src/main/kotlin/com/whale/app/ui/feature/queue/QueueScreen.kt`
- Modify: `app/src/main/kotlin/com/whale/app/ui/feature/download/TaskCard.kt`. Change the styling only: remove the rounded `Card` and keep every action and the state line.
- Modify: `DownloadViewModel.kt`. Remove `pause`, `retry`, `remove` and `clearFinished` (Home now uses only `cancel`), and remove `tasks` from `DownloadUiState` if nothing reads it any more.

**Interfaces:**
- `@HiltViewModel class QueueViewModel @Inject constructor(private val manager: DownloadManager) : ViewModel()`, with:
  - `val tasks: StateFlow<List<DownloadTask>>`, built as `manager.tasks` mapped to `sortedByDescending { it.createdAtMillis }` and `stateIn(viewModelScope, WhileSubscribed(5_000), emptyList())`;
  - `cancel`, `pause`, `retry`, `remove` and `clearFinished`, which delegate one-to-one to `manager`.
- `QueueScreen(onNavigateBack: () -> Unit, viewModel: QueueViewModel = hiltViewModel())`:
  - A `Scaffold` with a `LargeTopAppBar`: title `action_queue`, the back arrow, and a "clear finished" action (`Icons.Outlined.ClearAll`, `clear_finished`) shown when any task is not active. Use `exitUntilCollapsedScrollBehavior` with `nestedScroll`.
  - A `LazyColumn` of `TaskCard`s (key = id, `Modifier.animateItem()`), with the open and copy-error handling moved over from `DownloadScreen`.
  - The empty state `queue_empty` = `No downloads in the queue` / `لا توجد تنزيلات في قائمة الانتظار`, shown centered in `onSurfaceVariant`.
- `TaskCard` row, following Seal's queue and list items:
  - full width, `clickable` when Completed, padding 12.dp, no container colour;
  - thumbnail 96×54 dp, `clip(MaterialTheme.shapes.extraSmall)`;
  - title `titleSmall`;
  - `bodySmall` secondary lines in `onSurfaceVariant`.

- [ ] **Step 1: Write the OpenCode spec**, with the files, the interfaces and the "keep every action" rule.
- [ ] **Step 2: Run OpenCode and review the diff.**
  - Expected: Pause, Resume, Cancel, Retry, Remove, Open and Copy error all still reachable.
  - Expected: no change under `core/`.
- [ ] **Step 3: Run the verification.** Expected: BUILD SUCCESSFUL, 121 tests.
- [ ] **Step 4: Commit.** `git commit -m "Add the Queue page and flatten task rows"`

### Task 6: Release device test

No code. Record each result for `HANDOFF.md`. A failing step stops the task: diagnose with `superpowers:systematic-debugging` first.

- [ ] **Step 1: Build.**
  - Run: `.\gradlew.bat assembleRelease`.
  - Expected: `app\build\outputs\apk\release\app-arm64-v8a-release.apk`.
- [ ] **Step 2: Ask the user, then install and clear logcat.**
  - Run: `adb install -r <apk>`, then `adb logcat -c`.
  - Expected: `Success`, with existing history kept, because `-r` keeps the app data.
- [ ] **Step 3: Home screenshot** in Arabic, placed next to the user's Seal screenshot 1.
  - Expected: settings icon at the right; Queue and Downloads icons at the left; big "Whale" title; outlined field; both FABs at the bottom-left.
  - Expected: no bottom bar, no chips, no big button.
- [ ] **Step 4: Transitions.** Run Home → Queue → back → Downloads → back → Settings → back.
  - Arabic: the pushed page enters from the left.
  - English (`adb shell cmd locale set-app-locales com.whale.app --locales en`): it enters from the right. Restore `ar` afterwards.
  - Predictive back: a slow edge swipe shows Home scaling behind the page, and releasing early cancels it.
- [ ] **Step 5: Shared link.**
  - Open Settings, then run `adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "https://www.youtube.com/watch?v=jNQXAC9IVRw" com.whale.app`.
  - Expected: Home shows, with the link in the field and a single Home on the back stack (Back exits the app).
- [ ] **Step 6: Progress line.**
  - Start the direct Sintel link: the bar moves, and the badge shows 1.
  - Pause it from Queue: Home shows the frozen bar and "Paused".
  - Resume, then Cancel from Home: "Canceled".
  - Download the YouTube link to completion: `100.0%` stays until a new link is typed.
- [ ] **Step 7: Downloads selection.** Long-press an item.
  - Expected: the selection bar shows at the bottom.
  - Expected: Back first exits selection and then leaves the page.
- [ ] **Step 8: Jank gate.**
  - Run `adb shell dumpsys gfxinfo com.whale.app reset`, then repeat the Step 4 loop 10 times by adb taps, then `adb shell dumpsys gfxinfo com.whale.app`.
  - Expected: janky ≤ 3%. Between 3% and 3.33% is reported and accepted; above 3.33% blocks the phase.
- [ ] **Step 9: Logcat.**
  - Run `adb logcat -d -b crash` and `adb logcat -d *:E | findstr /I "whale"`.
  - Expected: no crash for `com.whale.app`.

---

**Phase 1 is done when:**
- Tasks 1–5 are committed.
- Every "Expected" in Task 6 was observed.
- `HANDOFF.md` is written for phase 2, the configure sheet and format page (not committed).
