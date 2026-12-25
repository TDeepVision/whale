package com.whale.app.ui.feature.download

import com.whale.app.core.ytdlp.model.Format
import com.whale.app.core.ytdlp.model.VideoInfo
import com.whale.app.domain.model.AppSettings
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.VideoClip
import com.whale.app.domain.model.FormatSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatsRequestTest {
    private val audio = Format(formatId = "251-7", ext = "webm", vcodec = "none", acodec = "opus", fileSize = 4.0)
    private val video = Format(formatId = "315", ext = "webm", vcodec = "vp9", acodec = "none", fileSize = 900.0)
    private val info = VideoInfo(id = "v", formats = listOf(audio, video), requestedFormats = listOf(video, audio))

    private fun request(audioMode: Boolean, vararg picked: Format) = formatsRequest(
        url = "https://e.com/v",
        settings = DownloadSettings(extractAudio = audioMode),
        app = AppSettings(),
        sheet = Sheet.Formats(info, "/i.json", FormatSelection(picked.toList())),
    )

    @Test
    fun `video type with the suggested formats downloads video`() {
        val r = request(audioMode = false)

        assertFalse(r.settings.extractAudio)
        assertEquals("", r.options.formatId)
        assertEquals(904.0, r.info!!.approxSizeBytes!!, 0.0)
    }

    @Test
    fun `video type keeps the picked video and audio streams`() {
        val r = request(audioMode = false, video, audio)

        assertFalse(r.settings.extractAudio)
        assertEquals("315+251-7", r.options.formatId)
        assertEquals("/i.json", r.infoJsonPath)
    }

    @Test
    fun `picking only audio on the format page downloads audio`() {
        assertTrue(request(audioMode = false, audio).settings.extractAudio)
    }

    @Test
    fun `audio type with the suggested formats shows the audio size`() {
        val r = request(audioMode = true)

        assertTrue(r.settings.extractAudio)
        assertEquals(4.0, r.info!!.approxSizeBytes!!, 0.0)
    }

    @Test
    fun `an empty clip downloads the whole video`() {
        fun clips(start: Int, end: Int) = formatsRequest(
            url = "https://e.com/v",
            settings = DownloadSettings(),
            app = AppSettings(videoClip = true),
            sheet = Sheet.Formats(info, "/i.json", FormatSelection(), clip = VideoClip(start, end)),
        ).options.videoClips

        assertTrue(clips(5, 5).isEmpty())
        assertEquals(listOf(VideoClip(5, 9)), clips(5, 9))
    }
}
