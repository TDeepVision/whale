package com.whale.app.ui.feature.download

import com.whale.app.core.download.DownloadRequest
import com.whale.app.domain.model.AppSettings
import com.whale.app.domain.model.DownloadRequestOptions
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.FormatSelection

/**
 * The download for what the format page shows. An empty selection follows the chosen type (audio or video);
 * picking only audio streams downloads audio; a picked video stream never turns a video download into audio.
 */
internal fun formatsRequest(url: String, settings: DownloadSettings, app: AppSettings, sheet: Sheet.Formats): DownloadRequest {
    val selection = sheet.selection
    val audio = settings.extractAudio || selection.isAudioOnly
    val size = selection.approxSizeBytes
        ?: FormatSelection.suggested(sheet.info, audio).approxSizeBytes
        ?: sheet.info.approxSizeBytes
    return DownloadRequest(
        url = url,
        settings = withSubtitles(settings.copy(extractAudio = audio), sheet.subtitles),
        options = DownloadRequestOptions(
            formatId = selection.formatIdString,
            mergeAudioStreams = app.mergeAudioStream && selection.mergeAudioStreams,
            videoClips = if (app.videoClip) listOfNotNull(sheet.clip) else emptyList(),
        ),
        info = sheet.info.copy(fileSize = size),
        infoJsonPath = sheet.jsonPath,
    )
}
