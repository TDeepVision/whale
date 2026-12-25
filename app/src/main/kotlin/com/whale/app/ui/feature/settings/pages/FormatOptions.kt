package com.whale.app.ui.feature.settings.pages

import com.whale.app.R
import com.whale.app.domain.model.AudioCodecPreference
import com.whale.app.domain.model.AudioConversion
import com.whale.app.domain.model.AudioQualityPreference
import com.whale.app.domain.model.SubtitleConversion
import com.whale.app.domain.model.VideoCodecPreference
import com.whale.app.domain.model.VideoResolutionPreference

// The choices of each format preference with their labels, shared by the settings pages and the configure sheet.

val AudioCodecOptions = listOf(
    AudioCodecPreference.Any to R.string.pref_not_specified,
    AudioCodecPreference.Opus to R.string.codec_opus,
    AudioCodecPreference.M4a to R.string.codec_m4a,
)

val AudioQualityOptions = listOf(
    AudioQualityPreference.Any to R.string.pref_unlimited,
    AudioQualityPreference.High to R.string.quality_high,
    AudioQualityPreference.Medium to R.string.quality_medium,
    AudioQualityPreference.Low to R.string.quality_low,
)

val AudioConversionOptions = listOf(AudioConversion.Mp3 to R.string.format_mp3, AudioConversion.M4a to R.string.format_m4a)

val VideoCodecOptions = listOf(
    VideoCodecPreference.Quality to R.string.pref_quality,
    VideoCodecPreference.Compatibility to R.string.codec_compatibility,
    VideoCodecPreference.Any to R.string.pref_not_specified,
)

val VideoResolutionOptions = listOf(
    VideoResolutionPreference.Any to R.string.pref_unlimited,
    VideoResolutionPreference.P2160 to R.string.res_2160,
    VideoResolutionPreference.P1440 to R.string.res_1440,
    VideoResolutionPreference.P1080 to R.string.res_1080,
    VideoResolutionPreference.P720 to R.string.res_720,
    VideoResolutionPreference.P480 to R.string.res_480,
    VideoResolutionPreference.P360 to R.string.res_360,
    VideoResolutionPreference.Lowest to R.string.option_lowest,
)

val SubtitleConversionOptions = listOf(
    SubtitleConversion.None to R.string.pref_not_specified,
    SubtitleConversion.Srt to R.string.format_srt,
    SubtitleConversion.Vtt to R.string.format_vtt,
    SubtitleConversion.Ass to R.string.format_ass,
    SubtitleConversion.Lrc to R.string.format_lrc,
)

/** The label of [value]; every enum constant has an entry in its list. */
fun <T> List<Pair<T, Int>>.labelOf(value: T): Int = first { it.first == value }.second

fun audioCodecLabel(preference: AudioCodecPreference): Int = AudioCodecOptions.labelOf(preference)
fun audioQualityLabel(preference: AudioQualityPreference): Int = AudioQualityOptions.labelOf(preference)
fun videoCodecLabel(preference: VideoCodecPreference): Int = VideoCodecOptions.labelOf(preference)
fun videoResolutionLabel(preference: VideoResolutionPreference): Int = VideoResolutionOptions.labelOf(preference)
