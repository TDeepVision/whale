package com.whale.app.core.ytdlp

import com.whale.app.core.ytdlp.model.Format
import com.whale.app.core.ytdlp.model.VideoInfo
import com.whale.app.domain.model.AudioCodecPreference
import com.whale.app.domain.model.AudioQualityPreference
import com.whale.app.domain.model.DownloadRequestOptions
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.OutputTemplates
import com.whale.app.domain.model.VideoClip
import com.whale.app.domain.model.VideoCodecPreference
import com.whale.app.domain.model.VideoResolutionPreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YtDlpCommandBuilderTest {
    private val env = DownloadEnvironment(
        stagingDir = "/stage",
        tempDir = "/tmp",
        cacheDir = "/ytcache",
        cookiesFile = "/cookies.txt",
        archiveFile = "/archive.txt",
        configFile = "/crop.conf",
        av1HardwareDecoding = false,
    )
    private val video = VideoInfo(
        id = "abc",
        title = "T",
        webpageUrl = "https://example.com/w",
        originalUrl = "https://example.com/o",
        extractor = "youtube",
        extractorKey = "Youtube",
    )

    private fun plan(
        settings: DownloadSettings = DownloadSettings(),
        options: DownloadRequestOptions = DownloadRequestOptions(),
        info: VideoInfo = video,
        archive: String? = null,
    ) = YtDlpCommandBuilder.downloadPlan(info, settings, options, env, archive).getOrThrow()

    /** Value following the first occurrence of [flag], or null. */
    private fun List<String>.valueOf(flag: String): String? =
        indexOf(flag).takeIf { it >= 0 }?.let { getOrNull(it + 1) }

    private fun List<String>.valuesOf(flag: String): List<String> =
        withIndex().filter { it.value == flag }.mapNotNull { getOrNull(it.index + 1) }

    @Test
    fun `plain video download writes to staging with the original url and default template`() {
        val p = plan()

        assertEquals("https://example.com/o", p.url)
        assertEquals("/stage", p.outputDir)
        assertFalse(p.isAudio)
        assertTrue("--no-playlist" in p.args)
        assertTrue("--embed-chapters" in p.args)
        assertEquals("waits for the network", listOf("http:linear=1:5"), p.args.valuesOf("--retry-sleep"))
        assertTrue("no holes", "--abort-on-unavailable-fragments" in p.args)
        assertEquals(listOf("/stage", "temp:/tmp"), p.args.valuesOf("-P"))
        assertEquals(OutputTemplates.WITH_ID, p.args.valuesOf("-o").last())
    }

    @Test
    fun `audio download extracts audio and embeds metadata`() {
        val p = plan(DownloadSettings(extractAudio = true))

        assertTrue(p.isAudio)
        assertTrue("-x" in p.args)
        assertTrue("--embed-metadata" in p.args)
        assertFalse("--embed-chapters" in p.args)
    }

    @Test
    fun `a video with no video stream is treated as audio`() {
        val p = plan(info = video.copy(vcodec = "none"))

        assertTrue(p.isAudio)
        assertTrue("-x" in p.args)
    }

    @Test
    fun `explicit format id replaces the format sorter`() {
        val p = plan(options = DownloadRequestOptions(formatId = "137+140", mergeAudioStreams = true))

        assertEquals("137+140", p.args.valueOf("-f"))
        assertTrue("--audio-multistreams" in p.args)
        assertNull(p.args.valueOf("-S"))
    }

    @Test
    fun `format sorter combines codec resolution and audio preferences`() {
        val settings = DownloadSettings(
            videoCodec = VideoCodecPreference.Compatibility,
            videoResolution = VideoResolutionPreference.P1080,
            audioCodec = AudioCodecPreference.M4a,
            audioQuality = AudioQualityPreference.High,
        )

        assertEquals(
            "proto,vcodec:h264,ext,res:1080,acodec:aac,abr~192",
            YtDlpCommandBuilder.sorter(settings, env),
        )
    }

    @Test
    fun `quality codec preference follows hardware AV1 support`() {
        val settings = DownloadSettings(videoCodec = VideoCodecPreference.Quality)

        assertEquals("vcodec:vp9.2", YtDlpCommandBuilder.sorter(settings, env))
        assertEquals("vcodec:av01", YtDlpCommandBuilder.sorter(settings, env.copy(av1HardwareDecoding = true)))
    }

    @Test
    fun `custom sorting fields override the generated sorter`() {
        val p = plan(DownloadSettings(customFormatSorting = true, sortingFields = "size"))

        assertEquals("size", p.args.valueOf("-S"))
    }

    @Test
    fun `embedding subtitles forces an mkv container`() {
        val p = plan(DownloadSettings(downloadSubtitle = true, embedSubtitle = true))

        assertTrue("--embed-subs" in p.args)
        assertEquals("mkv", p.args.valueOf("--merge-output-format"))
        assertFalse("--write-subs" in p.args)
    }

    @Test
    fun `playlist item is only used when playlist download is enabled`() {
        val options = DownloadRequestOptions(playlistUrl = "https://example.com/list", playlistItem = 3)

        val on = plan(DownloadSettings(downloadPlaylist = true), options)
        assertEquals("3", on.args.valueOf("--playlist-items"))
        assertEquals("https://example.com/list", on.url)

        val off = plan(DownloadSettings(downloadPlaylist = false), options)
        assertTrue("--no-playlist" in off.args)
        assertNull(off.args.valueOf("--playlist-items"))
    }

    @Test
    fun `playlist subdirectory is prefixed to the output template`() {
        val p = plan(
            DownloadSettings(downloadPlaylist = true, subdirectoryByPlaylistTitle = true),
            DownloadRequestOptions(playlistUrl = "u", playlistItem = 1),
            info = video.copy(playlist = "Mix"),
        )

        assertEquals(OutputTemplates.PLAYLIST_SUBDIRECTORY_PREFIX + OutputTemplates.WITH_ID, p.args.valuesOf("-o").last())
    }

    @Test
    fun `rate limit is only applied for values in range`() {
        assertEquals("500K", plan(DownloadSettings(rateLimit = true, maxDownloadRateKbps = "500")).args.valueOf("-r"))
        assertNull(plan(DownloadSettings(rateLimit = true, maxDownloadRateKbps = "0")).args.valueOf("-r"))
        assertNull(plan(DownloadSettings(rateLimit = true, maxDownloadRateKbps = "abc")).args.valueOf("-r"))
        assertNull(plan(DownloadSettings(rateLimit = false, maxDownloadRateKbps = "500")).args.valueOf("-r"))
    }

    @Test
    fun `aria2c replaces concurrent fragments`() {
        val aria = plan(DownloadSettings(useAria2c = true))
        assertEquals("libaria2c.so", aria.args.valueOf("--downloader"))
        assertNull(aria.args.valueOf("--concurrent-fragments"))

        assertEquals("8", plan().args.valueOf("--concurrent-fragments"))
        assertNull(plan(DownloadSettings(concurrentFragments = 1)).args.valueOf("--concurrent-fragments"))
    }

    @Test
    fun `clips produce download sections and the clip template`() {
        val p = plan(options = DownloadRequestOptions(videoClips = listOf(VideoClip(5, 20), VideoClip(30, 40))))

        assertEquals(listOf("*5-20", "*30-40"), p.args.valuesOf("--download-sections"))
        assertEquals(OutputTemplates.CLIPS, p.args.valuesOf("-o").last())
        assertFalse("--embed-chapters" in p.args)
    }

    @Test
    fun `split by chapter uses both chapter and split templates`() {
        val p = plan(options = DownloadRequestOptions(splitByChapter = true))

        assertTrue("--split-chapters" in p.args)
        assertEquals(listOf(OutputTemplates.CHAPTERS, OutputTemplates.SPLIT), p.args.valuesOf("-o"))
    }

    @Test
    fun `download archive blocks a repeated download`() {
        val result = YtDlpCommandBuilder.downloadPlan(
            video, DownloadSettings(useDownloadArchive = true), DownloadRequestOptions(), env,
            archiveContent = "youtube abc\n",
        )

        assertTrue(result.exceptionOrNull() is AlreadyDownloadedException)
    }

    @Test
    fun `download archive allows a new video`() {
        val result = YtDlpCommandBuilder.downloadPlan(
            video, DownloadSettings(useDownloadArchive = true), DownloadRequestOptions(), env,
            archiveContent = "youtube other\nyoutube abcd\nyoutube xabc\n",
        )

        assertEquals("/archive.txt", result.getOrThrow().args.valueOf("--download-archive"))
    }

    @Test
    fun `missing url fails instead of crashing`() {
        val result = YtDlpCommandBuilder.downloadPlan(
            VideoInfo(id = "x"), DownloadSettings(), DownloadRequestOptions(), env,
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `cookies add the file and optional user agent`() {
        val p = plan(DownloadSettings(useCookies = true, userAgent = "UA"))

        assertEquals("/cookies.txt", p.args.valueOf("--cookies"))
        assertEquals("User-Agent:UA", p.args.valueOf("--add-header"))
    }

    @Test
    fun `the user agent does not need cookies`() {
        val p = plan(DownloadSettings(userAgent = "UA"))

        assertFalse("--cookies" in p.args)
        assertEquals("User-Agent:UA", p.args.valueOf("--add-header"))
    }

    @Test
    fun `crop artwork produces a config file`() {
        val p = plan(DownloadSettings(extractAudio = true, cropArtwork = true))

        assertEquals("/crop.conf", p.args.valueOf("--config"))
        assertTrue(p.configFileContent!!.startsWith("--ppa"))
        assertNull(plan(DownloadSettings(extractAudio = true)).configFileContent)
    }

    @Test
    fun `new title replaces the metadata title`() {
        val p = plan(options = DownloadRequestOptions(newTitle = "Mine"))

        val i = p.args.indexOf("--replace-in-metadata")
        assertEquals(listOf("title", ".+", "Mine"), p.args.subList(i + 1, i + 4))
    }

    @Test
    fun `video info args request a single json dump without playlists`() {
        val args = YtDlpCommandBuilder.videoInfoArgs(DownloadSettings(), env)

        assertTrue("--dump-single-json" in args)
        assertTrue("--no-playlist" in args)
        assertEquals("--dump-json", YtDlpCommandBuilder.videoInfoArgs(DownloadSettings(), env, 2).first { it.startsWith("--dump") })
    }

    @Test
    fun `playlist info args list flat entries`() {
        val args = YtDlpCommandBuilder.playlistInfoArgs(DownloadSettings(), env)

        assertTrue("--flat-playlist" in args)
        assertTrue("--dump-single-json" in args)
    }

    @Test
    fun `every command uses the persistent cache directory`() {
        assertEquals("/ytcache", YtDlpCommandBuilder.videoInfoArgs(DownloadSettings(), env).valueOf("--cache-dir"))
        assertEquals("/ytcache", YtDlpCommandBuilder.playlistInfoArgs(DownloadSettings(), env).valueOf("--cache-dir"))
        assertEquals("/ytcache", plan().args.valueOf("--cache-dir"))
    }

    @Test
    fun `the saved lookup is attached, also for playlist entries`() {
        val withJson = YtDlpCommandBuilder.downloadPlan(
            video, DownloadSettings(), DownloadRequestOptions(), env, infoJsonPath = "/info/a.json",
        ).getOrThrow()
        assertEquals("/info/a.json", withJson.infoJsonPath)
        assertFalse("--load-info-json" in withJson.args) // added by the client, not the builder

        val playlistEntry = YtDlpCommandBuilder.downloadPlan(
            video, DownloadSettings(downloadPlaylist = true),
            DownloadRequestOptions(playlistUrl = "https://e.com/list", playlistItem = 2), env, infoJsonPath = "/info/a.json",
        ).getOrThrow()
        // The lookup of one entry holds the playlist fields too, so its file name stays the same.
        assertEquals("/info/a.json", playlistEntry.infoJsonPath)
        assertEquals("https://e.com/list", playlistEntry.url)
    }

    @Test
    fun `a video request stays video when the lookup had picked an audio stream`() {
        val audioPicked = video.copy(
            vcodec = "none",
            formatId = "251-7",
            formats = listOf(
                Format(formatId = "251-7", ext = "webm", vcodec = "none", acodec = "opus"),
                Format(formatId = "315", ext = "webm", vcodec = "vp9", acodec = "none"),
            ),
        )

        val auto = plan(DownloadSettings(videoResolution = VideoResolutionPreference.P1080), info = audioPicked)
        assertFalse(auto.isAudio)
        assertFalse("-x" in auto.args)
        assertTrue(auto.args.valueOf("-S")!!.contains("res:1080"))

        val picked = plan(options = DownloadRequestOptions(formatId = "315+251-7"), info = audioPicked)
        assertFalse(picked.isAudio)
        assertEquals("315+251-7", picked.args.valueOf("-f"))
    }

    @Test
    fun `a link that only offers audio is downloaded as audio`() {
        val track = video.copy(vcodec = "none", formats = listOf(Format(formatId = "mp3", ext = "mp3", vcodec = "none", acodec = "mp3")))

        assertTrue(plan(info = track).isAudio)
    }

    @Test
    fun `lookups are the same for audio and video`() {
        val audio = DownloadSettings(extractAudio = true)

        assertEquals(YtDlpCommandBuilder.playlistInfoArgs(DownloadSettings(), env), YtDlpCommandBuilder.playlistInfoArgs(audio, env))
        assertEquals(YtDlpCommandBuilder.videoInfoArgs(DownloadSettings(), env), YtDlpCommandBuilder.videoInfoArgs(audio, env))
    }
}
