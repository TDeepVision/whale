# Seal UI Phase 3: Downloads List — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The Downloads page looks and behaves like Seal's `VideoListPage`:
- flat full-width rows, 90 dp thumbnails with 4 dp corners;
- a plain full-width highlight on press and selection;
- a `LargeTopAppBar` that collapses on scroll;
- a docked selection bar that shows "N video(s), M audio file(s)".

**Architecture:**
- Styling changes stay inside `ui/feature/downloads/`.
- The only new logic is a pure count function, `selectionCounts(...)`, which is unit-tested.
- The ViewModel, the filters, search, the detail sheet, the menus and deletion keep their behaviour.

**Tech Stack:** Compose Material 3 (`LargeTopAppBar`, `BottomAppBar`, `TriStateCheckbox`), Coil 3.

**Spec:** `docs/superpowers/specs/2026-11-19-seal-style-ui-redesign-design.md`, section "Downloads list (phase 3)". The user's screenshots 6–8 are the reference:
- screenshot 6 notes "same selection look": a flat full-width highlight;
- screenshot 7 notes "corner": the thumbnail corner;
- screenshot 8 shows the selection bar.

Seal source: `ui/page/videolist/VideoListPage.kt` and `ui/component/VideoListItem.kt`.

## Global Constraints

- **Workflow:** OpenCode with `-f <spec.md>` (the spec is written with the Write tool). Claude reviews the diff. One commit per task, ending with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- **Scope:** no new dependencies and no changes outside `ui/feature/downloads/`, the strings files, and the tests named below. Use the Outlined icons. Every string goes in both `values` and `values-ar`.
- **Verification:** `.\gradlew.bat assembleDebug testDebugUnitTest lintDebug` must report BUILD SUCCESSFUL. The baseline is 128 tests.

## Review Focus

1. **Files whose details are not loaded yet.**
   - Expected: they count as video, as `HistoryFilter` already does, and the bar text updates once the details load.
   - Test: `unknownFileCountsAsVideo`.
2. **Back order:** Back first exits selection, then closes search, then leaves the page.
   - Expected: unchanged from today (the two `BackHandler`s).
   - Test: Task 3, device.
3. **Long titles and Arabic titles in a narrow row.**
   - Expected: the title takes at most 2 lines with an ellipsis and follows its own direction (`byContentDirection`); the thumbnail never shrinks.
   - Test: Task 3, device, with the existing Arabic-titled items.
4. **The collapsing top bar with the filter chips.**
   - Expected: the chips scroll with the list, and the title collapses into the bar without jumping.
   - Test: Task 3, device, with a scroll.
5. **The press-scale is gone.**
   - Expected: no row scaling. Seal uses a plain ripple; this also cuts recomposition during fling.
   - Test: Task 3 jank loop, which adds a Downloads scroll.

---

### Task 1: Selection counts by media type

**Files:**
- Modify: `app/src/main/kotlin/com/whale/app/ui/feature/downloads/SelectionState.kt`
- Test: `app/src/test/kotlin/com/whale/app/ui/feature/downloads/SelectionStateTest.kt` (add tests)

**Interfaces:**
- Produces:
  ```kotlin
  data class SelectionCounts(val video: Int, val audio: Int)
  fun selectionCounts(ids: Set<Long>, files: Map<Long, StoredFile>): SelectionCounts
  ```
  An id with no `StoredFile` counts as video.

- [ ] **Step 1: Write the failing tests:**
  - `countsSplitByType`: one audio file (`mimeType = "audio/ogg"`) and two video files → `SelectionCounts(video = 2, audio = 1)`.
  - `unknownFileCountsAsVideo`: one id with no entry → `SelectionCounts(1, 0)`.
  - `emptySelectionIsZero`.
- [ ] **Step 2: Run them and check they fail** (unresolved).
- [ ] **Step 3: Implement it via OpenCode.**
- [ ] **Step 4: Verify.** Expected: 131 tests.
- [ ] **Step 5: Commit:** `git commit -m "Count selected downloads by media type"`.

### Task 2: Seal-style list page

**Files:**
- Modify: `app/src/main/kotlin/com/whale/app/ui/feature/downloads/DownloadsScreen.kt`
- Modify: `app/src/main/kotlin/com/whale/app/ui/feature/downloads/SelectionBar.kt`
- Strings.

**Layout** (values from Seal's `VideoListItem.kt` and `VideoListPage.kt`):

1. **Page:**
   - `Scaffold` with `nestedScroll(exitUntilCollapsedScrollBehavior)`.
   - `LargeTopAppBar`:
     - `title`: `screen_downloads_title`;
     - `navigationIcon`: the back arrow;
     - `actions`: the existing search `IconButton` and the overflow menu.
   - While search is open, the top bar is replaced by today's search field, unchanged.
   - The filter chips row is the first `LazyColumn` item, with `padding(horizontal = 12.dp, vertical = 8.dp)`.
   - Remove the old `TopBar` row and the separate `displaySmall` title.
2. **Row** (`HistoryRow`):
   - **Container:** a `Box(fillMaxWidth())` with no clip and no `pressScale`.
     - When not selecting: `combinedClickable(onClick, onLongClick)` with the default ripple.
     - When selecting: `selectable(selected, onClick)`.
     - A selected row gets the background `MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)` across the full width.
   - **Inside:** `Row(Modifier.fillMaxWidth().padding(12.dp))`:
     - **Checkbox:** inside `AnimatedVisibility(selecting)`, aligned to the vertical center, `Checkbox(checked, null, Modifier.padding(start = 4.dp, end = 16.dp))`.
     - **Thumbnail:** `height(90.dp)`, `aspectRatio(if audio 1f else 16f / 9f, matchHeightConstraintsFirst = true)`, `clip(MaterialTheme.shapes.extraSmall)`, background `surfaceContainerHigh`; it keeps the existing placeholder icon.
     - **Text column:** `Column(Modifier.padding(horizontal = 12.dp).weight(1f).height(90.dp), verticalArrangement = Arrangement.SpaceBetween)`, holding:
       - the title (`titleSmall`, `byContentDirection`, max 2 lines, ellipsis);
       - the author (`bodySmall`, `onSurfaceVariant`, padding top 3, 1 line);
       - a bottom `Row`: the size or "unavailable" text with `weight(1f)`, then the existing `ItemMenu`.
     - Audio means `file?.type == MediaType.Audio`.
3. **Selection bar** (`SelectionBar.kt`, screenshot 8):
   - `BottomAppBar(containerColor = surfaceContainer)` replaces the floating rounded `Surface`.
   - Its content: a `Row(verticalAlignment = CenterVertically)` holding:
     - the `TriStateCheckbox`;
     - the text `selection_by_type`, formatted as `"%1$d ملف(ات) فيديو، %2$d ملف(ات) صوت"` / `"%1$d video file(s), %2$d audio file(s)"`, `titleSmall`, `weight(1f)`, keeping the `AnimatedContent` count animation keyed on the pair;
     - `IconButton` with `Icons.Outlined.DeleteSweep` and `action_delete_selected`.
   - The parameters change from `count` to `counts: SelectionCounts`. The call site passes `selectionCounts(state.selectedIds, state.files)`.
   - The screen keeps the bar in the `Scaffold`'s `bottomBar` slot inside `AnimatedVisibility(selecting)`, with the same slide-and-fade as today, so the list's padding follows it.
4. **Strings:**
   - Add `selection_by_type` in both languages.
   - Remove the `selection_count` plural if it becomes unused.

- [ ] **Step 1: Write the OpenCode spec** from the layout above. Keep every callback, dialog, sheet and both `BackHandler`s unchanged.
- [ ] **Step 2: Run OpenCode and review the diff.**
  - Expected: no `pressScale` and no `RoundedCornerShape(16.dp)` left on rows.
  - Expected: the detail sheet, item menu, delete dialogs, search, filters and haptics all still wired.
- [ ] **Step 3: Verify.** Expected: 131 tests and 0 lint errors.
- [ ] **Step 4: Commit:** `git commit -m "Restyle the Downloads list like Seal"`.

### Task 3: Release device test

- [ ] **Step 1:** Build with `assembleRelease`. Ask the user, then `adb install -r`. The battery must be above 30%.
- [ ] **Step 2: Downloads screenshot**, compared with screenshots 6 and 7. Expected:
  - flat rows;
  - 90 dp thumbnails with small corners;
  - square thumbnails for the `.opus` files;
  - the large title collapses on scroll.
- [ ] **Step 3: Long-press one video, then tap an audio item.** Expected:
  - full-width highlight on the selected rows;
  - checkboxes at the start;
  - the bar reads "1 ملف(ات) فيديو، 1 ملف(ات) صوت" (compare with screenshot 8);
  - select-all goes to the indeterminate state, then all;
  - Back exits selection, then the page.
- [ ] **Step 4: Search, filter chips, item menu, detail sheet.** Expected: each works as before.
- [ ] **Step 5: Jank loop** (the phase 1 loop plus 5 flings on Downloads). Expected: ≤ 3.33% warm. Also check logcat for crashes.

---

**Phase 3 is done when:**
- Tasks 1–2 are committed.
- Task 3 is observed.
- `HANDOFF.md` is updated for phase 4 (Settings categories).
