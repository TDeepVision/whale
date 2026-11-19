# Seal UI Phase 2: Configure Sheet and Format Page — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Tapping Download on a non-direct link opens Seal's "configure before download" sheet. **Auto** starts the download at once with the saved preferences. **Custom** opens a full-screen Seal-style format page, where subtitle languages can be picked for this download only.

**Architecture:**
- `DownloadViewModel` decides what happens on Download through one pure function, `downloadPath(...)`, which is unit-tested.
- The configure sheet is a new `Sheet.Configure` state rendered by `ConfigureSheet.kt`.
- The format page is a new route, `FormatRoute`, in `WhaleRoot`. It shares Home's `DownloadViewModel` by taking `hiltViewModel(navController.getBackStackEntry<DownloadRoute>())`, and it replaces `FormatSheet.kt`.
- Subtitle picks are applied to the request's own `DownloadSettings` copy (`downloadSubtitle = true`, `subtitleLanguage = "<codes>"`). This is per-download with no change to `DownloadRequestOptions` or the command builder.

**Tech Stack:** Compose Material 3 (`ModalBottomSheet`, `SingleChoiceSegmentedButtonRow`, `FilterChip`, `AssistChip`, `LazyVerticalGrid`), navigation-compose type-safe routes, Coil 3.

**Spec:** `docs/superpowers/specs/2026-11-19-seal-style-ui-redesign-design.md`, section "Download flow (phase 2)" and "Calls made after the builder check".
- **Change to the spec's call:** per-download subtitles use the request's settings copy, not a new `DownloadRequestOptions` field. It has the same effect and touches less download logic.
- **Seal references:**
  - Sheet: `ui/page/download/DownloadSettingsDialog.kt`, the classic sheet in the user's screenshot 2.
  - Page: `ui/page/downloadv2/configure/FormatPage.kt` and `ui/component/FormatItem.kt`, from screenshot 3.
  - Playlist: `ui/page/downloadv2/configure/PlaylistSelectionPage.kt`.

## Global Constraints

- **Workflow:** OpenCode (`deepseek/deepseek-flash`) with `-f <spec.md>`, the spec written with the Write tool. Claude reviews the diff. One commit per task, ending with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- **No new dependencies.** Strings go in both `values` and `values-ar`. Use the Outlined icons.
- **Do not touch:** `core/**`, `data/**` and `rust_core/**`.
  - Exception: `DownloadViewModel` may read the existing `DirectProbe.probe` (already injected).
  - No `DownloadRequestOptions` or `YtDlpCommandBuilder` change.
- **Verification:** `.\gradlew.bat assembleDebug testDebugUnitTest lintDebug` must report BUILD SUCCESSFUL, with no fewer tests than the task states.
- **Settings data:** no DataStore migration. `AppSettings.formatSelection` keeps its meaning as the remembered choice (`true` = Custom). `AppSettings.configureBeforeDownload` already exists (default `true`).

## Review Focus

1. **A direct-file link** (the Rust engine).
   - Expected: no configure sheet; the download starts at once, as today.
   - Covered by the `downloadPath` unit tests, then on the device in Task 5.
2. **A link that was not prefetched**, so the probe has to run when Download is tapped.
   - Expected: the title spinner shows while it probes (up to 5 s), then the sheet appears. A second tap does not start two probes.
   - Test: Task 1 review (`isFetching` guards it), then Task 5.
3. **A playlist link with "playlist" on in the sheet.**
   - Expected: Auto and Custom both open the playlist chooser, because playlists need the lookup. Custom stays enabled.
   - Covered by the `downloadPath` tests.
4. **Back on the format page, or closing it.**
   - Expected: it returns to Home with the link still in the field, and nothing is downloaded.
   - Expected: confirming downloads and returns to Home with the field cleared.
   - Test: Task 3 review, then Task 5.
5. **Subtitle languages picked on the format page.**
   - Expected: that download gets `--sub-langs <picked>`, and the saved settings stay unchanged for later downloads.
   - Test: Task 3 unit test `subtitlesApplyToThisDownloadOnly`.

---

### Task 1: Download routing and the configure state

**Files:**
- Create: `app/src/main/kotlin/com/whale/app/ui/feature/download/DownloadPath.kt`
- Modify: `app/src/main/kotlin/com/whale/app/ui/feature/download/DownloadViewModel.kt`
- Test: `app/src/test/kotlin/com/whale/app/ui/feature/download/DownloadPathTest.kt`

**Interfaces — produces:**
- The routing types:
  ```kotlin
  enum class DownloadPath { Direct, Configure, Quick, Lookup }
  fun downloadPath(isDirect: Boolean, configureFirst: Boolean, custom: Boolean, playlist: Boolean): DownloadPath
  ```
  Rules, in order:
  1. `isDirect` → `Direct`.
  2. `configureFirst` → `Configure`.
  3. `custom || playlist` → `Lookup`.
  4. Otherwise → `Quick`.
- `Sheet.Configure` (a new `data object` in the `Sheet` interface).
- `startDownload(url, settings)` becomes:
  1. Set `isFetching = true` while it runs.
  2. Run `probe.probe(url, settings)`.
  3. Branch on `downloadPath(direct != null, app.configureBeforeDownload, app.formatSelection, settings.downloadPlaylist)`:
     - `Direct` → enqueue as `fetchThenShow` does today for a direct file (`DownloadRequest(url, settings, direct = direct, titleHint = direct.fileName)`), then clear the url.
     - `Configure` → `sheet = Sheet.Configure`.
     - `Quick` → `enqueueQuick`.
     - `Lookup` → `fetchThenShow`.
  4. Set `isFetching = false`, except that `fetchThenShow` manages it itself.
  5. Ignore `onDownloadClicked` while `isFetching` is already true.
- `fun onConfigureConfirmed(custom: Boolean)` does the following in order:
  1. Saves `formatSelection = custom` via `repository.updateAppSettings`.
  2. Sets `sheet = Sheet.None`.
  3. Branches on `downloadPath(false, false, custom, settings.downloadPlaylist)` with fresh `currentDownloadSettings()`: `Quick` → `enqueueQuick`, `Lookup` → `fetchThenShow`.
- `fun setVideoResolution(v: VideoResolutionPreference)` and `fun setAudioCodec(v: AudioCodecPreference)`, next to the existing quick toggles.

- [ ] **Step 1: Write the failing tests** in `DownloadPathTest`:
  - `directLinkSkipsEverything`: `downloadPath(true, true, true, true) == Direct`.
  - `configureShownFirst`: `downloadPath(false, true, false, false) == Configure`.
  - `autoWithoutPlaylistIsQuick`: `downloadPath(false, false, false, false) == Quick`.
  - `customNeedsLookup`: `downloadPath(false, false, true, false) == Lookup`.
  - `playlistNeedsLookupEvenOnAuto`: `downloadPath(false, false, false, true) == Lookup`.
- [ ] **Step 2: Run the tests and check they fail.** Run `.\gradlew.bat testDebugUnitTest --tests "*DownloadPathTest"`. Expected: a compile failure (unresolved `downloadPath`).
- [ ] **Step 3: Implement via OpenCode:** the function, the enum, `Sheet.Configure`, `startDownload`, `onConfigureConfirmed` and the two setters.
  - `DownloadScreen` must still compile: add `Sheet.Configure -> Unit` to its `when`. Task 2 renders the sheet.
- [ ] **Step 4: Verify.** Expected: BUILD SUCCESSFUL, 126 tests.
- [ ] **Step 5: Commit.** `git commit -m "Route downloads through a configure step"`

### Task 2: Configure sheet (Seal `DownloadSettingsDialog`)

**Files:**
- Create: `app/src/main/kotlin/com/whale/app/ui/feature/download/ConfigureSheet.kt`
- Modify:
  - `DownloadScreen.kt`: render it for `Sheet.Configure`.
  - `ui/feature/settings/SettingsComponents.kt`: extract the dialog out of `ChoiceRow` as `fun <T> ChoiceDialog(titleRes: Int, current: T, options: List<Pair<T, Int>>, onSelect: (T) -> Unit, onDismiss: () -> Unit)`. `ChoiceRow` then uses it.
  - Move the resolution and audio-codec option lists out of `SettingsScreen.kt` into `val ResolutionOptions` and `val AudioCodecOptions` in `SettingsComponents.kt`, and use them in both places.
  - `SettingsScreen.kt`, "General" section: replace the `setting_format_selection` switch row with two rows:
    - `SwitchRow(setting_configure_first, a.configureBeforeDownload, ...)` with the hint `setting_configure_first_hint`;
    - `ChoiceRow(setting_default_selection, a.formatSelection, listOf(false to option_auto, true to option_custom))`.
  - Strings (both languages).

**Interfaces:**
- `ConfigureSheet(settings: DownloadSettings, custom: Boolean, onAudioChange: (Boolean) -> Unit, onPlaylistChange, onSubtitleChange, onThumbnailChange: (Boolean) -> Unit, onResolution: (VideoResolutionPreference) -> Unit, onAudioCodec: (AudioCodecPreference) -> Unit, onConfirm: (custom: Boolean) -> Unit, onDismiss: () -> Unit)`.
  - The Auto/Custom pick is local state, initialised from `custom` (`appSettings.formatSelection`).
  - The other choices save immediately through the existing ViewModel setters, as Seal does.
- Layout, top to bottom, inside `ModalBottomSheet(sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true))`, all in a `Column(Modifier.padding(horizontal = 20.dp).verticalScroll(...))`:
  1. **Header:**
     - `Icon(Icons.Outlined.DoneAll)`, centered.
     - `Text(configure_title, headlineSmall, center, padding(vertical = 16.dp))`.
     - `Text(configure_subtitle, bodyMedium, onSurfaceVariant, centered)`.
  2. **Sheet subtitles:** a private `SheetSubtitle(textRes)` = `Text(labelLarge, primary, padding(top = 16.dp, bottom = 8.dp))`, as in Seal `DrawerSheetSubtitle`.
  3. **Download type:** `SheetSubtitle(download_type)`, then a full-width `SingleChoiceSegmentedButtonRow` with two `SegmentedButton`s: Audio (`chip_audio_type`) and Video (`chip_video_type`). It is bound to `settings.extractAudio`.
  4. **Format selection:** `SheetSubtitle(format_selection)`, then a `Row` of two `FilterChip`s: Auto (`option_auto`) and Custom (`option_custom`). The selected one shows a check icon.
  5. **Format preferences:** `SheetSubtitle(format_preferences)`, then a horizontally scrolling `Row` of `AssistChip`s with 8.dp spacing:
     - when not audio: `Icons.Outlined.HighQuality`, labelled with the current resolution's string, opening `ChoiceDialog(setting_resolution, ResolutionOptions)`;
     - always: `Icons.Outlined.AudioFile` + `setting_audio_codec`, opening `ChoiceDialog(..., AudioCodecOptions)`.
  6. **Additional settings:** `SheetSubtitle(additional_settings)`, then a horizontally scrolling `Row` of `FilterChip`s with 8.dp spacing: playlist, subtitles and thumbnail, bound to `downloadPlaylist`, `downloadSubtitle` and `createThumbnail`.
  7. **Actions:** `Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 16.dp), horizontalArrangement = Arrangement.End)`:
     - `OutlinedButton` (`Icons.Outlined.Cancel`, `action_cancel`) → `onDismiss`;
     - 12.dp gap;
     - `Button` (`Icons.Outlined.DownloadDone`, `action_download`) → `onConfirm(customPick)`.
- New strings, as name: English / Arabic:

  | Name | English | Arabic |
  |---|---|---|
  | `configure_title` | Settings before download | ضبط الإعدادات قبل التنزيل |
  | `configure_subtitle` | Customize this download | خصص هذا التحميل |
  | `download_type` | Download type | نوع التحميل |
  | `chip_audio_type` | Audio | الصوت |
  | `chip_video_type` | Video | فيديو |
  | `format_selection` | Format selection | اختيار التنسيق |
  | `option_auto` | Auto | تلقائي |
  | `option_custom` | Custom | مخصص |
  | `format_preferences` | Format preferences | تفضيل التنسيقات |
  | `additional_settings` | Additional settings | إعدادات إضافية |
  | `chip_playlist` | Download playlist | تنزيل قائمة التشغيل |
  | `chip_subtitles` | Download subtitles | تنزيل الترجمات |
  | `chip_thumbnail` | Save thumbnail | احفظ صورة مصغرة |
  | `setting_configure_first` | Configure before download | الضبط قبل التنزيل |
  | `setting_configure_first_hint` | Show download options each time | عرض خيارات التنزيل في كل مرة |
  | `setting_default_selection` | Default format selection | اختيار التنسيق الافتراضي |

  Before adding a string, grep for an existing one with the same meaning and reuse it if found. Delete `setting_format_selection` and its hint if they become unused.

- [ ] **Step 1: Write the OpenCode spec**, with the layout above, the files, and "no logic beyond calling the given callbacks".
- [ ] **Step 2: Run OpenCode and review the diff.** Expected: Settings still shows every other row; `ChoiceRow` behaviour is unchanged.
- [ ] **Step 3: Verify.** Expected: BUILD SUCCESSFUL, 126 tests.
- [ ] **Step 4: Commit.** `git commit -m "Add Seal's configure-before-download sheet"`

### Task 3: Full-screen format page (Seal `FormatPage`)

**Files:**
- Create: `app/src/main/kotlin/com/whale/app/ui/feature/download/FormatPage.kt`
- Delete: `FormatSheet.kt`
- Modify:
  - `DownloadViewModel.kt`:
    - `Sheet.Formats` gains `subtitles: Set<String> = emptySet()`.
    - Add `fun onSubtitleToggled(code: String)`.
    - `onFormatsConfirmed` applies `withSubtitles(settings, sheet.subtitles)`.
  - `DownloadScreen.kt`: `LaunchedEffect(state.sheet is Sheet.Formats) { if (it) onOpenFormats() }`, with a new parameter `onOpenFormats: () -> Unit`.
  - `navigation/WhaleDestination.kt`: add `FormatRoute`.
  - `WhaleRoot.kt`:
    ```kotlin
    animatedComposable<FormatRoute>(direction) {
        val parent = remember(it) { navController.getBackStackEntry<DownloadRoute>() }
        FormatPage(viewModel = hiltViewModel(parent), onClose = back)
    }
    ```
    Home passes `onOpenFormats = { navController.navigate(FormatRoute) { launchSingleTop = true } }`.
- Create: `app/src/main/kotlin/com/whale/app/ui/feature/download/SubtitlePick.kt` with `fun withSubtitles(settings: DownloadSettings, codes: Set<String>): DownloadSettings`.
  - Empty `codes` → `settings` unchanged.
  - Otherwise → `settings.copy(downloadSubtitle = true, subtitleLanguage = codes.sorted().joinToString(","))`.
- Test: `app/src/test/kotlin/com/whale/app/ui/feature/download/SubtitlePickTest.kt`.

**Page layout** (values from Seal `FormatPage.kt` / `FormatItem.kt`):

`FormatPage(viewModel: DownloadViewModel, onClose: () -> Unit)`:
- `sheet = state.sheet as? Sheet.Formats`. When it becomes non-Formats, call `onClose()` once in a `LaunchedEffect`, which covers both confirm and dismiss.
- `BackHandler` and the ✕ both call `viewModel.dismissSheet()`.
- **Scaffold top bar:** `TopAppBar` with `pinnedScrollBehavior`:
  - navigation icon: ✕ (`Icons.Outlined.Close`, `action_close`) → `dismissSheet()`;
  - title: `format_selection`;
  - action: `TextButton(onFormatsConfirmed) { Text(action_download_it) }`. The new string is `Download` / `نزّله`.
- **Body:** `LazyVerticalGrid(columns = GridCells.Adaptive(150.dp), contentPadding = PaddingValues(8.dp), verticalArrangement = spacedBy(8.dp), horizontalArrangement = spacedBy(8.dp))`. Full-span items use `GridItemSpan(maxLineSpan)`.
  1. **Video card** (full span, Seal `FormatVideoPreview`): a `Row`.
     - Left: a 16:9 thumbnail, `height(84.dp)`, `clip(shapes.small)`, with a duration badge bottom-end. The badge is a `Surface(shape = shapes.extraSmall, color = inverseSurface.copy(alpha = 0.8f))` with `labelSmall` text.
     - Right: the title (`titleSmall`, max 2 lines, `byContentDirection`, horizontal padding 12) and the author (`bodySmall`, `onSurfaceVariant`, padding top 3).
  2. **Subtitle languages** (full span; only if `info.subtitles` or `info.automaticCaptions` is non-empty):
     - A header row: `format_subtitles` (labelLarge, primary) and a `TextButton(show_all)` that expands the list.
     - Then a `FlowRow` of `FilterChip`s, one per language code, showing the first 6 until expanded. Manual subtitles come first, then automatic ones not already listed.
     - Each chip label is `SubtitleFormat.name ?: code`; selected = `code in sheet.subtitles`; it calls `onSubtitleToggled(code)`.
  3. **Recommended** (full span): the header `format_suggested`, then a full-width selectable card (the existing `SuggestedCard` content). It is selected when `selection.isEmpty`.
  4. **Format sections**, in this order: audio (`format_audio`), video only (`format_video_only`), then combined (`format_combined`).
     - Each section has a full-span header row with its title on one side and, when the section has more than 6 items, `TextButton(show_all_items, count)` (`عرض كل %d العناصر` / `Show all %d items`) on the other.
     - Then the first 6 formats as grid cells until expanded.
     - Each cell is a private `FormatCell`:
       - `clip(shapes.medium)`, `border(1.dp, if selected primary else outlineVariant, shapes.medium)`, `background(if selected primaryContainer else surface)`, `clickable`.
       - Inside, `Column(padding(12.dp))`: the format name (`titleSmall`, max 2 lines, LTR-isolated); then size and bitrate (`labelMedium`, padding top 6); then container and codecs (`labelMedium`, padding top 2).
       - Animate colours with `animateColorAsState`.

**Unit tests** in `SubtitlePickTest`:
- `noSubtitlesKeepsSettings`: `withSubtitles(s, emptySet()) == s`.
- `subtitlesApplyToThisDownloadOnly`: `withSubtitles(DownloadSettings(), setOf("en", "ar"))` gives `downloadSubtitle == true` and `subtitleLanguage == "ar,en"`, and the original object is unchanged.

- [ ] **Step 1: Write the failing tests;** run them. Expected: FAIL (unresolved `withSubtitles`).
- [ ] **Step 2: Write the OpenCode spec and run it.** Delete `FormatSheet.kt`; move the reusable bits (`SuggestedCard` text, format details) into `FormatPage.kt`.
- [ ] **Step 3: Review the diff.**
  - Expected: no `FormatSheet` reference.
  - Expected: the page closes itself on confirm and on dismiss.
  - Expected: Home keeps the URL on dismiss.
- [ ] **Step 4: Verify.** Expected: BUILD SUCCESSFUL, 128 tests.
- [ ] **Step 5: Commit.** `git commit -m "Replace the format sheet with Seal's format page"`

### Task 4: Playlist chooser restyle (Seal `PlaylistSelectionPage`)

**Files:** Modify `app/src/main/kotlin/com/whale/app/ui/feature/download/PlaylistSheet.kt` (styling only; keep it a sheet and keep its callbacks).

**Interfaces:**
- **Header:** the playlist title (`titleMedium`, `byContentDirection`), then a row with the "select all" `TriStateCheckbox` and the text `playlist_selected_count` (`%d selected` / `تم تحديد %d`).
- **Rows** (Seal `PlaylistItem`): `Row(fillMaxWidth().clickable { onToggle(position) }.padding(vertical = 4.dp))` containing:
  - a `Checkbox(checked, null)` with `padding(start = 4.dp, end = 12.dp)`;
  - a thumbnail: `padding(4.dp).weight(1f)`, 16:9 aspect ratio, `clip(shapes.extraSmall)`;
  - a text `Column(padding(vertical = 4.dp).weight(3f))`, containing the title (`titleSmall`, 2 lines) and the uploader (`bodySmall`, `onSurfaceVariant`, padding top 2).
- **Actions** at the bottom: Cancel (outlined) and Download (filled), as in the configure sheet.

- [ ] **Step 1: Write the OpenCode spec, run it, and review the diff.**
- [ ] **Step 2: Verify.** Expected: BUILD SUCCESSFUL, 128 tests.
- [ ] **Step 3: Commit.** `git commit -m "Restyle the playlist chooser like Seal"`

### Task 5: Release device test

- [ ] **Step 1:** Build with `.\gradlew.bat assembleRelease`. Ask the user, then run `adb install -r` and `adb logcat -c`.
- [ ] **Step 2: YouTube link** (`https://www.youtube.com/watch?v=jNQXAC9IVRw`). Tap Download.
  - Expected: the sheet matches screenshot 2: header, Audio/Video segmented row, Auto/Custom chips, preference chips, additional chips, Cancel and Download.
  - Take a screenshot to compare.
- [ ] **Step 3: Auto.**
  - Expected: the sheet closes and the Home progress line starts.
  - Expected: the download completes and appears in Downloads.
- [ ] **Step 4: Custom.**
  - Expected: the format page opens with the shared-axis transition and matches screenshot 3 (video card, subtitles if the video has any, a highlighted "Recommended" card, a 2-column grid, "show all").
  - Pick an audio format and tap "نزّله". Expected: back on Home, and the download runs.
- [ ] **Step 5: Custom, then Back and ✕.** Expected: back on Home with the link still in the field, and nothing in Queue.
- [ ] **Step 6: Direct Sintel link.** Expected: no sheet; the download starts. Cancel it from Home.
- [ ] **Step 7: Settings.** Turn off "الضبط قبل التنزيل".
  - Expected: Download skips the sheet and uses the remembered Auto/Custom choice.
  - Turn the setting back on afterwards.
- [ ] **Step 8: Subtitles.** On a video with subtitles, pick one language on the format page, then download.
  - Expected: the file with the `.vtt`/embedded subtitle is in `Download/Whale`.
  - Expected: Settings → subtitle language is unchanged.
- [ ] **Step 9: Jank and logcat.**
  - Rerun phase 1's gfxinfo loop. Expected: ≤ 3% janky.
  - Expected: no `com.whale.app` crash in `adb logcat -b crash`.

---

**Phase 2 is done when:**
- Tasks 1–4 are committed.
- Every "Expected" in Task 5 was observed.
- `HANDOFF.md` is updated for phase 3 (the Downloads list) and not committed.
