package com.whale.app.ui.feature.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.whale.app.R
import com.whale.app.domain.model.AudioCodecPreference
import com.whale.app.domain.model.VideoResolutionPreference
import com.whale.app.ui.feature.settings.components.SingleChoiceDialog

/** The resolution choices, shared by settings and the configure sheet. */
val ResolutionOptions: List<Pair<VideoResolutionPreference, Int>> = listOf(
    VideoResolutionPreference.Any to R.string.option_best,
    VideoResolutionPreference.P2160 to R.string.res_2160,
    VideoResolutionPreference.P1440 to R.string.res_1440,
    VideoResolutionPreference.P1080 to R.string.res_1080,
    VideoResolutionPreference.P720 to R.string.res_720,
    VideoResolutionPreference.P480 to R.string.res_480,
    VideoResolutionPreference.P360 to R.string.res_360,
    VideoResolutionPreference.Lowest to R.string.option_lowest,
)

/** The audio codec choices, shared by settings and the configure sheet. */
val AudioCodecOptions: List<Pair<AudioCodecPreference, Int>> = listOf(
    AudioCodecPreference.Any to R.string.option_any,
    AudioCodecPreference.Opus to R.string.codec_opus,
    AudioCodecPreference.M4a to R.string.codec_m4a,
)

@Composable
fun SectionHeader(titleRes: Int) {
    Text(
        text = stringResource(titleRes),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 4.dp),
    )
}

/** Radio options in a dialog; picking one calls [onSelect] and closes it. */
@Composable
fun <T> ChoiceDialog(titleRes: Int, current: T, options: List<Pair<T, Int>>, onSelect: (T) -> Unit, onDismiss: () -> Unit) {
    SingleChoiceDialog(
        title = stringResource(titleRes),
        icon = null,
        current = current,
        options = options.map { (value, labelRes) -> value to stringResource(labelRes) },
        onSelect = onSelect,
        onDismiss = onDismiss,
    )
}
