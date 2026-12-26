package com.whale.app.domain.model

import com.whale.app.core.ytdlp.model.Format
import com.whale.app.core.ytdlp.model.VideoInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatSelectionTest {
    private val combined = Format(formatId = "22", vcodec = "avc1", acodec = "mp4a", height = 720.0)
    private val videoOnly = Format(formatId = "137", vcodec = "avc1", acodec = "none", height = 1080.0)
    private val videoOnly2 = Format(formatId = "248", vcodec = "vp9", acodec = "none", height = 1080.0)
    private val audio1 = Format(formatId = "140", vcodec = "none", acodec = "mp4a", abr = 129.0)
    private val audio2 = Format(formatId = "251", vcodec = "none", acodec = "opus", abr = 135.0)

    @Test
    fun `video only plus audio builds a merged selector with video first`() {
        val s = FormatSelection().toggle(audio1, multiAudio = false).toggle(videoOnly, multiAudio = false)

        assertEquals("137+140", s.formatIdString)
        assertFalse(s.mergeAudioStreams)
        assertFalse(s.isAudioOnly)
    }

    @Test
    fun `picking a combined format replaces everything`() {
        val s = FormatSelection()
            .toggle(videoOnly, multiAudio = false)
            .toggle(audio1, multiAudio = false)
            .toggle(combined, multiAudio = false)

        assertEquals("22", s.formatIdString)
    }

    @Test
    fun `picking video only keeps audio but replaces another video`() {
        val s = FormatSelection()
            .toggle(videoOnly, multiAudio = false)
            .toggle(audio1, multiAudio = false)
            .toggle(videoOnly2, multiAudio = false)

        assertEquals("248+140", s.formatIdString)
    }

    @Test
    fun `picking audio drops a combined selection`() {
        val s = FormatSelection().toggle(combined, multiAudio = false).toggle(audio1, multiAudio = false)

        assertEquals("140", s.formatIdString)
        assertTrue(s.isAudioOnly)
    }

    @Test
    fun `several audio streams request multistream merging`() {
        val s = FormatSelection().toggle(audio1, multiAudio = true).toggle(audio2, multiAudio = true)

        assertTrue(s.mergeAudioStreams)
        assertEquals("140+251", s.formatIdString)
    }

    @Test
    fun `without multistream a second audio replaces the first and keeps video`() {
        val s = FormatSelection()
            .toggle(videoOnly, multiAudio = false)
            .toggle(audio1, multiAudio = false)
            .toggle(audio2, multiAudio = false)

        assertEquals("137+251", s.formatIdString)
        assertEquals(1, s.selected.count { it.isAudioOnly })
        assertFalse(s.mergeAudioStreams)
    }

    @Test
    fun `with multistream a second audio is kept and requests merging`() {
        val s = FormatSelection()
            .toggle(videoOnly, multiAudio = true)
            .toggle(audio1, multiAudio = true)
            .toggle(audio2, multiAudio = true)

        assertEquals("137+140+251", s.formatIdString)
        assertEquals(2, s.selected.count { it.isAudioOnly })
        assertTrue(s.mergeAudioStreams)
    }

    @Test
    fun `toggling twice removes the format`() {
        val s = FormatSelection().toggle(audio1, multiAudio = false).toggle(audio1, multiAudio = false)

        assertTrue(s.isEmpty)
        assertEquals("", s.formatIdString)
    }

    @Test
    fun `size is the sum of known sizes`() {
        val s = FormatSelection()
            .toggle(videoOnly.copy(fileSize = 10.0), multiAudio = false)
            .toggle(audio1.copy(fileSizeApprox = 5.0), multiAudio = false)

        assertEquals(15.0, s.approxSizeBytes!!, 0.0)
        assertEquals(null, FormatSelection().toggle(audio1, multiAudio = false).approxSizeBytes)
    }

    @Test
    fun `suggested uses requested formats, then the single requested download`() {
        val merged = VideoInfo(requestedFormats = listOf(videoOnly, audio1))
        assertEquals("137+140", FormatSelection.suggested(merged, audioOnly = false).formatIdString)

        val single = VideoInfo(requestedDownloads = listOf(Format(formatId = "22", vcodec = "avc1", acodec = "mp4a")))
        assertEquals("22", FormatSelection.suggested(single, audioOnly = false).formatIdString)

        assertTrue(FormatSelection.suggested(VideoInfo(), audioOnly = false).isEmpty)
    }

    private val hlsVideo = Format(formatId = "hls-1460", protocol = "m3u8_native", vcodec = "avc1.640028", acodec = "none", height = 1080.0)
    private val hlsAudio = Format(formatId = "hls-audio-128000", protocol = "m3u8_native", vcodec = "none", acodec = "mp4a")
    private val file720 = Format(formatId = "http-2176", protocol = "https", height = 720.0, tbr = 2176.0)
    private val file1080 = Format(formatId = "http-10368", protocol = "https", height = 1080.0, tbr = 10368.0, fileSizeApprox = 148e6)
    private val post = VideoInfo(extractorKey = "Twitter", formats = listOf(hlsAudio, hlsVideo, file720, file1080), requestedFormats = listOf(hlsVideo, hlsAudio))

    @Test
    fun `X suggests the direct file with the same height instead of HLS`() {
        val suggested = FormatSelection.suggested(post, audioOnly = false)

        assertEquals("http-10368", suggested.formatIdString)
        assertEquals("the estimate is far too high", null, suggested.approxSizeBytes)
        val limited = post.copy(requestedFormats = listOf(hlsVideo.copy(height = 720.0), hlsAudio))
        assertEquals("a chosen quality is kept", "http-2176", FormatSelection.suggested(limited, audioOnly = false).formatIdString)
    }

    @Test
    fun `HLS stays when the direct file is no equal replacement`() {
        listOf(
            "no direct file" to post.copy(formats = listOf(hlsAudio, hlsVideo)),
            "only a smaller one" to post.copy(formats = listOf(hlsAudio, hlsVideo, file720)),
            "another codec was picked" to post.copy(requestedFormats = listOf(hlsVideo.copy(vcodec = "hvc1"), hlsAudio)),
            "another site" to post.copy(extractorKey = "Youtube"),
        ).forEach { (why, info) -> assertEquals(why, info.requestedFormats, FormatSelection.suggested(info, audioOnly = false).selected) }
        assertEquals("only audio wanted", "hls-audio-128000", FormatSelection.suggested(post, audioOnly = true).formatIdString)
    }

    @Test
    fun `groups skip storyboards and sort by quality`() {
        val storyboard = Format(formatId = "sb0", ext = "mhtml", vcodec = "none", acodec = "none")
        val info = VideoInfo(formats = listOf(storyboard, audio1, audio2, videoOnly, combined, Format(formatId = null)))

        val groups = FormatGroups.of(info)

        assertEquals(listOf("22"), groups.combined.map { it.formatId })
        assertEquals(listOf("137"), groups.videoOnly.map { it.formatId })
        assertEquals(listOf("251", "140"), groups.audioOnly.map { it.formatId })
    }

    @Test
    fun `formats that only report extensions are classified correctly`() {
        // YouTube HLS audio: codecs unknown, but the extensions say there is no video.
        val hlsAudio = Format(formatId = "234", acodec = null, vcodec = null, audioExt = "mp4", videoExt = "none")
        // yt-dlp sets audio_ext = "none" on muxed streams, so that alone must not hide the audio.
        val muxed = Format(formatId = "18", acodec = "mp4a.40.2", vcodec = "avc1", audioExt = "none", videoExt = "mp4")
        val unknown = Format(formatId = "mp4", ext = "mp4")

        assertTrue(hlsAudio.isAudioOnly)
        assertFalse(hlsAudio.isCombined)
        assertTrue(muxed.isCombined)
        assertTrue(unknown.isCombined)
        assertTrue(FormatSelection().toggle(hlsAudio, multiAudio = false).isAudioOnly)
    }
    @Test
    fun `entries with neither video nor audio are not downloadable`() {
        assertFalse(Format(formatId = "sb0", vcodec = "none", acodec = "none").isDownloadable)
        assertFalse(Format(formatId = "sb1", audioExt = "none", videoExt = "none").isDownloadable)
        assertTrue(Format(formatId = "ok").isDownloadable)
    }

    @Test
    fun `the label of a merged format does not say audio only`() {
        val video = videoOnly2.copy(format = "248 - 1920x1080 (1080p)")
        val audio = audio2.copy(format = "251 - audio only (medium)")

        val merged = FormatSelection(listOf(video, audio))
        assertEquals("248 - 1920x1080 (1080p) + 251 (medium)", merged.label)
        assertEquals("yt-dlp still gets both ids", "248+251", merged.formatIdString)

        val single = combined.copy(format = "248 - 1920x1080 (1080p)+251 - audio only (medium)")
        assertEquals("248 - 1920x1080 (1080p)+251 (medium)", FormatSelection(listOf(single)).label)

        assertEquals("251 - audio only (medium)", FormatSelection(listOf(audio)).label)
        assertEquals("137 + 140", FormatSelection(listOf(videoOnly, audio1)).label)
        assertEquals("", FormatSelection().label)
    }

    @Test
    fun `the suggestion follows the chosen type, whatever the lookup picked`() {
        val info = VideoInfo(formats = listOf(audio1, audio2, combined, videoOnly), requestedFormats = listOf(videoOnly, audio2))

        assertEquals("137+251", FormatSelection.suggested(info, audioOnly = false).formatIdString)
        assertEquals("251", FormatSelection.suggested(info, audioOnly = true).formatIdString)
        // A site without separate audio: yt-dlp extracts it from the combined stream.
        assertEquals("22", FormatSelection.suggested(VideoInfo(formats = listOf(combined)), audioOnly = true).formatIdString)
    }
}
