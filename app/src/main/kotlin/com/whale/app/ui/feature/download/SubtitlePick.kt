package com.whale.app.ui.feature.download

import com.whale.app.domain.model.DownloadSettings
import com.whale.app.ui.components.copy

/** Applies the subtitle languages picked on the format page to this download's own settings copy only. */
fun withSubtitles(settings: DownloadSettings, codes: Set<String>): DownloadSettings =
    if (codes.isEmpty()) settings else settings.copy(downloadSubtitle = true, subtitleLanguage = codes.sorted().joinToString(","))
