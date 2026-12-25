// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.os.LocaleListCompat
import com.whale.app.R
import com.whale.app.ui.feature.settings.components.PreferenceChoice
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.SettingsPage
import com.whale.app.ui.feature.settings.components.subtitle
import java.util.Locale

/** The locales in res/xml/locales_config.xml. */
private val SupportedLanguageTags = listOf("ar", "en")

@Composable
fun LanguagesPage(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val selected = AppCompatDelegate.getApplicationLocales()[0]?.language
    SettingsPage(R.string.pref_language, onNavigateBack) {
        subtitle(R.string.pref_suggested)
        item(contentType = "choice") {
            PreferenceChoice(stringResource(R.string.pref_follow_system), selected == null) {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
            }
        }
        subtitle(R.string.pref_all_languages)
        items(SupportedLanguageTags, contentType = { "choice" }) { tag ->
            val locale = Locale.forLanguageTag(tag)
            PreferenceChoice(locale.getDisplayName(locale), selected == tag) {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                HorizontalDivider()
                PreferenceItem(
                    title = stringResource(R.string.pref_system_settings),
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    },
                )
            }
        }
    }
}
