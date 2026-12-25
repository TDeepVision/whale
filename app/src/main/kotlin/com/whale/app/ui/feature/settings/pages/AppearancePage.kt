// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.domain.model.DarkThemeMode
import com.whale.app.ui.components.ThumbnailBadge
import com.whale.app.ui.components.copy
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.SettingsPage
import com.whale.app.ui.feature.settings.components.preference
import com.whale.app.ui.feature.settings.components.splitSwitch
import com.whale.app.ui.feature.settings.components.switch
import com.whale.app.ui.theme.LocalDarkTheme
import com.whale.app.ui.theme.STYLE_MONOCHROME
import com.whale.app.ui.theme.STYLE_TONAL_SPOT
import com.whale.app.ui.theme.ThemeSeedColors
import com.whale.app.ui.util.formatDuration
import com.whale.app.ui.util.isolate
import com.whale.app.ui.util.rememberSizeFormatter

private const val SAMPLE_SIZE_BYTES = 69.0 * 1024 * 1024
private const val SAMPLE_DURATION_SECONDS = 359

@Composable
fun AppearancePage(onNavigateBack: () -> Unit, onOpenDarkTheme: () -> Unit, onOpenLanguages: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val a = state.app
    val isDark = LocalDarkTheme.current
    val monochrome = a.paletteStyleIndex == STYLE_MONOCHROME
    // One page per seed colour, then a page for the monochrome palette.
    val pagerState = rememberPagerState(
        initialPage = if (monochrome) ThemeSeedColors.size else ThemeSeedColors.indexOfFirst { it.toArgb() == a.seedColor }.coerceAtLeast(0),
    ) { ThemeSeedColors.size + 1 }
    val locale = AppCompatDelegate.getApplicationLocales()[0]
    val language = locale?.getDisplayName(locale) ?: stringResource(R.string.pref_follow_system)

    SettingsPage(R.string.pref_look_and_feel, onNavigateBack) {
        item { PreviewCard(Modifier.padding(18.dp).clearAndSetSemantics {}) }
        item {
            HorizontalPager(pagerState, contentPadding = PaddingValues(horizontal = 12.dp)) { page ->
                val color = ThemeSeedColors.getOrElse(page) { Color.Black }
                val styles = if (page < ThemeSeedColors.size) STYLE_TONAL_SPOT until STYLE_MONOCHROME else STYLE_MONOCHROME..STYLE_MONOCHROME
                val inUse = !a.dynamicColor && color.toArgb() == a.seedColor
                ColorPage(color, styles, a.paletteStyleIndex.takeIf { inUse }) { style ->
                    viewModel.updateApp { it.copy(dynamicColor = false, seedColor = color.toArgb(), paletteStyleIndex = style) }
                }
            }
        }
        item { PagerIndicator(pagerState) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            switch(R.string.pref_dynamic_color, R.string.pref_dynamic_color_desc, Icons.Outlined.Colorize, a.dynamicColor) {
                viewModel.updateApp { it.copy(dynamicColor = !it.dynamicColor) }
            }
        }
        splitSwitch(
            title = R.string.pref_dark_theme,
            description = DarkThemeOptions.labelOf(a.darkTheme),
            icon = if (isDark) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
            checked = isDark,
            onClick = onOpenDarkTheme,
        ) { viewModel.updateApp { it.copy(darkTheme = if (isDark) DarkThemeMode.Light else DarkThemeMode.Dark) } }
        preference(R.string.pref_language, language, Icons.Outlined.Language, onClick = onOpenLanguages)
    }
}

/** A sample download in the current colours. */
@Composable
private fun PreviewCard(modifier: Modifier) {
    val size = rememberSizeFormatter()(SAMPLE_SIZE_BYTES)
    Column(modifier.clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.medium)) {
            SamplePicture()
            ThumbnailBadge("${size.isolate()} · ${formatDuration(SAMPLE_DURATION_SECONDS)}", Modifier.align(Alignment.BottomEnd).padding(6.dp))
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.pref_video_title_sample_text), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.pref_video_creator_sample_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(progress = { 0.8f }, Modifier.fillMaxWidth())
    }
}

/** Hills and a sun drawn from the palette, so the preview shows how the colours sit together. */
@Composable
private fun SamplePicture() {
    val scheme = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxSize()) {
        fun hill(color: Color, centerX: Float, top: Float, radius: Float) =
            drawCircle(color, size.width * radius, Offset(size.width * centerX, size.height * top + size.width * radius))
        drawRect(scheme.primaryContainer)
        drawCircle(scheme.tertiary, size.height * 0.16f, Offset(size.width * 0.72f, size.height * 0.34f))
        hill(scheme.secondary, centerX = 0.85f, top = 0.55f, radius = 0.45f)
        hill(scheme.primary, centerX = 0.25f, top = 0.5f, radius = 0.55f)
        hill(scheme.onPrimaryContainer, centerX = 0.6f, top = 0.78f, radius = 0.8f)
    }
}
