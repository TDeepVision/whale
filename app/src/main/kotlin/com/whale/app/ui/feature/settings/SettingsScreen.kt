package com.whale.app.ui.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.documentfile.provider.DocumentFile
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.BuildConfig
import com.whale.app.R
import com.whale.app.domain.model.AppSettings
import com.whale.app.domain.model.AudioConversion
import com.whale.app.domain.model.AudioQualityPreference
import com.whale.app.domain.model.DarkThemeMode
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.OutputTemplates
import com.whale.app.domain.model.SponsorBlockCategories
import com.whale.app.domain.model.SponsorBlockCategory
import com.whale.app.domain.model.SubtitleConversion
import com.whale.app.domain.model.VideoCodecPreference
import com.whale.app.domain.model.YtDlpChannel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    category: SettingsCategory?,
    onNavigateBack: () -> Unit,
    onOpenCategory: (SettingsCategory) -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val d = state.download
    val a = state.app
    val context = LocalContext.current

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            viewModel.updateDownload { it.copy(useCustomFolder = true, customFolderUri = uri.toString()) }
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(category?.titleRes ?: R.string.screen_settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = innerPadding) {
            if (category == null) {
                items(SettingsCategory.entries) { CategoryItem(it) { onOpenCategory(it) } }
            } else {
                when (category) {
                    SettingsCategory.General -> generalRows(state, a, d, viewModel)
                    SettingsCategory.Download -> downloadRows(d, viewModel)
                    SettingsCategory.Storage -> storageRows(context, d, folderPicker, viewModel)
                    SettingsCategory.Format -> formatRows(d, viewModel)
                    SettingsCategory.Subtitles -> subtitlesRows(d, viewModel)
                    SettingsCategory.Network -> networkRows(d, viewModel)
                    SettingsCategory.Appearance -> appearanceRows(a, viewModel)
                    SettingsCategory.About -> aboutRows()
                }
            }
        }
    }
}

@Composable
private fun CategoryItem(category: SettingsCategory, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(category.icon, null, Modifier.padding(end = 16.dp).size(24.dp), tint = MaterialTheme.colorScheme.secondary)
        Column(Modifier.weight(1f)) {
            Text(stringResource(category.titleRes), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(category.descriptionRes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun LazyListScope.generalRows(state: SettingsUiState, a: AppSettings, d: DownloadSettings, viewModel: SettingsViewModel) {
    // ---- general ----
    item { SwitchRow(R.string.setting_configure_first, a.configureBeforeDownload, { v -> viewModel.updateApp { it.copy(configureBeforeDownload = v) } }, R.string.setting_configure_first_hint) }
    item { ChoiceRow(R.string.setting_default_selection, a.formatSelection, listOf(false to R.string.option_auto, true to R.string.option_custom)) { v -> viewModel.updateApp { it.copy(formatSelection = v) } } }
    item { SwitchRow(R.string.setting_prepare, a.prepareAutomatically, { v -> viewModel.updateApp { it.copy(prepareAutomatically = v) } }, R.string.setting_prepare_hint) }
    item { SwitchRow(R.string.setting_notifications, a.notificationsEnabled, { v -> viewModel.updateApp { it.copy(notificationsEnabled = v) } }) }
    item { SwitchRow(R.string.setting_cellular, d.allowCellular, { v -> viewModel.updateDownload { it.copy(allowCellular = v) } }, R.string.setting_cellular_hint) }
    item { SwitchRow(R.string.setting_private_mode, d.privateMode, { v -> viewModel.updateDownload { it.copy(privateMode = v) } }, R.string.setting_private_mode_hint) }

    // ---- yt-dlp ----
    item { SectionHeader(R.string.settings_ytdlp) }
    item { ValueRow(R.string.setting_ytdlp_version, state.ytDlpVersion ?: stringResource(R.string.ytdlp_loading)) {} }
    item { SwitchRow(R.string.setting_ytdlp_auto_update, a.ytDlpAutoUpdate, { v -> viewModel.updateApp { it.copy(ytDlpAutoUpdate = v) } }) }
    item {
        ChoiceRow(
            R.string.setting_ytdlp_channel, a.ytDlpChannel,
            listOf(YtDlpChannel.Stable to R.string.channel_stable, YtDlpChannel.Nightly to R.string.channel_nightly, YtDlpChannel.Master to R.string.channel_master),
        ) { v -> viewModel.updateApp { it.copy(ytDlpChannel = v) } }
    }
    item {
        ChoiceRow(
            R.string.setting_ytdlp_interval, a.ytDlpUpdateIntervalMillis,
            listOf(AppSettings.DAY_MILLIS to R.string.every_day, AppSettings.WEEK_MILLIS to R.string.every_week, AppSettings.MONTH_MILLIS to R.string.every_month),
        ) { v -> viewModel.updateApp { it.copy(ytDlpUpdateIntervalMillis = v) } }
    }
    item {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = viewModel::updateYtDlp, enabled = state.updateStatus != UpdateStatus.Running) {
                Text(stringResource(R.string.ytdlp_update_now))
            }
            Text(
                text = when (val s = state.updateStatus) {
                    UpdateStatus.Idle -> ""
                    UpdateStatus.Running -> stringResource(R.string.ytdlp_updating)
                    is UpdateStatus.Updated -> stringResource(R.string.ytdlp_updated)
                    UpdateStatus.UpToDate -> stringResource(R.string.ytdlp_up_to_date)
                    is UpdateStatus.Failed -> stringResource(R.string.ytdlp_update_failed) + " " + s.message
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(top = 12.dp),
            )
        }
    }

    // ---- sponsorblock ----
    item { SectionHeader(R.string.setting_sponsorblock) }
    item { SwitchRow(R.string.setting_sponsorblock, d.sponsorBlock, { v -> viewModel.updateDownload { it.copy(sponsorBlock = v) } }, R.string.setting_sponsorblock_hint) }
    item {
        if (d.sponsorBlock) {
            val categories = SponsorBlockCategories.parse(d.sponsorBlockCategories)
            MultiChoiceRow(
                titleRes = R.string.setting_sponsorblock_categories,
                summary = if (categories == SponsorBlockCategories.DEFAULT) {
                    stringResource(R.string.sponsorblock_categories_default)
                } else {
                    stringResource(R.string.sponsorblock_categories_count, categories.size)
                },
                selected = categories,
                options = SponsorBlockCategory.entries.map { it to sponsorBlockLabel(it) },
                onConfirm = { chosen -> viewModel.updateDownload { it.copy(sponsorBlockCategories = SponsorBlockCategories.toValue(chosen)) } },
                onReset = { viewModel.updateDownload { it.copy(sponsorBlockCategories = DownloadSettings.DEFAULT_SPONSORBLOCK_CATEGORIES) } },
            )
        }
    }
}

private fun LazyListScope.downloadRows(d: DownloadSettings, viewModel: SettingsViewModel) {
    // ---- download ----
    item { SwitchRow(R.string.setting_extract_audio, d.extractAudio, { v -> viewModel.updateDownload { it.copy(extractAudio = v) } }) }
    item { SwitchRow(R.string.setting_playlist, d.downloadPlaylist, { v -> viewModel.updateDownload { it.copy(downloadPlaylist = v) } }) }
    item { SwitchRow(R.string.setting_thumbnail, d.createThumbnail, { v -> viewModel.updateDownload { it.copy(createThumbnail = v) } }) }
    item { SwitchRow(R.string.setting_embed_metadata, d.embedMetadata, { v -> viewModel.updateDownload { it.copy(embedMetadata = v) } }) }
    item { SwitchRow(R.string.setting_embed_thumbnail, d.embedThumbnail, { v -> viewModel.updateDownload { it.copy(embedThumbnail = v) } }) }
    item { SwitchRow(R.string.setting_crop_artwork, d.cropArtwork, { v -> viewModel.updateDownload { it.copy(cropArtwork = v) } }, R.string.setting_crop_artwork_hint, enabled = d.embedMetadata) }
    item { SwitchRow(R.string.setting_restrict_filenames, d.restrictFilenames, { v -> viewModel.updateDownload { it.copy(restrictFilenames = v) } }) }
    item { SwitchRow(R.string.setting_merge_mkv, d.mergeToMkv, { v -> viewModel.updateDownload { it.copy(mergeToMkv = v) } }) }
    item { SwitchRow(R.string.setting_archive, d.useDownloadArchive, { v -> viewModel.updateDownload { it.copy(useDownloadArchive = v) } }, R.string.setting_archive_hint) }
    item { SwitchRow(R.string.setting_subdir_extractor, d.subdirectoryByExtractor, { v -> viewModel.updateDownload { it.copy(subdirectoryByExtractor = v) } }) }
    item { SwitchRow(R.string.setting_subdir_playlist, d.subdirectoryByPlaylistTitle, { v -> viewModel.updateDownload { it.copy(subdirectoryByPlaylistTitle = v) } }) }
    item {
        ChoiceRow(
            R.string.setting_output_template, d.outputTemplate,
            listOf(OutputTemplates.WITH_ID to R.string.template_with_id, OutputTemplates.DEFAULT to R.string.template_title_only),
        ) { v -> viewModel.updateDownload { it.copy(outputTemplate = v) } }
    }
}

private fun LazyListScope.formatRows(d: DownloadSettings, viewModel: SettingsViewModel) {
    // ---- format ----
    item {
        ChoiceRow(
            R.string.setting_video_codec, d.videoCodec,
            listOf(
                VideoCodecPreference.Quality to R.string.codec_quality,
                VideoCodecPreference.Compatibility to R.string.codec_compatibility,
                VideoCodecPreference.Any to R.string.option_any,
            ),
        ) { v -> viewModel.updateDownload { it.copy(videoCodec = v) } }
    }
    item {
        ChoiceRow(R.string.setting_resolution, d.videoResolution, ResolutionOptions) { v -> viewModel.updateDownload { it.copy(videoResolution = v) } }
    }
    item {
        ChoiceRow(R.string.setting_audio_codec, d.audioCodec, AudioCodecOptions) { v -> viewModel.updateDownload { it.copy(audioCodec = v) } }
    }
    item {
        ChoiceRow(
            R.string.setting_audio_quality, d.audioQuality,
            listOf(
                AudioQualityPreference.Any to R.string.option_best,
                AudioQualityPreference.High to R.string.quality_high,
                AudioQualityPreference.Medium to R.string.quality_medium,
                AudioQualityPreference.Low to R.string.quality_low,
            ),
        ) { v -> viewModel.updateDownload { it.copy(audioQuality = v) } }
    }
    item { SwitchRow(R.string.setting_convert_audio, d.convertAudio, { v -> viewModel.updateDownload { it.copy(convertAudio = v) } }) }
    item {
        if (d.convertAudio) {
            ChoiceRow(
                R.string.setting_audio_conversion, d.audioConversion,
                listOf(AudioConversion.Mp3 to R.string.format_mp3, AudioConversion.M4a to R.string.format_m4a),
            ) { v -> viewModel.updateDownload { it.copy(audioConversion = v) } }
        }
    }
    item { SwitchRow(R.string.setting_custom_sorting, d.customFormatSorting, { v -> viewModel.updateDownload { it.copy(customFormatSorting = v) } }, R.string.setting_custom_sorting_hint) }
    item {
        if (d.customFormatSorting) {
            TextRow(R.string.setting_sorting_fields, d.sortingFields, { v -> viewModel.updateDownload { it.copy(sortingFields = v) } }, placeholder = "res,ext:mp4:m4a")
        }
    }
}

private fun LazyListScope.subtitlesRows(d: DownloadSettings, viewModel: SettingsViewModel) {
    // ---- subtitles ----
    item { SwitchRow(R.string.setting_subtitles, d.downloadSubtitle, { v -> viewModel.updateDownload { it.copy(downloadSubtitle = v) } }) }
    item { SwitchRow(R.string.setting_embed_subtitles, d.embedSubtitle, { v -> viewModel.updateDownload { it.copy(embedSubtitle = v) } }, R.string.setting_embed_subtitles_hint, enabled = d.downloadSubtitle) }
    item { SwitchRow(R.string.setting_keep_subtitles, d.keepSubtitleFiles, { v -> viewModel.updateDownload { it.copy(keepSubtitleFiles = v) } }, enabled = d.downloadSubtitle && d.embedSubtitle) }
    item { SwitchRow(R.string.setting_auto_subtitles, d.autoSubtitle, { v -> viewModel.updateDownload { it.copy(autoSubtitle = v) } }, enabled = d.downloadSubtitle) }
    item { SwitchRow(R.string.setting_auto_translated, d.autoTranslatedSubtitles, { v -> viewModel.updateDownload { it.copy(autoTranslatedSubtitles = v) } }, enabled = d.downloadSubtitle && d.autoSubtitle) }
    item { TextRow(R.string.setting_subtitle_languages, d.subtitleLanguage, { v -> viewModel.updateDownload { it.copy(subtitleLanguage = v) } }) }
    item {
        ChoiceRow(
            R.string.setting_convert_subtitles, d.convertSubtitle,
            listOf(
                SubtitleConversion.None to R.string.option_none,
                SubtitleConversion.Srt to R.string.format_srt,
                SubtitleConversion.Vtt to R.string.format_vtt,
                SubtitleConversion.Ass to R.string.format_ass,
                SubtitleConversion.Lrc to R.string.format_lrc,
            ),
        ) { v -> viewModel.updateDownload { it.copy(convertSubtitle = v) } }
    }
}

private fun LazyListScope.networkRows(d: DownloadSettings, viewModel: SettingsViewModel) {
    // ---- network ----
    item {
        ChoiceRow(
            R.string.setting_concurrent, d.concurrentFragments,
            listOf(1 to R.string.concurrent_1, 8 to R.string.concurrent_8, 16 to R.string.concurrent_16, 32 to R.string.concurrent_32),
        ) { v -> viewModel.updateDownload { it.copy(concurrentFragments = v) } }
    }
    item { SwitchRow(R.string.setting_aria2c, d.useAria2c, { v -> viewModel.updateDownload { it.copy(useAria2c = v) } }, R.string.setting_aria2c_hint) }
    item { SwitchRow(R.string.setting_rate_limit, d.rateLimit, { v -> viewModel.updateDownload { it.copy(rateLimit = v) } }) }
    item {
        if (d.rateLimit) {
            TextRow(R.string.setting_max_rate, d.maxDownloadRateKbps, { v -> viewModel.updateDownload { it.copy(maxDownloadRateKbps = v.filter(Char::isDigit).ifEmpty { DownloadSettings.DEFAULT_MAX_RATE_KBPS }) } })
        }
    }
    item { SwitchRow(R.string.setting_proxy, d.useProxy, { v -> viewModel.updateDownload { it.copy(useProxy = v) } }) }
    item {
        if (d.useProxy) {
            TextRow(R.string.setting_proxy_url, d.proxyUrl, { v -> viewModel.updateDownload { it.copy(proxyUrl = v) } }, placeholder = "socks5://127.0.0.1:1080")
        }
    }
    item { SwitchRow(R.string.setting_ipv4, d.forceIpv4, { v -> viewModel.updateDownload { it.copy(forceIpv4 = v) } }) }
    item { TextRow(R.string.setting_user_agent, d.userAgent, { v -> viewModel.updateDownload { it.copy(userAgent = v) } }, placeholder = stringResource(R.string.option_default)) }
}

private fun LazyListScope.storageRows(
    context: Context,
    d: DownloadSettings,
    folderPicker: ManagedActivityResultLauncher<Uri?, Uri?>,
    viewModel: SettingsViewModel,
) {
    // ---- storage ----
    item {
        val folderName = if (d.useCustomFolder) {
            DocumentFile.fromTreeUri(context, Uri.parse(d.customFolderUri))?.name ?: stringResource(R.string.folder_unavailable)
        } else {
            stringResource(R.string.folder_default)
        }
        ValueRow(R.string.setting_download_folder, folderName) { folderPicker.launch(null) }
    }
    item {
        if (d.useCustomFolder) {
            OutlinedButton(
                onClick = { viewModel.updateDownload { it.copy(useCustomFolder = false, customFolderUri = "") } },
                modifier = Modifier.padding(horizontal = 20.dp),
            ) { Text(stringResource(R.string.folder_reset)) }
        }
    }
}

private fun LazyListScope.appearanceRows(a: AppSettings, viewModel: SettingsViewModel) {
    // ---- appearance ----
    item {
        ChoiceRow(
            R.string.setting_dark_theme, a.darkTheme,
            listOf(DarkThemeMode.FollowSystem to R.string.theme_system, DarkThemeMode.Light to R.string.theme_light, DarkThemeMode.Dark to R.string.theme_dark),
        ) { v -> viewModel.updateApp { it.copy(darkTheme = v) } }
    }
    item {
        val tag = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore(',').substringBefore('-')
        ChoiceRow(
            R.string.setting_language, tag,
            listOf("" to R.string.theme_system, "ar" to R.string.language_arabic, "en" to R.string.language_english),
        ) { v -> AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(v)) }
    }
}

private fun LazyListScope.aboutRows() {
    // ---- about ----
    item { ValueRow(R.string.setting_version, BuildConfig.VERSION_NAME) {} }
    item { ValueRow(R.string.setting_license, stringResource(R.string.license_text)) {} }
}

private fun sponsorBlockLabel(category: SponsorBlockCategory): Int = when (category) {
    SponsorBlockCategory.Sponsor -> R.string.sb_sponsor
    SponsorBlockCategory.Intro -> R.string.sb_intro
    SponsorBlockCategory.Outro -> R.string.sb_outro
    SponsorBlockCategory.SelfPromo -> R.string.sb_selfpromo
    SponsorBlockCategory.Preview -> R.string.sb_preview
    SponsorBlockCategory.Filler -> R.string.sb_filler
    SponsorBlockCategory.Interaction -> R.string.sb_interaction
    SponsorBlockCategory.MusicOffTopic -> R.string.sb_music_offtopic
    SponsorBlockCategory.Hook -> R.string.sb_hook
}
