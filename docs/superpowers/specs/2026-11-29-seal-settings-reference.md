# Seal settings UI reference (derived from Seal Kotlin sources in scratchpad\seal\)

Sources: PreferenceItems.kt (PI), SettingItem.kt (SI), SettingsPage.kt, General/Directory/Format/Network/Interaction/About/Appearance/DarkTheme .kt, Theme.kt, ColorScheme.kt.
Notation: padding(h,v) = horizontal,vertical dp. "disabled" = `Color.applyOpacity(enabled)` -> alpha 0.62 on that color (Theme.kt:22), applied to title, description, icon tint.
Not in provided files (unknown): Typography/Shapes definitions, `paletteStyles` list, STYLE_* constants, string text, BackButton, SealDialog.

## 1. Component metrics

Shared constants (PI:67-71): horizontal=8, vertical=12. PreferenceTitle = typography.titleMedium. PreferenceTitleVariant = titleLarge with fontSize 20sp.

| Component | Signature (key params) | Layout / metrics | Colors |
|---|---|---|---|
| PreferenceItem (PI:78) | title, description?=null, icon: Any? (ImageVector or Painter), enabled=true, onLongClickLabel?, onLongClick?, onClickLabel?, leadingIcon?, trailingIcon?, onClick | Surface(combinedClickable) > Row fillMaxWidth, padding(8,12), CenterVertically. Icon: padding(start=8,end=16), size 24. Text Column weight(1f), horizontal pad 8 only if no icon and no leadingIcon, plus end pad 8. Title maxLines 2, ellipsis; description maxLines unlimited. trailingIcon: VerticalDivider height 32, padding(h=8), thickness 1, then trailing slot | title onBackground; desc onSurfaceVariant; icon tint onSurfaceVariant; divider onSurface alpha 0.3; disabled 0.62 |
| PreferenceItemVariant (PI:178) | modifier, title, description?, icon?, enabled, onClick... | Row padding(12,16); icon same as above; text column horizontal pad 12 if no icon, end 8 | same |
| PreferenceSingleChoiceItem (PI:227) | text, selected, contentPadding=PaddingValues(8,16), onClick | Surface(selectable) > Row; Column weight(1f) padding(start=8); Text maxLines 1, PreferenceTitleVariant (titleLarge 20sp), ellipsis; RadioButton at end with clearAndSetSemantics{} | text onSurface |
| PreferenceSwitch (PI:397) | title, description?, icon?, enabled=true, isChecked=true, thumbContent=rememberThumbContent(isChecked), onClick | Surface(toggleable, shared interactionSource) > Row fillMaxWidth padding(8,12) + padding(start=12) if icon==null. Icon padding(start=8,end=16) size 24. Column weight(1f): title (titleMedium, maxLines 2), description (bodyMedium). Switch(onCheckedChange=null) padding(start=20,end=6), enabled passed | as PreferenceItem |
| PreferenceSwitchVariant (PI:343) | same as PreferenceSwitch | identical except title style = PreferenceTitleVariant (titleLarge 20sp). Used for High contrast row | same |
| PreferenceSwitchWithDivider (PI:451) | title, description?, icon?, enabled=true, isSwitchEnabled=enabled, isChecked=true, thumbContent, onClick, onChecked | Surface(clickable enabled, onClickLabel=R.string.open_settings) > Row fillMaxWidth padding(8,12) height(IntrinsicSize.Min). Icon same. Column weight(1f). VerticalDivider: height 32, padding(h=8), width 1.dp, centered, color onSurface alpha 0.3. Switch padding(h=6), contentDescription=title, enabled=isSwitchEnabled, onCheckedChange={onChecked()} | same. No start pad when icon null (unlike PreferenceSwitch) |
| rememberThumbContent (PI:324) | isChecked, checkedIcon=Icons.Outlined.Check | When checked: `Icon(checkedIcon, null, Modifier.size(SwitchDefaults.IconSize))` (M3 default 16dp); unchecked: null (no thumb icon) | default switch thumb content color |
| PreferenceSubtitle (PI:815) | text, modifier, contentPadding=PaddingValues(start=16, top=20, bottom=8), color=primary | Text, style labelLarge | colorScheme.primary |
| PreferenceInfo (PI:830) | modifier, text, icon=Icons.Outlined.Info, applyPaddings=true | Column fillMaxWidth, padding(16,16); Icon (default size/tint, no modifier size); Text padding(top=16), bodyMedium | default content color |
| PreferencesHintCard (PI:576) | title, description?, icon?, containerColor=FixedAccentColors.secondaryFixed, contentColor=onSecondaryFixed, onClick | Row fillMaxWidth padding(16,12), clip shapes.extraLarge, bg containerColor, clickable, inner padding(12,16). Icon padding(start=8,end=16) size 24 tint contentColor. Column weight(1f) padding(start=12 if no icon, end=12); title maxLines 1 PreferenceTitleVariant; description maxLines 2 ellipsis bodyMedium | container/content as params. Battery card & sponsor card use defaults; Directory permission card uses defaults |
| PreferencesCautionCard (PI:512) | title, description?, icon?, onClick | Same as hint card but outer padding(8,12); bg errorContainer.harmonizeWithPrimary(); icon tint error.harmonizeWithPrimary(); text onErrorContainer.harmonizeWithPrimary() | |
| PreferenceSwitchWithContainer (PI:642) | title, icon?, isChecked, thumbContent, onClick | Row padding(16,12), clip extraLarge, bg primaryContainer, toggleable, inner padding(16,20). Title maxLines 2 PreferenceTitleVariant onPrimaryContainer. Switch padding(start=12,end=6) | |
| CreditItem (PI:696) | title, license?, enabled, onClick | Surface clickable > Row padding(8,16); Column weight(1f) padding(h=10); title titleMedium maxLines 1 onSurface; license bodyMedium maxLines 2 onSurfaceVariant | |
| TemplateItem (PI:733) | label, template?, selected, isMultiSelectEnabled, checked, ... | Row padding(16,16); AnimatedVisibility Checkbox when multiselect; Column padding(h=10); divider height 32 padding(h=12) color outlineVariant thickness 1 + RadioButton | only used by template page |
| SettingTitle (SI:23) | text | padding(top=32) then padding(h=20,v=16); style displaySmall | default |
| SettingItem (SI:32) | title, description (non-null String), icon: ImageVector?, onClick | Surface(clickable) > Row fillMaxWidth padding(16,20), CenterVertically. Icon padding(end=16) size 24 tint **primary** (NOT onSurfaceVariant). Column weight(1f) padding(start=12 if no icon). Title maxLines 1 titleLarge onSurface ellipsis; Spacer height 2; description maxLines 2 bodyMedium onSurfaceVariant ellipsis. No enabled state | |
| DialogSingleChoiceItem (General.kt:429, private) | text, selected, label, labelContainerColor=primary | Row padding(h=12), RadioButton, Text bodyLarge, Spacer weight 1, Surface CircleShape (end pad 12) with Text padding 4 labelSmall | |
| DialogCheckBoxItem (General.kt:466) | text, checked, onValueChange | Row padding(h=12) toggleable; Checkbox; Text bodyMedium weight 1 | |

### Large top bar usage
- All sub pages: `Scaffold(modifier = fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection))`, `scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState(), canScroll = { true })` (SettingsPage/Interaction use the no-arg version).
- `LargeTopAppBar(title = { Text(stringResource(...)) }, navigationIcon = { BackButton(onNavigateBack) }, scrollBehavior = scrollBehavior)`; default M3 heights/colors.
- SettingsPage only (SettingsPage.kt:112-126): wraps the bar in `MaterialTheme(typography = typography.copy(headlineMedium = typography.displaySmall))` (so expanded title renders as displaySmall) and `expandedHeight = TopAppBarDefaults.LargeAppBarExpandedHeight + 24.dp`. Title string R.string.settings.
- Content: `LazyColumn(contentPadding = innerPadding)` (Appearance uses `Column(verticalScroll).padding(it)`; About uses `LazyColumn(Modifier.padding(it))`).

### Animations
- SettingsPage battery hint: `AnimatedVisibility(visible = showBatteryHint && isActivityAvailable, exit = shrinkVertically() + fadeOut())`; no enter spec (default).
- Appearance ColorButtonImpl: `animateDpAsState` (default spring) for selection circle 0->28dp and check icon 0->16dp.
- TemplateItem: AnimatedVisibility (defaults) for checkbox/divider+radio.
- No other custom specs; switch/ripple are M3 defaults.

## 2. SettingsPage (SettingsPage.kt) ordered items

Conditional cards first, then list. Each row = `SettingItem`. Icons are `Icons.Rounded.*`.

| # | Condition | Icon | Title string | Description string | Route |
|---|---|---|---|---|---|
| a | SDK>=M and (showBatteryHint && activity available), animated | EnergySavingsLeaf (PreferencesHintCard) | battery_configuration | battery_configuration_desc | launches ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS intent |
| b | !showBatteryHint && showSponsorMessage > 30 (counter +1 each visit via SHOW_SPONSOR_MSG) | VolunteerActivism (hint card) | sponsor | sponsor_desc | Route.DONATE |
| 1 | always | SettingsApplications | general_settings | general_settings_desc | GENERAL_DOWNLOAD_PREFERENCES |
| 2 | | Folder | download_directory | download_directory_desc | DOWNLOAD_DIRECTORY |
| 3 | | AudioFile if EXTRACT_AUDIO pref true else VideoFile | format | format_settings_desc | DOWNLOAD_FORMAT |
| 4 | | SignalCellular4Bar if connectivityManager.isActiveNetworkMetered else SignalWifi4Bar | network | network_settings_desc | NETWORK_PREFERENCES |
| 5 | | Terminal | custom_command | custom_command_desc | TEMPLATE |
| 6 | | Palette | look_and_feel | display_settings | APPEARANCE |
| 7 | | ViewComfy | interface_and_interaction | settings_before_download | INTERACTION |
| 8 | | BugReport | trouble_shooting | trouble_shooting_desc | TROUBLESHOOTING |
| 9 | | Info | about | about_page | ABOUT |

## 3. Category pages

Columns: [section header] | row type | icon (Icons.Outlined unless noted) | title id | description/summary | enabled | action.
`cc` = isCustomCommandEnabled (CUSTOM_COMMAND pref read once). If cc, a `PreferenceInfo(custom_command_enabled_hint)` is the first item on General, Directory, Format, Network.

### 3.1 General (General.kt, title general_settings)
| Header | Type | Icon | Title | Description | Enabled | Action |
|---|---|---|---|---|---|---|
| - | PreferenceItem + leadingIcon + trailingIcon | Update (leading; replaced by 24dp CircularProgressIndicator padding(start=8,end=16) +2 inner pad while updating) | ytdlp_update_action | yt-dlp version string (fallback ytdlp_update) | true | click: UpdateUtil.updateYtDlp(), toast yt_dlp_up_to_date (ver) / yt_dlp_update_fail; trailing IconButton Settings (cd open_settings) opens YtdlpUpdateChannelDialog |
| - | PreferenceSwitch | NotificationsOff if perm not granted; Notifications if off; NotificationsActive if on | download_notification | download_notification_desc, or permission_denied if no perm | true | toggle pref NOTIFICATION; if POST_NOTIFICATIONS denied -> NotificationPermissionDialog; turning off cancels all notifications; checked = pref && permission |
| - | PreferenceSwitch | DoneAll / RemoveDone (on/off) | settings_before_download | settings_before_download_desc | true | toggle CONFIGURE |
| - | PreferenceSwitch | Image | create_thumbnail | create_thumbnail_summary | !cc | toggle THUMBNAIL |
| - | PreferenceSwitch | Print / PrintDisabled | print_details | print_details_desc | !cc | toggle DEBUG |
| privacy | PreferenceSwitch | HistoryToggleOff (on) / History (off) | private_mode | private_mode_desc | !cc | toggle PRIVATE_MODE |
| | PreferenceSwitch | VisibilityOff (on) / Visibility | disable_preview | disable_preview_desc | !cc | toggle DISABLE_PREVIEW |
| advanced_settings | PreferenceSwitch | PlaylistAddCheck | download_playlist | download_playlist_desc | !cc | toggle PLAYLIST |
| | PreferenceSwitchWithDivider | Archive | download_archive | download_archive_desc | isPermissionGranted (SDK>29 or storage perm) | row: reads archive file, opens DownloadArchiveDialog (SealDialog, icon Edit, title edit_file, monospace OutlinedTextField label "archive.txt" minLines=maxLines=10, Save/Dismiss); switch: toggle DOWNLOAD_ARCHIVE |
| | PreferenceSwitchWithDivider | MoneyOff | sponsorblock | sponsorblock_desc | !cc | row: SponsorBlockDialog; switch: toggle SPONSORBLOCK |
| (end) | PreferenceInfo | default Info | subtitle_sponsorblock | - | - | shown only if SUBTITLE pref true |

Dialogs: YtdlpUpdateChannelDialog, SponsorBlockDialog, DownloadArchiveDialog, NotificationPermissionDialog (bodies in other files, unknown).

### 3.2 Download directory (Directory.kt, title download_directory; Scaffold has SnackbarHost with systemBarsPadding)
`showDirectoryAlert` = SDK>=30 && !isExternalStorageManager && any of audio/video/custom dir not empty and not containing public Downloads/Documents path.
| Header | Type | Icon | Title | Description | Enabled | Action |
|---|---|---|---|---|---|---|
| - | PreferencesHintCard (only if showDirectoryAlert) | Filled.SdCardAlert | permission_issue | permission_issue_desc | - | opens ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION |
| general_settings | PreferenceItem (only if !cc) | VideoLibrary | video_directory | video dir path (private dir if private mode) | !private && !sdcard | OpenDocumentTree picker (VIDEO); pre-API30 needs WRITE_EXTERNAL_STORAGE |
| | PreferenceItem (only if !cc) | LibraryMusic | audio_directory | audio dir path | !private && !sdcard | picker (AUDIO) |
| | PreferenceItem | Folder | custom_command_directory | custom dir or set_directory_desc | true | dialog: AlertDialog (icon Folder, title, text custom_command_directory_desc, OutlinedTextField with "-P" monospace leading, chips folder_picker (FolderOpen) -> picker, yt_dlp_docs (AutoMirrored OpenInNew) -> url) |
| | PreferenceSwitchWithDivider | SdCard | sdcard_directory | sdcardUri or set_directory_desc | enabled=!cc, switch=!cc | row: picker (SDCARD); switch: if uri empty open picker else toggle SDCARD_DOWNLOAD |
| | PreferenceItem | SnippetFolder | subdirectory | subdirectory_desc | !cc && !sdcard | DirectoryPreferenceDialog (website/extractor + playlist title checkboxes) |
| privacy | PreferenceSwitch | TabUnselected | private_directory | private_directory_desc | !showDirectoryAlert && !sdcard && !cc | toggle PRIVATE_DIRECTORY |
| advanced_settings | PreferenceItem | FolderSpecial | output_template | output_template_desc | !cc && !sdcard | OutputTemplateDialog: SealDialog, radio default template / id template / custom (monospace OutlinedTextField, validates contains BASENAME and endsWith EXTENSION, error blocks Confirm), LinkButton to yt-dlp docs |
| | PreferenceSwitch | Spellcheck | restrict_filenames | restrict_filenames_desc | true | toggle RESTRICT_FILENAMES |
| | PreferenceItem | FolderDelete | clear_temp_files | clear_temp_files_desc | true | AlertDialog (icon FolderDelete, text clear_temp_files_info with path), confirm clears temp dirs, snackbar clear_temp_files_count |

### 3.3 Format (Format.kt, title format; `audioSwitch`=EXTRACT_AUDIO)
| Header | Type | Icon | Title | Description | Enabled | Action |
|---|---|---|---|---|---|---|
| audio | PreferenceSwitch | MusicNote | extract_audio | extract_audio_summary | !cc | toggle EXTRACT_AUDIO |
| | PreferenceSwitchWithDivider | Sync | convert_audio_format | PreferenceStrings.getAudioConvertDesc(convertFormat) | audioSwitch && !cc | row: AudioConversionDialog (choose format int AUDIO_CONVERSION_FORMAT); switch: toggle AUDIO_CONVERT |
| | PreferenceSwitch | ArtTrack | embed_metadata | embed_metadata_desc | audioSwitch && !cc | toggle EMBED_METADATA |
| | PreferenceSwitch | Crop | crop_artwork | crop_artwork_desc | embedMetadata && audioSwitch && !cc | toggle CROP_ARTWORK |
| video | PreferenceItem | VideoFile | video_format_preference | PreferenceStrings.getVideoFormatLabel | !audioSwitch && !cc && !formatSorting | VideoFormatDialog |
| | PreferenceItem | HighQuality | video_quality | PreferenceStrings.getVideoResolutionDesc | !audioSwitch && !cc && !formatSorting | VideoQualityDialog |
| | PreferenceSwitch | Movie | remux_container_mkv | remux_container_mkv_desc | !(downloadSubtitle&&embedSubtitle) && !cc && !audioSwitch | toggle MERGE_OUTPUT_MKV; checked = (subtitle&&embed) \|\| remux |
| | PreferenceInfo | | embed_subtitles_mkv_msg | | | shown if downloadSubtitle && embedSubtitle |
| advanced_settings | PreferenceItem | Subtitles | subtitle | subtitle_desc | !cc | **navigateToSubtitlePage()** (subpage) |
| | PreferenceSwitchWithDivider | Sort | format_sorting | format_sorting_desc | !cc | row: FormatSortingDialog (import, fields SORTING_FIELDS); switch: FORMAT_SORTING |
| | PreferenceSwitch | VideoSettings | format_selection | format_selection_desc | !cc | toggle FORMAT_SELECTION |
| | PreferenceSwitch | ContentCut | clip_video | clip_video_desc | !cc && formatSelection | on: AlertDialog (icon ContentCut, title enable_experimental_feature centered, text clip_video_dialog_msg) then set VIDEO_CLIP; off: direct |
| | PreferenceSwitch | SpatialAudioOff | merge_audiostream | merge_audiostream_desc | !cc && formatSelection | on: AlertDialog (icon SpatialAudioOff, title enable_experimental_feature, text merge_audiostream_desc); off: direct |
Commented-out in source: audio format/quality items, embed thumbnail (ignore).

### 3.4 Network (Network.kt, title network)
| Header | Type | Icon | Title | Description | Enabled | Action |
|---|---|---|---|---|---|---|
| general_settings | PreferenceSwitchWithDivider | Speed | rate_limit | rate_limit_desc | !cc | row: RateLimitDialog; switch: RATE_LIMIT |
| | PreferenceSwitch | SignalCellular4Bar (on) / SignalCellularConnectedNoInternet4Bar (off) | download_with_cellular | download_with_cellular_desc | true | toggle CELLULAR_DOWNLOAD |
| advanced_settings | PreferenceSwitch | Bolt | aria2 | aria2_desc | true | toggle ARIA2C |
| | PreferenceSwitchWithDivider | VpnKey | proxy | proxy_desc | !cc | row: ProxyConfigurationDialog; switch: PROXY |
| | PreferenceItem | OfflineBolt | concurrent_download | concurrent_download_desc | !aria2c && !cc | ConcurrentDownloadDialog |
| | PreferenceSwitch | SettingsEthernet | force_ipv4 | force_ipv4_desc | !cc | toggle FORCE_IPV4 |
| | PreferenceItem | Cookie | cookies | cookies_desc | true | navigateToCookieProfilePage() (subpage) |

### 3.5 Interaction (Interaction.kt, title interface_and_interaction)
| Header | Type | Icon | Title | Description | Enabled | Action |
|---|---|---|---|---|---|---|
| settings_before_download | PreferenceItem | none (icon null) | download_type | use_previous_selection if DOWNLOAD_TYPE_INITIALIZATION==USE_PREVIOUS_SELECTION else none | true | DownloadTypeCustomizationDialog, saves int to DOWNLOAD_TYPE_INITIALIZATION |

### 3.6 About (About.kt, title about; links: repoUrl, releaseURL, telegram t.me/seal_app, matrix space)
| Type | Icon | Title | Description | Action |
|---|---|---|---|---|
| PreferenceItem | Description | readme | readme_desc | open repoUrl |
| PreferenceItem | NewReleases | release | release_desc | open releaseURL |
| PreferenceItem | VolunteerActivism | sponsor | sponsor_desc | onNavigateToDonatePage |
| PreferenceItem | Painter R.drawable.icons8_telegram_app | telegram_channel | telegram url text | open url |
| PreferenceItem | Painter R.drawable.icons8_matrix | matrix_space | matrix url text | open url |
| PreferenceItem | AutoAwesome | credits | credits_desc | credits page |
| PreferenceSwitchWithDivider | Update / UpdateDisabled | auto_update | check_for_updates_desc | row: update page; switch (isSwitchEnabled = !F-Droid build): toggle AUTO_UPDATE |
| PreferenceItem | Info | version | versionName | copy App.getVersionReport() to clipboard + toast info_copied |
| PreferenceItem | none | "Package name" (literal) | context.packageName | copy package name + toast info_copied |
All enabled. No section headers. AutoUpdateUnavailableDialog: AlertDialog, icon UpdateDisabled, title feature_unavailable, text auto_update_disabled_msg with tertiary underlined link to GitHub latest release, confirm got_it.

### 3.7 Dark theme (DarkTheme.kt, title dark_theme)
| Header | Type | Icon | Title | Selected when | Action |
|---|---|---|---|---|---|
| - | PreferenceSingleChoiceItem (only SDK>=29) | none | follow_system | darkThemeValue==FOLLOW_SYSTEM | modifyDarkThemePreference(FOLLOW_SYSTEM) |
| - | PreferenceSingleChoiceItem | none | on | ==ON | modify(ON) |
| - | PreferenceSingleChoiceItem | none | off | ==OFF | modify(OFF) |
| additional_settings | PreferenceSwitchVariant | Contrast | high_contrast | isHighContrastModeEnabled | modify(isHighContrastModeEnabled = !x) |

### 3.8 Appearance rows (after preview and pager; title look_and_feel) - see section 4 for the top part
| Type | Icon | Title | Description | Condition | Action |
|---|---|---|---|---|---|
| PreferenceSwitch | Colorize | dynamic_color | dynamic_color_desc | only if DynamicColors.isDynamicColorAvailable() | PreferenceUtil.switchDynamicColor() |
| PreferenceSwitchWithDivider | DarkMode (dark) / LightMode | dark_theme | LocalDarkTheme.getDarkThemeDesc() | always | row: Route.DARK_THEME; switch: modifyDarkThemePreference(if dark OFF else ON) |
| PreferenceItem | Language | language | Locale.getDefault().toDisplayName() | always | Route.LANGUAGES |

## 4. Appearance details

Page layout: `Column(verticalScroll).padding(innerPadding)`: VideoCardV2 preview -> HorizontalPager -> HorizontalPagerIndicator -> dynamic color switch -> dark theme row -> language row.

Preview card (Appearance.kt:119-131): `VideoCardV2(modifier = Modifier.padding(18.dp).clearAndSetSemantics{}, title = video_title_sample_text, uploader = video_creator_sample_text, thumbnailModel = random of R.drawable.sample/sample1/sample2/sample3 (chosen once via remember), stateIndicator = CardStateIndicator(downloadState), actionButton = ActionButton(downloadState){}) {}` with `downloadState = Task.DownloadState.Running(Job(), "", 0.8f)` (80% progress). VideoCardV2/CardStateIndicator/ActionButton live in ui.page.downloadv2 (not provided; internals unknown).

Pager:
- `pageCount = ColorList.size + 1` (10 colors + 1 monochrome page = 11).
- initialPage: if LocalPaletteStyleIndex == STYLE_MONOCHROME then pageCount (out of range, coerced to last) else index of Color(LocalSeedColor) in ColorList (0 if not found).
- `HorizontalPager(Modifier.fillMaxWidth().clearAndSetSemantics{}, contentPadding = PaddingValues(horizontal = 12.dp))`.
- Each color page: `Row(fillMaxWidth, Arrangement.Center) { ColorButtons(ColorList[page]) }` -> one ColorButton per style in `paletteStyles.subList(STYLE_TONAL_SPOT, STYLE_MONOCHROME)` (index = position in sublist; exact list content unknown, constants not provided; Monet PaletteStyle e.g. TonalSpot first).
- Last page: one monochrome ColorButtonImpl using `Color.Black.toTonalPalettes(PaletteStyle.Monochrome)`; selected = paletteStyleIndex==STYLE_MONOCHROME && !dynamicColor; click: switchDynamicColor(false) + modifyThemeSeedColor(Color.Black.toArgb(), STYLE_MONOCHROME).
- Indicator: accompanist `HorizontalPagerIndicator(pagerState, pageCount, Modifier.clearAndSetSemantics{}.align(CenterHorizontally).padding(vertical = 12.dp), activeColor = primary, inactiveColor = outlineVariant, indicatorHeight = 6.dp, indicatorWidth = 6.dp)`.

ColorList (Appearance.kt:87): `((4..10) + (1..3)).map { it * 35.0 }.map { Color(Hct.from(hue, chroma 40.0, tone 40.0).toInt()) }`. Hues in order: 140, 175, 210, 245, 280, 315, 350, 35, 70, 105 (HCT chroma 40, tone 40; literal hex is not in source, compute with HCT). Default seed constant DEFAULT_SEED_COLOR = 0xa3d48d (ColorScheme.kt:159).

ColorButton(color, index, tonalStyle): palettes = `color.toTonalPalettes(tonalStyle)`; selected = !dynamicColorSwitch && LocalSeedColor == color.toArgb() && LocalPaletteStyleIndex == index; click: switchDynamicColor(false); modifyThemeSeedColor(color.toArgb(), index).

ColorButtonImpl (Appearance.kt:254):
| Part | Spec |
|---|---|
| Outer Surface | padding(4), sizeIn(min 64x64, max 80x80), weight(1f, fill=false), aspectRatio(1f), shape RoundedCornerShape(16), color = surfaceContainer (cardColor), onClick |
| Palette scope | CompositionLocalProvider(LocalTonalPalettes = button palettes); color1=80.a1 (primary tone 80), color2=90.a2, color3=60.a3 |
| Main circle | Box size 48, CircleShape clip, drawCircle(color1), centered |
| Quarter blocks | Surface color2 size 24 aligned BottomStart; Surface color3 size 24 aligned BottomEnd (clipped by circle) |
| Selection indicator | centered Box CircleShape, size = animateDpAsState(selected ? 28dp : 0dp), fill primaryContainer (containerColor); inside Icons.Outlined.Check size = animateDpAsState(selected ? 16dp : 0dp), tint onPrimaryContainer (default spring spec) |

### Theme.kt / ColorScheme.kt key logic
- `SealTheme(darkTheme = isSystemInDarkTheme(), isHighContrastModeEnabled = false)`.
- colorScheme = `dynamicColorScheme(!darkTheme)` (kyant monet library; reads `LocalTonalPalettes.current`, which holds seed color + palette style already applied by the caller outside these files; the param is `isLight`). If `isHighContrastModeEnabled && darkTheme`: copy with surface=Black, background=Black, surfaceContainerLowest=Black, surfaceContainerLow=surfaceContainerLowest, surfaceContainer=surfaceContainerLow, surfaceContainerHigh=surfaceContainerLow, surfaceContainerHighest=surfaceContainer (all effectively Black). High contrast only affects dark theme.
- Seed + style -> palettes happens where `LocalTonalPalettes` is provided (not in provided files; Appearance uses `LocalSeedColor`, `LocalPaletteStyleIndex`, `LocalDynamicColorSwitch`, `LocalDarkTheme` composition locals; dynamic color on -> system palettes; off -> `seed.toTonalPalettes(paletteStyles[index])`). Unknown from given files.
- Status bar: LaunchedEffect(darkTheme), SDK>=R: dark -> clear APPEARANCE_LIGHT_STATUS_BARS, light -> set it.
- Provides LocalFixedColorRoles = FixedColorRoles.fromTonalPalettes(tonalPalettes): primaryFixed=accent1(90), primaryFixedDim=accent1(80), onPrimaryFixed=accent1(10), onPrimaryFixedVariant=accent1(30); same for secondary (accent2) and tertiary (accent3). Hint card default colors = secondaryFixed / onSecondaryFixed.
- LocalTextStyle = current.copy(lineBreak = LineBreak.Paragraph, textDirection = TextDirection.Content). MaterialTheme(colorScheme, typography = Typography, shapes = Shapes).
- Helpers: `Color.applyOpacity(enabled)` alpha 0.62 when disabled; `harmonizeWith(other)` via MaterialColors.harmonize; `harmonizeWithPrimary()`; `Int.generateLabelColor()` = Hct(hue = n % 360, chroma 36, tone 80) harmonized with primary; `generateOnLabelColor()` same at tone 20; `ErrorTonalPalettes = Color.Red.toTonalPalettes()`.
- `Number.autoDark(isDark)`: maps light tone to dark tone: 6->98, 10->99, 20->95, 25->90, 30->90, 40->80, 50->60, 60->50, 70->40, 80->40, 90->30, 95->20, 98->10, 99->10, 100->20; else unchanged (used for tone lookups; not applied in light).
