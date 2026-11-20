# Seal UI Polish Round — Implementation Plan

**Goal:** Five fixes from the user's annotated screenshots (2026-11-20).

1. Swiping back from the screen edge animates exactly like the back arrow (images 1–3).
2. Audio and video thumbnails in Downloads share one size (image 4).
3. The Downloads overflow menu becomes Seal's Export / Import, replacing "Select all" (images 5–6).
4. Search opens Seal's way (image 7).
5. A final review pass over every page's motion and layout.

**Spec references:**
- Seal `ui/common/AnimatedComposable.kt`
- `ui/page/videolist/VideoListPage.kt` (lines ~296–360 for the menu, ~450–470 for search)
- `ui/component/SearchBar.kt`
- `ui/page/videolist/ExportImportDialog.kt`

## Global Constraints

- **Workflow:** OpenCode writes the code from spec files, Claude reviews the diff, and each task gets its own commit with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- **Scope:** no new dependencies. Strings go in both `values` and `values-ar`. Use the Outlined icons.
- **Verification:** build, tests (132 or more) and lint, then a phone check with the battery above 30%.

## Review Focus

1. **Back gesture cancelled halfway.** Expected: the page slides back into place with no scale jump.
2. **Importing a backup that contains files already in history.** Expected: no duplicates, because `insertAll` ignores rows with an existing unique `filePath`. The snackbar reports the number added.
3. **Importing a corrupt or foreign JSON file.** Expected: a snackbar error, and the history is untouched.
4. **Search open, then Back.** Expected: Back closes search first, with the field animating away, then leaves the page.
5. **Selection still reachable.** "Select all" leaves the menu, but long-press still starts selection, and the selection bar's tri-state checkbox still selects all (as in Seal).

---

### Task 1: One back motion (images 1–3)

**File:** `app/src/main/kotlin/com/whale/app/ui/theme/motion/AnimatedComposable.kt`.

- Remove the SDK ≥ 34 predictive-back branch: the `scaleIn` / `scaleOut` and the 0.15 enter offset.
- Every route then uses the single shared-axis set:
  - enter: +10%;
  - exit: −10%;
  - popEnter: −10%;
  - popExit: +10%.
  Each is multiplied by `direction`.
- Navigation-compose still drives these transitions from the swipe, so the gesture and the arrow look identical.
- Delete the constants and easings this leaves unused.

**Commit:** `Use the same motion for the back gesture and the back arrow`.

### Task 2: Uniform thumbnails (image 4)

**File:** `ui/feature/downloads/DownloadsScreen.kt`, `Thumbnail`.

- Use `aspectRatio(16f / 9f)` for every item, so audio is no longer 1:1.
- Keep the 90 dp height, the `extraSmall` clip and `ContentScale.Crop`.
- Drop the `isAudio` parameter if it becomes unused.

**Commit:** `Use one thumbnail size for audio and video`.

### Task 3: Export / Import menu (images 5–6), Seal `ExportImportDialog`

**Files:**
- `ui/feature/downloads/DownloadsScreen.kt`: the menu and the two dialogs.
- `ui/feature/downloads/DownloadsViewModel.kt`: `exportHistory` and `importHistory`.
- New `ui/feature/downloads/HistoryBackup.kt`: pure encode and decode.
- Strings.
- Test: `app/src/test/kotlin/com/whale/app/ui/feature/downloads/HistoryBackupTest.kt`.

**Interfaces:**
```kotlin
enum class BackupType { FullBackup, UrlList }
object HistoryBackup {
    fun encode(items: List<DownloadedVideoEntity>, type: BackupType): String
    fun decode(text: String): List<DownloadedVideoEntity>
}
```
- `encode`:
  - `FullBackup` writes a JSON array of the entities via kotlinx.serialization (`Json { prettyPrint = true }`).
  - `UrlList` writes one url per line, distinct.
- `decode` parses a full-backup JSON array, returns entities with `id = 0` so Room assigns new ids, and throws `IllegalArgumentException` on anything else.

**ViewModel:**
- `suspend fun exportHistory(type: BackupType): String` returns `HistoryBackup.encode(dao.getAll(), type)`.
- `fun importHistory(text: String, onResult: (added: Int?) -> Unit)` does the following:
  1. Decodes the text; a failure calls `onResult(null)`.
  2. Inserts via `insertAll`.
  3. Reports `afterCount - beforeCount`.

**Menu** (Seal):
- The `MoreVert` `DropdownMenu` has two items: `Icons.Outlined.Output` "استخراج" / "Export", and `Icons.Outlined.Restore` "استرداد" / "Import".
- Remove "Select all".

**Dialogs:**
- **Export dialog:**
  - title: "تصدير سجل التنزيلات" / "Export download history";
  - two radio rows: "نسخة احتياطية كاملة" / "Full backup" (default) and "روابط الفيديوهات" / "Video URLs";
  - confirm "تصدير" / "Export": launches `ActivityResultContracts.CreateDocument("application/json")` for a full backup, or `CreateDocument("text/plain")` for URLs, with file names `whale-history.json` / `whale-urls.txt`;
  - writes the text through `contentResolver.openOutputStream`, then shows a snackbar "تم التصدير" / "Exported".
- **Import:**
  - the menu item launches `OpenDocument(arrayOf("application/json", "text/plain", "*/*"))`;
  - reads the text;
  - calls `importHistory`;
  - shows the snackbar "أُضيف %d عنصر" / "Added %d items", or "ملف غير صالح" / "Not a valid backup file".
- **Concurrency:** file I/O runs on `Dispatchers.IO`, inside `scope.launch` with `withContext`.

**Tests** (`HistoryBackupTest`):
- `fullBackupRoundTrips`: encode two entities, decode, and get the same titles, urls and paths with `id = 0`.
- `urlListIsOneDistinctUrlPerLine`.
- `decodeRejectsGarbage`: `assertThrows<IllegalArgumentException>` on `"hello"`.

**Commit:** `Add Seal's export and import to the Downloads menu`.

### Task 4: Seal search (image 7)

**File:** `ui/feature/downloads/DownloadsScreen.kt`.

- **Top bar:** the `LargeTopAppBar` always stays.
  - The search action becomes an `IconToggleButton(checked = state.searchOpen, onCheckedChange = { if (it) openSearch() else closeSearch() })`. When checked it shows `Icons.Outlined.Search`, tinted `primary` with a `secondaryContainer` circle.
  - Remove today's top-bar swap to an `OutlinedTextField`.
- **Search field:** the first `LazyColumn` item becomes a `Column`:
  - `AnimatedVisibility(visible = state.searchOpen, enter = expandVertically(WhaleMotion.spatial()) + fadeIn(WhaleMotion.effects()), exit = shrinkVertically(WhaleMotion.spatial()) + fadeOut(WhaleMotion.effects()))` wraps a private `SealSearchBar`:
    - `Surface(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer)`;
    - a `Row`: 16.dp spacer, `Icon(Icons.Outlined.Search, tint = onSurfaceVariant)`, then a `TextField` with transparent container and indicator colors, the placeholder `search_downloads`, `singleLine`, `weight(1f)`, auto-focused on open;
    - the trailing clear button `Icons.Outlined.Clear` appears when the query is non-empty.
  - Then `FilterRow`.
- **Back:** keep both `BackHandler`s as they are.

**Commit:** `Open search the way Seal does`.

### Task 5: Review pass and device check

- **Motion review:** every page's enter, exit and back by gesture and by arrow (Home, Queue, Downloads, Settings, each category, Format). Also the sheets' close animations, search open and close, and selection enter and exit.
- **Layout review:** top-bar alignment and padding consistency (`LargeTopAppBar` everywhere except Home and Format), RTL mirroring, ellipsis on long titles.
- **Device checks:**
  - A screenshot per changed screen.
  - Export, then import the same file. Expected: "Added 0 items".
  - The jank loop. Expected: ≤ 3.33% warm.
  - logcat. Expected: no crashes.
- Anything found that needs more than a 1–3 line fix is reported to the user, not silently fixed.
- **Commit** any small fixes: `Polish motion and layout after review`.
