package com.whale.app.ui.feature.settings

import androidx.annotation.StringRes
import com.whale.app.R

/** The settings pages, in the order the settings list shows them. */
enum class SettingsCategory(@StringRes val titleRes: Int, @StringRes val descriptionRes: Int) {
    General(R.string.pref_general_settings, R.string.pref_general_settings_desc),
    Directory(R.string.pref_download_directory, R.string.pref_download_directory_desc),
    Format(R.string.pref_format, R.string.pref_format_settings_desc),
    Network(R.string.pref_network, R.string.pref_network_settings_desc),
    Commands(R.string.pref_custom_command, R.string.pref_custom_command_desc),
    Appearance(R.string.pref_look_and_feel, R.string.pref_display_settings),
    Interaction(R.string.pref_interface_and_interaction, R.string.pref_settings_before_download),
    About(R.string.pref_about, R.string.pref_about_page),
}
