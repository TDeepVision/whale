# Seal-exact Settings, Themes, Icon and Social-download Check — Implementation Plan

> **For agentic workers:** execution follows the user's global CLAUDE.md: OpenCode (`deepseek/deepseek-flash#max`) writes the code from one spec per task; Claude reviews `git diff`, builds, tests and checks on the device. Steps use `- [ ]`.

**Goal:** whale's Settings look, are laid out and move exactly like Seal's (the user's 10 screenshots plus Seal on the same phone), including Seal's ready-made theme palettes, every missing Seal feature behind those rows working, the orca launcher icon, and a measured check of non-YouTube downloads.

**Architecture:** Port Seal's preference row components and its local `:color` (Monet/HCT) code into whale as sources (GPL-3 / Apache-2.0, credited in `NOTICE.md`, header on each ported file). Settings become 8 Seal categories, each a page built only from the ported rows. Theme state (`seedColor`, `paletteStyleIndex`, `dynamicColor`, `highContrast`) lives in `AppSettings` and feeds `WhaleTheme`.

**Tech stack:** Kotlin, Compose Material3, Hilt, DataStore (`SettingsRepository`), Room (existing `CommandTemplateEntity`, `CookieProfileEntity`), youtubedl-android, Rust engine (`DirectProbe`).

**Spec / reference:** Seal sources and the extracted metrics in a local scratch file (copied to `docs/superpowers/specs/2026-11-29-seal-settings-reference.md` in Task 0). The user's screenshots win wherever they differ from Seal's current source.

## Global Constraints
- Reply to the user in Arabic; specs/plans in English. One commit per task, ending `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Never commit `HANDOFF.md`.
- No new external Gradle dependency. The color code is vendored as source.
- Exact metrics from the reference: rows `padding(8,12)`, icon `padding(start 8, end 16)` size 24 tint `onSurfaceVariant`; title `titleMedium` max 2 lines; description `bodyMedium` `onSurfaceVariant`; disabled alpha 0.62; switch-with-divider divider 32×1 dp, `onSurface` α0.3, `padding(h 8)`; checked switch thumb shows `Icons.Outlined.Check` at `SwitchDefaults.IconSize`; section header `labelLarge` `primary`, padding(start 16, top 20, bottom 8); category list row `padding(16,20)`, icon tint `primary`, title `titleLarge` 1 line, 2 dp spacer, description `bodyMedium` 2 lines; Settings root top bar title `displaySmall`, expanded height `LargeAppBarExpandedHeight + 24.dp`.
- Categories, in this order (screenshot 7): General, Download directory, Format, Network, Custom commands, Look & feel, Interface & interaction, About. No Troubleshooting.
- Arabic strings must match the screenshots word for word (e.g. "طلع الصوت بس", "ماش رفضونا." are the user's own texts on their Seal build; use them as shown).
- Transitions: keep the existing `animatedComposable` shared-axis + `pagePopEnter/Exit` (0.9 shrink). Subpages (Subtitles, Cookies, Dark theme, Language, Command templates) use the same route helper.
- Device steps: before each tap check `mCurrentFocus`; the user approved installing whale and opening Seal on `R5CY523FC4A`.

## Review Focus
1. Theme choice applied while a page is open must recolor instantly with no flash of the old scheme and survive app restart and process death. Test: `ThemeSettingsTest` round-trips the four fields through `SettingsRepository`.
2. Dynamic color on Android < 12 must not crash; the row is hidden there. Test in Task 2.
3. Disabled rows (e.g. Crop artwork when Embed metadata is off; video rows when "audio only" is on) must ignore taps and show at α0.62. Test: Compose UI test in Task 3.
4. Custom command on with an empty or invalid template must fail with a readable error in Queue, never hang. Test in Task 7.
5. Clear temp files while a download is running must not delete that task's files. Test in Task 6.

---

### Task 0: Reference + launcher icon
**Files:** Create `docs/superpowers/specs/2026-11-29-seal-settings-reference.md` (copy of seal-spec.md); `branding/source/orca-source.webp`; `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` + `ic_launcher_round.xml`; `drawable/ic_launcher_foreground` PNGs per density (432 px at xxxhdpi); `values/ic_launcher_background.xml` (color sampled from the image, ≈ `#0B2650`); legacy `mipmap-*/ic_launcher.png` + `ic_launcher_round.png`; `branding/playstore/ic_launcher-512.png`. Modify `AndroidManifest.xml` (`roundIcon`).
- [ ] Crop the navy square out of `11.webp`, drop the white/grey border, and scale the orca so it sits inside the central 66/108 safe zone. Use a throwaway Python venv in the scratchpad with Pillow (a tool only, not a project dependency). Save the script to `branding/source/make_icon.py`.
- [ ] `.\gradlew.bat assembleDebug` passes. Install on the phone, then check the launcher icon in the One UI circle and squircle masks with a screenshot.
- [ ] Commit "Use the orca launcher icon".

### Task 1: Vendored Monet color engine
**Files:** Create `app/src/main/kotlin/com/whale/app/ui/theme/monet/` containing Seal `color/` sources (`Hct`, `Cam16`, `HctSolver`, `ViewingConditions`, `ColorUtils`, `MathUtils`, `StringUtils`, `ColorSpec`, `Monet`, `PaletteStyle`, `TonalPalettes`), with packages renamed and license headers kept. Test `app/src/test/.../monet/MonetTest.kt`.
**Produces:** `Color.toTonalPalettes(style: PaletteStyle): TonalPalettes`, `dynamicColorScheme(isLight: Boolean): ColorScheme` (reads `LocalTonalPalettes`), `PaletteStyle` {TonalSpot, Spritz, FruitSalad, Vibrant, Monochrome}.
- [ ] Tests: `Hct.from(140.0, 40.0, 40.0).toInt()` round-trips hue within ±1; `Color(0xFFA3D48D).toTonalPalettes(TonalSpot)` accent1 tone 40 is deterministic (snapshot value); Monochrome palette chroma ≈ 0.
- [ ] Commit "Vendor Seal's Monet color engine".

### Task 2: Theme settings + WhaleTheme
**Files:** Modify `domain/model/AppSettings.kt` (add `seedColor: Int = 0xFFA3D48D.toInt()`, `paletteStyleIndex: Int = 0`, `dynamicColor: Boolean = true`, `highContrast: Boolean = false`), `ui/theme/Theme.kt`, `MainActivity.kt:35-50`. Create `ui/theme/ThemeLocals.kt` (`LocalSeedColor`, `LocalPaletteStyleIndex`, `LocalDynamicColorSwitch`, `LocalDarkTheme`). Test `ThemeSettingsTest`.
**Produces:** `WhaleTheme(darkTheme: Boolean, seedColor: Int, paletteStyleIndex: Int, dynamicColor: Boolean, highContrast: Boolean, content)`. Palettes = dynamic (Android 12+, from `dynamicDarkColorScheme(context)`) or `Color(seed).toTonalPalettes(paletteStyles[index])`; high contrast in dark sets surface/background/surfaceContainer* to Black (reference §4). Typography: Seal's `Paragraph` line break + `TextDirection.Content` on body/title styles.
- [ ] Tests: repository round-trip of the 4 fields; `paletteStyles.getOrElse(99) == TonalSpot`.
- [ ] Commit "Drive the theme from seed color and palette style".

### Task 3: Seal preference components
**Files:** Rewrite `ui/feature/settings/SettingsComponents.kt` → split into `components/PreferenceItems.kt` (PreferenceItem, PreferenceSwitch, PreferenceSwitchVariant, PreferenceSwitchWithDivider, PreferenceSubtitle, PreferenceInfo, PreferencesHintCard, PreferenceSingleChoiceItem), `components/SettingItem.kt` (SettingItem, root list row), `components/SettingDialogs.kt` (Seal-style single-choice and text dialogs, keeps `ChoiceDialog` behaviour). Each under ~250 lines. Test `PreferenceItemsTest` (Compose UI, Robolectric as already used).
**Produces:** signatures exactly as in reference §1 (`PreferenceSwitch(title: String, description: String?, icon: ImageVector?, enabled: Boolean = true, isChecked: Boolean, onClick: () -> Unit)` etc.).
- [ ] Tests: disabled switch ignores click; with-divider row and switch call different lambdas.
- [ ] Commit "Port Seal's preference rows".

### Task 4: Settings root + routing
**Files:** `SettingsCategory.kt` (8 entries; icons Rounded: SettingsApplications, Folder, VideoFile/AudioFile by `extractAudio`, SignalWifi4Bar/SignalCellular4Bar by metered network, Terminal, Palette, ViewComfy, Info), `SettingsScreen.kt` becomes the root list only, `ui/WhaleRoot.kt:72-85`, `ui/navigation/WhaleDestination.kt:21` (add subpage routes: Subtitles, Cookies, DarkTheme, Languages, CommandTemplates, TemplateEdit(id)), `values/strings.xml` + `values-ar/strings.xml` (screenshot 7 texts).
- [ ] Device: screenshot vs screenshot 7 (title size, row heights, icon tint).
- [ ] Commit "Seal settings root list".

### Task 5: Pages — General, Format (+Subtitles), Network, Interaction
**Files:** Create `settings/pages/GeneralPage.kt`, `FormatPage.kt`, `SubtitlePage.kt`, `NetworkPage.kt`, `InteractionPage.kt`; delete the old `*Rows` functions from `SettingsScreen.kt`. Row order/icons/enabled rules: reference §3.1, §3.3, §3.4, §3.5 **as shown in screenshots 5, 6, 9, 10, 2** (Format keeps "Preferred audio format" and "Audio quality" rows from screenshot 5).
- Whale-only settings get a home (no row is lost): yt-dlp channel + interval + auto-update → the gear dialog on the yt-dlp row; `prepareAutomatically` and Auto/Custom default selection → Interaction page; SponsorBlock categories → SponsorBlock row dialog; user agent → Proxy dialog; video codec → "Preferred video format" dialog; concurrent fragments → "Multi-part download" dialog; embed thumbnail → Format audio section after Crop artwork.
- New: `AppSettings.disablePreview` (General, privacy) hides `TaskCard.Thumbnail` (`ui/feature/download/TaskCard.kt:66`) and Home/Format thumbnails while downloading; "Detailed report" row maps to existing `debug`.
- [ ] Tests: `disablePreview` hides thumbnail (Compose test); existing 135 tests still pass.
- [ ] Device: each page vs its screenshot.
- [ ] Commit per page group ("General page", "Format and subtitle pages", "Network and interaction pages").

### Task 6: Download directory page + storage features
**Files:** `settings/pages/DirectoryPage.kt`; `domain/model/DownloadSettings.kt` (add `videoFolderUri`, `audioFolderUri`, `sdCardEnabled`, `sdCardUri`, `customCommandFolder`, `customOutputTemplate`); `data/storage/MediaStoreOutputExporter.kt:42-113` (audio → audio tree when set; SD card tree when enabled; private dir unchanged); `data/storage/AndroidDownloadStorage.kt` + `core/download/Storage.kt` (add `clearTempFiles(activeTaskIds: Set<String>): Int` covering staging, tmp, `rust_dl`, `cacheDir/ytdlp`, skipping active tasks). Migrate old `useCustomFolder/customFolderUri` into `videoFolderUri` once.
- Output template dialog: default / with-id / custom (must contain `%(title)` basename and end with `.%(ext)s`, else Confirm disabled).
- [ ] Tests: `clearTempFiles` keeps an active task's dir and returns the deleted count; template validator; migration.
- [ ] Device: pick a video folder, an audio folder and the SD card; download one video + one audio and confirm each lands in its folder.
- [ ] Commit "Seal download directory page".

### Task 7: Custom commands
**Files:** `settings/pages/CommandTemplatesPage.kt`, `TemplateEditPage.kt`, `CommandTemplatesViewModel.kt` (uses existing `CommandTemplateDao` `data/db/Daos.kt:41-62`); `AppSettings.customCommandEnabled` + existing `selectedTemplateId`; `core/ytdlp/YtDlpCommandBuilder.kt` adds `customCommandPlan(url, template, folder): List<String>` (template args split shell-style, `-P folder`, URL last); `DownloadManager.runTask` uses it when enabled (skips `DirectProbe`). Seed one default template (`-f bv*+ba/b`). Info banner "Custom command is on" atop General/Directory/Format/Network when enabled (reference §3).
- [ ] Tests: arg splitting with quotes; empty template → task fails with message, no process started.
- [ ] Commit "Custom command templates".

### Task 8: Cookies page
**Files:** `settings/pages/CookiesPage.kt`, `CookiesViewModel.kt` (existing `CookieProfileDao`), `CookieWebViewPage.kt` (log in on a site in a WebView, then export `CookieManager` cookies for that domain into Netscape format into `filesDir/cookies.txt`), plus import from a `.txt` file via SAF. The Cookies switch = existing `useCookies`.
- [ ] Tests: Netscape serializer (domain flag, secure, expiry); importer rejects non-Netscape text.
- [ ] Commit "Seal cookies page".

### Task 9: Look & feel page (theme presets)
**Files:** `settings/pages/AppearancePage.kt`, `ColorButtons.kt`, `DarkThemePage.kt`, `LanguagesPage.kt`; `res/drawable/sample*.webp` (4 neutral, self-made preview images).
- Layout (screenshot 3): preview card (whale's own download card at 80% progress, sample title/uploader strings), `HorizontalPager` of 11 pages (10 HCT hues 140,175,…,105 at chroma 40 tone 40 × 4 styles TonalSpot/Spritz/FruitSalad/Vibrant, + 1 Monochrome page), 6 dp dot indicator (primary / outlineVariant, vertical padding 12), Dynamic color switch (Android 12+ only), Dark theme switch-with-divider → DarkThemePage (Follow system/On/Off + High contrast), Language → LanguagesPage. Pager indicator is hand-written (no accompanist). ColorButton metrics: reference §4 table.
- [ ] Tests: 11 pages; selecting a button writes seed+style and turns dynamic color off.
- [ ] Device: tap through 3 palettes + monochrome + high contrast; compare to Seal on the same phone.
- [ ] Commit "Seal look and feel page with theme presets".

### Task 10: About page
**Files:** `settings/pages/AboutPage.kt`. Rows: README, Latest release, GitHub issue, Telegram, Credits (Seal, yt-dlp, youtubedl-android, FFmpeg, aria2 from `NOTICE.md`), Auto update (existing `ytDlpAutoUpdate` is yt-dlp only, so this row is hidden until whale has an app updater), Version (tap copies version report), Package name. Links come from `BuildConfig` fields (`WHALE_REPO_URL`, `WHALE_TELEGRAM_URL`); an empty field hides its row. No Seal links.
- [ ] Commit "Seal about page".

### Task 11: Non-YouTube download check
No code unless a defect is found (then a separate correction spec).
- [ ] For 2 public URLs each on Instagram, TikTok, Reddit, Vimeo, video and audio-only, in whale and in Seal on the same Wi-Fi, record: lookup time, time to first progress, average speed, stalls > 10 s, engine (Rust via `DirectProbe` or yt-dlp), result. Logcat + `rust_dl` and the Queue.
- [ ] Report login/cookie-gated failures separately from hangs. A whale result > 1.5× Seal's time, or any stall, becomes a debugging task (systematic-debugging) before fixing.
- [ ] Write results table to `docs/social-download-check-2026-11-29.md`.

### Task 12: Final verification
- [ ] `.\gradlew.bat assembleDebug testDebugUnitTest lintDebug`, then `assembleRelease` smoke on the phone.
- [ ] Side-by-side screenshots of all 8 pages + subpages vs Seal (same phone, same font scale).
- [ ] Jank loop (Home → Queue → Downloads → Settings → each category): full loop ≤ 3.3%, Settings loop ≤ 4%.
- [ ] Update `HANDOFF.md`, `save_memory` the key decisions.
