package com.whale.app.ui.feature.settings.pages

import com.whale.app.R
import com.whale.app.domain.model.AudioCodecPreference
import com.whale.app.domain.model.AudioQualityPreference
import com.whale.app.domain.model.VideoCodecPreference
import com.whale.app.domain.model.VideoResolutionPreference
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatSettingsLabelsTest {
    @Test
    fun `audio codec labels`() {
        assertEquals(R.string.pref_not_specified, audioCodecLabel(AudioCodecPreference.Any))
        assertEquals(R.string.codec_opus, audioCodecLabel(AudioCodecPreference.Opus))
        assertEquals(R.string.codec_m4a, audioCodecLabel(AudioCodecPreference.M4a))
    }

    @Test
    fun `audio quality labels`() {
        assertEquals(R.string.pref_unlimited, audioQualityLabel(AudioQualityPreference.Any))
        assertEquals(R.string.quality_high, audioQualityLabel(AudioQualityPreference.High))
        assertEquals(R.string.quality_medium, audioQualityLabel(AudioQualityPreference.Medium))
        assertEquals(R.string.quality_low, audioQualityLabel(AudioQualityPreference.Low))
    }

    @Test
    fun `video codec labels`() {
        assertEquals(R.string.pref_quality, videoCodecLabel(VideoCodecPreference.Quality))
        assertEquals(R.string.codec_compatibility, videoCodecLabel(VideoCodecPreference.Compatibility))
        assertEquals(R.string.pref_not_specified, videoCodecLabel(VideoCodecPreference.Any))
    }

    @Test
    fun `video resolution labels`() {
        assertEquals(R.string.pref_unlimited, videoResolutionLabel(VideoResolutionPreference.Any))
        assertEquals(R.string.res_2160, videoResolutionLabel(VideoResolutionPreference.P2160))
        assertEquals(R.string.res_1440, videoResolutionLabel(VideoResolutionPreference.P1440))
        assertEquals(R.string.res_1080, videoResolutionLabel(VideoResolutionPreference.P1080))
        assertEquals(R.string.res_720, videoResolutionLabel(VideoResolutionPreference.P720))
        assertEquals(R.string.res_480, videoResolutionLabel(VideoResolutionPreference.P480))
        assertEquals(R.string.res_360, videoResolutionLabel(VideoResolutionPreference.P360))
        assertEquals(R.string.option_lowest, videoResolutionLabel(VideoResolutionPreference.Lowest))
    }
}
