# Seal-Style UI Redesign — Design

Date: 2026-11-19. Status: draft, awaiting user approval.

## Intent

The user wants whale to look and move like Seal (`JunkFood02/Seal`): the same layout, the same small details, and fast, steady screen transitions. The quality bar is "an official, expert-made Android app with no rough edges". The reference is the user's 8 annotated screenshots (Seal home, Seal configure sheet, Seal format page, Seal downloads list and selection, plus whale's current home and downloads screens with the parts to remove crossed out).

## Goals

- Every screen follows Seal's layout, spacing, shapes, icons (Outlined set) and motion.
- Screen changes use Seal's transitions: Material shared-axis X with Seal's offsets and easings, plus predictive back. Measured on the device: janky frames ≤ 3% over a navigation run (the current build measured 3.33%).
- Nothing whale can do today is lost: direct-link (Rust) downloads, Pause/Resume, restore after restart, playlists, every existing setting, history search, filters, details and per-item menu.

## Non-goals

- Seal's custom-command (terminal) feature. whale has a `CommandTemplate` table but no UI; it stays that way.
- Seal's v2 home (`DownloadPageV2`). The reference is Seal's classic home (`ui/page/download/DownloadPage.kt`), which matches screenshot 1.
- New dependencies, baseline profiles, a theme or colour change. whale's existing `WhaleTheme` colours stay.
- Changes to download logic, the Rust engine, or storage.

## Anti-goals (a failure even if it works)

- A redesign that breaks Pause/Resume, restore, or the direct-link path.
- Transitions that stutter or look different from Seal's.
- Any UI string present in English but missing in Arabic, or mirrored wrongly in RTL.

## Constraints

- whale and Seal are both GPL-3.0. Seal's `ui/common/motion/*` files are Apache-2.0 (from SOUP). Code may be ported with attribution in a file header comment; the preferred route is to read Seal's values and write whale's own code.
- Architecture stays: Compose + Hilt ViewModels + `DownloadManager`. Versions only in `libs.versions.toml`.
- Strings go into both `values/strings.xml` and `values-ar/strings.xml`.
- Workflow per the user's `CLAUDE.md`: a plan per phase, OpenCode writes the code, Claude reviews, a device test per phase.

## Approaches

1. **Rebuild inside whale, with Seal's source as the measuring reference (chosen by the user).** Read Seal's exact dimensions, shapes and motion specs; implement them on whale's ViewModels and download pipeline. Port a small file verbatim only where that is simplest (the shared-axis transitions), with attribution. High fidelity without touching tested download logic.
2. Port Seal's screens wholesale and adapt them. Fastest to the same look, but the screens are wired to Seal's downloader, preference singletons and component library: lots of dead code, and the highest risk to the Rust/Pause paths.
3. Imitate from screenshots only. Cheapest, but misses the small details the user asked for.

## The design

### Navigation and motion (phase 1)

- Remove the floating `PillNavBar`, `LocalBottomBarHidden`, `PillBarClearance` and `TopLevelDestination`. Home is the start destination; Queue, Downloads and Settings are pushed routes with a back arrow.
- Every route uses Seal's `animatedComposable` transition values (`ui/common/AnimatedComposable.kt`: enter/exit/popEnter/popExit built from `materialSharedAxisXIn/Out` with `initialOffset = 0.10f`, and the predictive-back variant). Port `MaterialSharedAxis.kt` and `MotionConstants.kt` (Apache-2.0) into `ui/theme/motion/`, keeping their license headers. `WhaleMotion` springs stay for in-screen effects.
- A shared link arriving while another route is open pops back to Home (as Seal does).

### Home (phase 1) — Seal `DownloadPage.kt`

```
[⚙]                 [⏬³] [▶︎▤]
  Whale  ◌                       ← displaySmall, spinner while fetching
  جارٍ التنزيل…                   ← bodySmall, only while a task runs
┌ رابط الفيديو ───────────── ✕ ┐  ← OutlinedTextField, maxLines 3, clear button only
└──────────────────────────────┘
 ━━━━━━━━━━━━━──────   45.0%     ← current task only
 (أُلغي / خطأ: ErrorMessage card with "copy report")
                              (📋)  ← FloatingActionButton ×2, vertical padding 12dp
                              (⬇)
```

- `Scaffold` with `TopAppBar(title = {})`, padding 8dp horizontal. Navigation icon: Settings (`Icons.Outlined.Settings`). Actions: Queue (`Icons.Outlined.Downloading`, with a `Badge` showing the number of active tasks when > 0) and Downloads (`Icons.Outlined.Subscriptions`). Tooltips on all three.
- Body: Seal's `TitleWithProgressIndicator` (padding start 12/top 24, title padding 12 horizontal, 12 top, 3 bottom), then a column with padding 24 horizontal and 24 top holding the URL field (padding 16 vertical), the progress row (bar weight 0.75, clipped `shapes.large`, text weight 0.25, progress animated with a 300 ms `FastOutSlowInEasing` tween), and the error card.
- "Current task" = the most recently enqueued task, shown while it is active and after it finishes until the user enters a new URL or starts another download. Paused shows the bar frozen with the "Paused" label. Indeterminate (unknown size) uses the indeterminate bar.
- Removed from Home: quick-option chips, the big Download button, the recent-task list, and the snackbar for fetch errors (replaced by the error card).
- The paste FAB fills the field from the clipboard; the download FAB runs the download flow (phase 2 adds the configure sheet; until then it behaves as today).

### Queue page (phase 1)

- New route. Large title "قائمة الانتظار" / "Queue", back arrow, and a "clear finished" action.
- Lists every task with the existing `TaskCard` actions (Pause, Resume, Cancel, Retry, Remove, Open, Copy error), restyled flat as Seal's `DownloadQueueItem.kt` (thumbnail `shapes.extraSmall`, no rounded card background). Empty state text when there are no tasks.

### Download flow (phase 2) — Seal `DownloadDialogV2.kt` and `FormatPage.kt`

- Tapping Download on a non-direct link opens the configure sheet every time while the existing `AppSettings.configureBeforeDownload` is on (default on). Direct links skip it, as today.
- Sheet (`ModalBottomSheet`), top to bottom as in screenshot 2:
  - icon, title "ضبط الإعدادات قبل التنزيل", subtitle;
  - download type: a single-choice segmented button with Audio / Video (→ `DownloadSettings.extractAudio`);
  - format selection: two choice chips, Auto (preset) and Custom;
  - format preferences: a horizontal row of chips showing the current video resolution / audio format, each opening the existing preference choice dialog;
  - additional settings: chips for playlist, subtitles, thumbnail (the settings removed from Home);
  - buttons: Cancel (outlined) and Download (filled).
  Choices persist to `DownloadSettings` / `AppSettings` as the Home chips do today.
- Auto enqueues immediately with the saved preferences. Custom fetches info (reusing the prefetch) and opens the format page.
- The Auto/Custom choice replaces `AppSettings.formatSelection` (it is the remembered choice). With `configureBeforeDownload` off, the download FAB uses the remembered choice directly.
- Format page: a full-screen route replacing `FormatSheet`: top bar with close (✕), title "اختيار التنسيق" and a "نزّله" text action; video card (16:9 thumbnail with duration badge, title, uploader, more-menu); subtitle-language chips with "show all" when `VideoInfo.subtitles`/`automaticCaptions` are non-empty; "Recommended" full-width card (selected by default); then Audio, Video-only and Combined sections as a 2-column grid of format cards, each section collapsed to its first rows with "عرض كل N العناصر". Selection rules stay those of `FormatSelection`.
- Playlist links keep the existing playlist chooser, restyled to Seal's `PlaylistSelectionPage.kt`.

### Downloads list (phase 3) — Seal `VideoListPage.kt` and `VideoListItem.kt`

- Rows: full width, no clip, no press-scale, padding 12dp; thumbnail height 90dp, 16:9 (1:1 for audio), `shapes.extraSmall`; the checkbox animates in at the start with padding start 4 / end 16. Pressed and selected rows show the plain full-width ripple/highlight (screenshot 6), not a rounded card.
- Selection mode uses `selectable`; the bottom bar is a `BottomAppBar` with a `TriStateCheckbox` (select all), the text "N ملف(ات) فيديو، M ملف(ات) صوت" and a `DeleteSweep` action (screenshot 8).
- Top bar: back arrow, large title, search and more actions; filter chips row as today. Detail sheet and per-item menu keep their actions, restyled.

### Settings (phase 4) — Seal `SettingsPage.kt` and `PreferenceItems.kt`

- The main settings page becomes a large title plus category rows (icon, title, one-line description). Each category opens its own page: General, Download directory & storage, Format (video/audio), Subtitles, Network, Appearance.
- Every existing row moves into one category, restyled as Seal's `PreferenceSwitch` / `PreferenceItem` (leading icon, title, description). No setting is removed.

## Testing per phase

- `.\gradlew.bat assembleDebug testDebugUnitTest lintDebug` passes with no fewer than 117 tests; new ViewModel logic (current-task selection, Auto/Custom routing, remembered choice) gets unit tests.
- Release APK on the user's SM-S928B over adb, Arabic UI: screenshots of each changed screen next to the matching Seal screenshot; `dumpsys gfxinfo` over a navigation run (≤ 3% janky); a direct-link download with Pause/Resume and a YouTube download as regressions; logcat free of crashes.

## Calls made after the builder check (Claude's, user may override)

- **Subtitle chips on the format page are per-download**, as in Seal: one nullable `subtitleLanguage` field is added to `DownloadRequestOptions` and passed to the command builder when set. This is the only download-logic change in the redesign.
- **Migration of `formatSelection`:** it becomes the remembered Auto/Custom choice with no data change: `true` = Custom, `false` = Auto, so today's users keep today's behaviour. Its Settings row is replaced by two rows in General: "Configure before download" (`configureBeforeDownload`, which has no row today) and "Default format selection" (Auto/Custom).
- **Jank gate procedure:** warm start, scripted adb loop Home → Queue → back → Downloads → back → Settings → back, ×10, then `dumpsys gfxinfo`. Target ≤ 3% janky; a result above 3% but not worse than the 3.33% baseline is reported and accepted, worse blocks the phase.
- **Settings categories:** yt-dlp update rows and SponsorBlock go into General (as in Seal); a seventh category "About" holds version and license.
- **RTL (user's decision):** horizontal transitions follow the layout direction. In Arabic a pushed page enters from the left and pops back out to the left, mirroring Seal's LTR motion. Seal's absolute pixel offsets are multiplied by -1 when `LocalLayoutDirection` is `Rtl`.
- **Predictive-back enter offset** is 0.15f, matching Seal's `animatedComposablePredictiveBack`.
- The format page shares `DownloadViewModel` with Home through the Home back-stack entry.

## Left to the builder

- Exact icon choices where Seal has no equivalent (the Queue icon), empty-state wording, and component file layout under `ui/components/`.
- Whether to port `MaterialSharedAxis.kt` verbatim or rewrite it, as long as the values match.
