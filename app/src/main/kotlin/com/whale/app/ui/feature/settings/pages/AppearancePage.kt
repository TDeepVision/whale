// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.core.download.DownloadRequest
import com.whale.app.core.download.DownloadState
import com.whale.app.core.download.DownloadTask
import com.whale.app.domain.model.DarkThemeMode
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.ui.feature.download.TaskCard
import com.whale.app.ui.feature.settings.SettingsPageScaffold
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.PreferenceSwitch
import com.whale.app.ui.feature.settings.components.PreferenceSwitchWithDivider
import com.whale.app.ui.theme.LocalDarkTheme
import com.whale.app.ui.theme.STYLE_MONOCHROME
import com.whale.app.ui.theme.ThemeSeedColors

@Composable
fun AppearancePage(
    onNavigateBack: () -> Unit,
    onOpenDarkTheme: () -> Unit,
    onOpenLanguages: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val a = state.app
    val isDark = LocalDarkTheme.current
    val pageCount = ThemeSeedColors.size + 1
    val initialPage =
        if (a.paletteStyleIndex == STYLE_MONOCHROME) {
            pageCount - 1
        } else {
            ThemeSeedColors.indexOfFirst { it.toArgb() == a.seedColor }.coerceAtLeast(0)
        }
    val pagerState = rememberPagerState(initialPage = initialPage) { pageCount }
    val appLocale = AppCompatDelegate.getApplicationLocales()[0]
    val languageDescription =
        appLocale?.let { it.getDisplayName(it) } ?: stringResource(R.string.pref_follow_system)

    SettingsPageScaffold(stringResource(R.string.pref_look_and_feel), onNavigateBack) {
        item {
            val title = stringResource(R.string.pref_video_title_sample_text)
            val author = stringResource(R.string.pref_video_creator_sample_text)
            val task = remember(title, author) { sampleTask(title, author) }
            TaskCard(
                task = task,
                onCancel = {},
                onPause = {},
                onRetry = {},
                onRemove = {},
                onOpen = {},
                onCopyError = {},
                modifier = Modifier.padding(18.dp).clearAndSetSemantics {},
            )
        }
        item {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) { page ->
                if (page < ThemeSeedColors.size) {
                    ColorPage(ThemeSeedColors[page], a.dynamicColor) { seedColor, styleIndex ->
                        viewModel.updateApp {
                            it.copy(
                                dynamicColor = false,
                                seedColor = seedColor,
                                paletteStyleIndex = styleIndex,
                            )
                        }
                    }
                } else {
                    MonochromePage(a.dynamicColor) {
                        viewModel.updateApp {
                            it.copy(
                                dynamicColor = false,
                                seedColor = Color.Black.toArgb(),
                                paletteStyleIndex = STYLE_MONOCHROME,
                            )
                        }
                    }
                }
            }
        }
        item { PagerIndicator(pagerState, pageCount) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            item {
                PreferenceSwitch(
                    title = stringResource(R.string.pref_dynamic_color),
                    description = stringResource(R.string.pref_dynamic_color_desc),
                    icon = Icons.Outlined.Colorize,
                    isChecked = a.dynamicColor,
                    onClick = { viewModel.updateApp { it.copy(dynamicColor = !it.dynamicColor) } },
                )
            }
        }
        item {
            PreferenceSwitchWithDivider(
                title = stringResource(R.string.pref_dark_theme),
                description =
                    stringResource(
                        when (a.darkTheme) {
                            DarkThemeMode.FollowSystem -> R.string.pref_follow_system
                            DarkThemeMode.Light -> R.string.pref_off
                            DarkThemeMode.Dark -> R.string.pref_on
                        }
                    ),
                icon = if (isDark) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                isChecked = isDark,
                onClick = onOpenDarkTheme,
                onChecked = {
                    viewModel.updateApp {
                        it.copy(darkTheme = if (isDark) DarkThemeMode.Light else DarkThemeMode.Dark)
                    }
                },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_language),
                description = languageDescription,
                icon = Icons.Outlined.Language,
                onClick = onOpenLanguages,
            )
        }
    }
}

private fun sampleTask(title: String, author: String): DownloadTask =
    DownloadTask(
        id = "appearance-preview",
        request = DownloadRequest(url = "https://example.com", settings = DownloadSettings()),
        title = title,
        author = author,
        thumbnailUrl = null,
        durationSeconds = null,
        sizeBytes = null,
        state = DownloadState.Running(0.8f, ""),
        createdAtMillis = 0L,
    )
