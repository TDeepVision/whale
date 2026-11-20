# Seal UI Phase 4: Settings Categories — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Settings opens on a Seal-style list of categories, each with an icon, a title and a one-line description. Each category opens its own page with Seal's page transition. Every existing setting stays reachable.

**Architecture:**
- One `enum class SettingsCategory` carries each category's icon, title, description and the rows it shows.
- `SettingsScreen` gets a `category: SettingsCategory?` parameter:
  - `null` renders the category list;
  - a value renders that category's rows, which are today's `item { ... }` blocks moved without change into one `LazyListScope` function per category.
- Navigation adds one typed route with an argument, `SettingsCategoryRoute(name: String)`, using the existing `animatedComposable`.
- No settings logic or data changes.

**Tech Stack:** Compose Material 3 (`LargeTopAppBar`), navigation-compose type-safe routes with arguments.

**Spec:** `docs/superpowers/specs/2026-11-19-seal-style-ui-redesign-design.md`, section "Settings (phase 4)", and "Calls made after the builder check". yt-dlp and SponsorBlock go in General, and "About" is a seventh category. Seal source: `ui/page/settings/SettingsPage.kt` and `ui/component/SettingItem.kt`.

## Global Constraints

- **Workflow:** OpenCode with `-f <spec.md>` (the spec is written with the Write tool). Claude reviews the diff. One commit per task, ending with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- **Moving rows:** rows are moved, never rewritten. Every `SwitchRow`, `ChoiceRow`, `TextRow`, `ValueRow`, `MultiChoiceRow`, folder picker and yt-dlp update row keeps its exact code and its `enabled =` dependencies.
- **Scope:** no new dependencies. New strings go in both `values` and `values-ar`. Use the Outlined icons.
- **Verification:** `.\gradlew.bat assembleDebug testDebugUnitTest lintDebug` must report BUILD SUCCESSFUL with 132 tests.

## Category map

The section names below are today's `SectionHeader`s in `SettingsScreen.kt`.

| Category | Icon | Title / description (EN — AR) | Rows (today's sections) |
|---|---|---|---|
| `General` | `Icons.Outlined.SettingsApplications` | General — عام / "Download flow, notifications, yt-dlp" — "مسار التنزيل والإشعارات وyt-dlp" | `settings_general` + `settings_ytdlp` + the SponsorBlock rows (`setting_sponsorblock`, `setting_sponsorblock_categories`) |
| `Download` | `Icons.Outlined.Download` | Download — التنزيل / "Files, metadata, archive" — "الملفات والبيانات الوصفية والأرشيف" | `settings_download` |
| `Storage` | `Icons.Outlined.Folder` | Download folder — مجلد التنزيل / "Where files are saved" — "مكان حفظ الملفات" | `settings_storage` |
| `Format` | `Icons.Outlined.VideoFile` | Format — التنسيق / "Quality, codecs, conversion" — "الجودة والترميز والتحويل" | `settings_format` |
| `Subtitles` | `Icons.Outlined.Subtitles` | Subtitles — الترجمات / "Languages, embedding" — "اللغات والدمج" | `settings_subtitles`, without the SponsorBlock rows |
| `Network` | `Icons.Outlined.SignalCellularAlt` | Network — الشبكة / "Speed, proxy, user agent" — "السرعة والوكيل ووكيل المستخدم" | `settings_network` |
| `Appearance` | `Icons.Outlined.Palette` | Appearance — المظهر / "Theme and language" — "السمة واللغة" | `settings_appearance` |
| `About` | `Icons.Outlined.Info` | About — حول / "Version and license" — "الإصدار والترخيص" | `settings_about` |

- Reuse an existing title string where one exists (for example `settings_general`); add only the missing titles and the descriptions.
- Order the enum as in the table.

## Review Focus

1. **A row that depends on another row** (for example "keep subtitles" is enabled only by "embed subtitles").
   - Expected: both rows are on the same page and still enable or disable each other live.
   - Test: Task 1 diff review, then on the device in Task 2.
2. **The folder picker and the yt-dlp "update now" button.**
   - Expected: these use launchers and the ViewModel scope inside `SettingsScreen`, and they still work from their category page.
   - Test: Task 2.
3. **Back from a category page.**
   - Expected: it returns to the category list, then to Home, with the same transitions.
   - Test: Task 2.
4. **A shared link arriving while a category page is open.**
   - Expected: the app pops to Home (the existing `popBackStack<DownloadRoute>` handles any depth).
   - Test: Task 2.
5. **Nothing lost.**
   - Expected: the number of setting rows across all categories equals today's count.
   - Test: Task 1 Step 1 test.

---

### Task 1: Categories and category pages

**Files:**
- Create: `app/src/main/kotlin/com/whale/app/ui/feature/settings/SettingsCategory.kt`
- Modify: `app/src/main/kotlin/com/whale/app/ui/feature/settings/SettingsScreen.kt`
- Modify: `app/src/main/kotlin/com/whale/app/ui/navigation/WhaleDestination.kt`
- Modify: `app/src/main/kotlin/com/whale/app/ui/WhaleRoot.kt`
- Strings.
- Test: `app/src/test/kotlin/com/whale/app/ui/feature/settings/SettingsCategoryTest.kt`

**Interfaces:**
- The category type:
  ```kotlin
  enum class SettingsCategory(val icon: ImageVector, @StringRes val titleRes: Int, @StringRes val descriptionRes: Int)
  ```
  Its entries follow the table above.
- The new route: `@Serializable data class SettingsCategoryRoute(val name: String)`, where `name` is `SettingsCategory.name`.
- The screen signature:
  ```kotlin
  SettingsScreen(category: SettingsCategory?, onNavigateBack: () -> Unit, onOpenCategory: (SettingsCategory) -> Unit = {}, viewModel: SettingsViewModel = hiltViewModel())
  ```
  - **Top bar:** a `Scaffold` with a `LargeTopAppBar`, using `exitUntilCollapsedScrollBehavior`. The title is `screen_settings_title` when `category == null`, otherwise the category's title. The navigation icon is the back arrow. This replaces today's back `IconButton` item and `displaySmall` title item.
  - **`category == null`:** one row per category, a private `CategoryItem` matching Seal `SettingItem`:
    - container: `Row(Modifier.fillMaxWidth().clickable { onOpenCategory(it) }.padding(horizontal = 16.dp, vertical = 20.dp), verticalAlignment = CenterVertically)`;
    - icon: `Icon(icon, null, Modifier.padding(end = 16.dp).size(24.dp), tint = MaterialTheme.colorScheme.secondary)`;
    - text: a `Column(Modifier.weight(1f))` with the title (`titleLarge`, max 1 line) and the description (`bodyMedium`, `onSurfaceVariant`, max 1 line, ellipsis).
  - **`category != null`:** call the matching private `LazyListScope.generalRows(...)`, `downloadRows(...)` and so on. Each holds the original `item { }` blocks moved verbatim, without their `SectionHeader`. General keeps two sub-headers so it still reads clearly: the `settings_ytdlp` `SectionHeader` before the yt-dlp rows, and a `settings_sponsorblock` header before SponsorBlock (reuse an existing string if present).
- `WhaleRoot`:
  - `animatedComposable<SettingsRoute>`: `SettingsScreen(category = null, onNavigateBack = back, onOpenCategory = { navController.navigate(SettingsCategoryRoute(it.name)) { launchSingleTop = true } })`.
  - `animatedComposable<SettingsCategoryRoute> { entry -> SettingsScreen(category = SettingsCategory.valueOf(entry.toRoute<SettingsCategoryRoute>().name), onNavigateBack = back) }`.
  - `animatedComposable` already passes the entry. Keep its signature, and use `toRoute` from `androidx.navigation.toRoute`.

- [ ] **Step 1: Write the failing test** `SettingsCategoryTest`:
  - `eightCategoriesInOrder`: `SettingsCategory.entries.map { it.name } == listOf("General", "Download", "Storage", "Format", "Subtitles", "Network", "Appearance", "About")`.
- [ ] **Step 2: Run it and check it fails** (unresolved).
- [ ] **Step 3: Implement via OpenCode,** with the table and interfaces above. Before running, count the rows in today's `SettingsScreen.kt` (`grep -c "item {"`). OpenCode must report the per-category counts, and their sum must equal today's count minus the 2 removed header items and minus the 9 `SectionHeader` items.
- [ ] **Step 4: Review the diff.**
  - Expected: each moved block is byte-identical apart from indentation.
  - Expected: no row was dropped.
  - Expected: `enabled =` dependencies stay on the same page.
- [ ] **Step 5: Verify.** Expected: 132 tests and 0 lint errors.
- [ ] **Step 6: Commit:** `git commit -m "Split Settings into Seal-style categories"`.

### Task 2: Release device test

- [ ] **Step 1:** Ask the user, then install the release APK. The battery must be above 30%.
- [ ] **Step 2: Settings.** Expected: the large title and 8 category rows with icons and descriptions, matching Seal's settings page.
- [ ] **Step 3: Open each category.**
  - Expected: the transition goes left in Arabic, and the page shows that category's rows.
  - Toggle "embed subtitles" and check that "keep subtitles" enables live.
- [ ] **Step 4: Storage → folder picker** opens the system picker; cancel it. Then **General → yt-dlp "update now"** shows its progress or result.
- [ ] **Step 5: Back:** category → list → Home. Then share a link while a category page is open. Expected: Home with the link.
- [ ] **Step 6: Jank loop** (phase 3's loop plus Settings → General → back). Expected: ≤ 3.33% warm. Also check logcat for crashes.

---

**Phase 4 is done when:**
- Task 1 is committed.
- Task 2 is observed.
- `HANDOFF.md` records that the redesign is complete, with any polish follow-ups.

**Out of scope:** per-row leading icons. Seal has them, but choosing about 45 icons is design work the user did not ask for; it can be a follow-up.
