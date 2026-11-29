// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForwardIos
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import com.whale.app.R
import com.whale.app.ui.feature.settings.SettingsPageScaffold
import com.whale.app.ui.feature.settings.components.PreferenceSingleChoiceItem
import com.whale.app.ui.feature.settings.components.PreferenceSubtitle
import java.util.Locale

/** The locales in res/xml/locales_config.xml. */
private val SupportedLanguageTags = listOf("ar", "en")

@Composable
fun LanguagesPage(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val appLocale = AppCompatDelegate.getApplicationLocales()[0]
    val selectedTag = appLocale?.language

    SettingsPageScaffold(stringResource(R.string.pref_language), onNavigateBack) {
        item { PreferenceSubtitle(stringResource(R.string.pref_suggested)) }
        item {
            PreferenceSingleChoiceItem(
                text = stringResource(R.string.pref_follow_system),
                selected = selectedTag == null,
            ) { AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList()) }
        }
        item { PreferenceSubtitle(stringResource(R.string.pref_all_languages)) }
        for (tag in SupportedLanguageTags) {
            item {
                val locale = Locale.forLanguageTag(tag)
                PreferenceSingleChoiceItem(
                    text = locale.getDisplayName(locale),
                    selected = selectedTag == tag,
                ) { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag)) }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                HorizontalDivider()
                SystemLocaleSettingsRow(
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_LOCALE_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun SystemLocaleSettingsRow(onClick: () -> Unit) {
    Surface(modifier = Modifier.clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.pref_system_settings),
                maxLines = 1,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                color = MaterialTheme.colorScheme.onSurface,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForwardIos,
                contentDescription = null,
                modifier = Modifier.padding(end = 16.dp).size(18.dp),
            )
        }
    }
}
